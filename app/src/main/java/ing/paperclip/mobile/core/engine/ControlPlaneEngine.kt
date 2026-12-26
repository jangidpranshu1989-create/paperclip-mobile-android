package ing.paperclip.mobile.core.engine

import androidx.room.withTransaction
import ing.paperclip.mobile.core.db.PaperclipDatabase
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.core.security.SecretsStore
import ing.paperclip.mobile.core.security.maskSecretValue
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

class ControlPlaneException(message: String) : RuntimeException(message)
class CrossCompanyAccessException(message: String) : RuntimeException(message)
class CheckoutConflictException(message: String, val holderRunId: String) : RuntimeException(message)
class BudgetHardStopException(message: String) : RuntimeException(message)

data class CheckoutResult(
    val issue: IssueEntity,
    val adoptedStaleLock: Boolean,
    val alreadyHeldByRun: Boolean,
)

class ControlPlaneEngine(
    private val db: PaperclipDatabase,
    private val secretsVault: SecretsStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val dao = db.dao()

    private fun newId(): String = UUID.randomUUID().toString()

    fun currentMonthUtc(nowMs: Long = clock()): String =
        DateTimeFormatter.ofPattern("yyyy-MM").withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(nowMs))

    // --- Companies ---
    suspend fun createCompany(
        name: String,
        description: String = "",
        issuePrefix: String? = null,
        budgetMonthlyCents: Long = 2500L,
        requireHireApproval: Boolean = true,
    ): CompanyEntity = db.withTransaction {
        val now = clock()
        val existingPrefixes = dao.listCompanies().map { it.issuePrefix }.toSet()
        val base = (issuePrefix?.trim()?.uppercase()?.replace(Regex("[^A-Z0-9]"), "")?.take(5)
            ?: name.uppercase().replace(Regex("[^A-Z]"), "").take(3)).ifEmpty { "CMP" }
        var candidate = base
        var idx = 1
        while (candidate in existingPrefixes) {
            candidate = "${base.take(3)}$idx"
            idx++
        }
        val company = CompanyEntity(
            id = newId(),
            name = name.trim(),
            description = description.trim(),
            issuePrefix = candidate,
            budgetMonthlyCents = budgetMonthlyCents.coerceAtLeast(0L),
            spendMonthUtc = currentMonthUtc(now),
            requireHireApproval = requireHireApproval,
            createdAt = now,
            updatedAt = now,
        )
        dao.insertCompany(company)
        if (budgetMonthlyCents > 0L) {
            dao.upsertBudgetPolicy(
                BudgetPolicyEntity(
                    id = newId(),
                    companyId = company.id,
                    scopeType = BudgetScopeType.COMPANY.name,
                    scopeId = company.id,
                    windowKind = BudgetWindowKind.MONTHLY.name,
                    amountCents = budgetMonthlyCents,
                    warnPercent = 80,
                    hardStopEnabled = true,
                    isActive = true,
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
        logActivity(
            companyId = company.id,
            actorType = "user",
            actorId = "board",
            actorName = "You",
            action = "company.created",
            entityType = "company",
            entityId = company.id,
            summary = "Created company ${company.name} (${company.issuePrefix})"
        )
        company
    }

    suspend fun toggleCompanyPause(companyId: String, pause: Boolean, reason: String = "manual"): CompanyEntity =
        db.withTransaction {
            val company = requireCompany(companyId)
            val now = clock()
            val updated = company.copy(
                status = if (pause) CompanyStatus.PAUSED.name else CompanyStatus.ACTIVE.name,
                pauseReason = if (pause) reason else null,
                pausedAt = if (pause) now else null,
                updatedAt = now,
            )
            dao.updateCompany(updated)
            logActivity(
                companyId, "user", "board", "You",
                if (pause) "company.paused" else "company.resumed",
                "company", companyId,
                if (pause) "Paused ${company.name} ($reason)" else "Resumed ${company.name}"
            )
            updated
        }

    suspend fun deleteCompany(companyId: String) = db.withTransaction {
        dao.deleteEventsForCompany(companyId)
        dao.deleteRunsForCompany(companyId)
        dao.deleteSessionsForCompany(companyId)
        dao.deleteCommentsForCompany(companyId)
        dao.deleteDocumentsForCompany(companyId)
        dao.deleteIssuesForCompany(companyId)
        dao.deleteApprovalsForCompany(companyId)
        dao.deleteIncidentsForCompany(companyId)
        dao.deletePoliciesForCompany(companyId)
        dao.deleteCostsForCompany(companyId)
        dao.deleteActivityForCompany(companyId)
        dao.deleteSecretsForCompany(companyId)
        dao.deleteRoutinesForCompany(companyId)
        dao.deleteAgentsForCompany(companyId)
        dao.deleteProjectsForCompany(companyId)
        dao.deleteGoalsForCompany(companyId)
        dao.deleteCompanyRow(companyId)
    }

    // --- Goals & Goal Ancestry ---
    suspend fun createGoal(
        companyId: String,
        title: String,
        description: String = "",
        level: GoalLevel = GoalLevel.COMPANY,
        parentId: String? = null,
        ownerAgentId: String? = null,
    ): GoalEntity = db.withTransaction {
        requireCompany(companyId)
        if (parentId != null) requireGoal(companyId, parentId)
        val now = clock()
        val goal = GoalEntity(
            id = newId(),
            companyId = companyId,
            title = title.trim(),
            description = description.trim(),
            level = level.name,
            status = GoalStatus.ACTIVE.name,
            parentId = parentId,
            ownerAgentId = ownerAgentId,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertGoal(goal)
        logActivity(companyId, "user", "board", "You", "goal.created", "goal", goal.id, "Created goal: ${goal.title}")
        goal
    }

    suspend fun updateGoalStatus(companyId: String, goalId: String, status: GoalStatus) = db.withTransaction {
        val goal = requireGoal(companyId, goalId)
        dao.upsertGoal(goal.copy(status = status.name, updatedAt = clock()))
        logActivity(companyId, "user", "board", "You", "goal.updated", "goal", goalId, "Goal '${goal.title}' → ${status.label}")
    }

    suspend fun buildGoalAncestry(companyId: String, goalId: String?, projectId: String?): List<GoalEntity> {
        val resolvedGoalId = goalId ?: projectId?.let { dao.getProject(companyId, it)?.goalId } ?: return emptyList()
        val chain = mutableListOf<GoalEntity>()
        val visited = mutableSetOf<String>()
        var cursor: String? = resolvedGoalId
        while (cursor != null && cursor !in visited && chain.size < 8) {
            visited += cursor
            val g = dao.getGoal(companyId, cursor) ?: break
            chain += g
            cursor = g.parentId
        }
        return chain.reversed()
    }

    // --- Projects ---
    suspend fun createProject(
        companyId: String,
        name: String,
        description: String = "",
        goalId: String? = null,
        leadAgentId: String? = null,
        budgetMonthlyCents: Long = 0L,
    ): ProjectEntity = db.withTransaction {
        requireCompany(companyId)
        if (goalId != null) requireGoal(companyId, goalId)
        val now = clock()
        val project = ProjectEntity(
            id = newId(),
            companyId = companyId,
            goalId = goalId,
            name = name.trim(),
            description = description.trim(),
            status = ProjectStatus.IN_PROGRESS.name,
            leadAgentId = leadAgentId,
            budgetMonthlyCents = budgetMonthlyCents.coerceAtLeast(0L),
            spendMonthUtc = currentMonthUtc(now),
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertProject(project)
        if (budgetMonthlyCents > 0L) {
            upsertBudgetPolicyInternal(companyId, BudgetScopeType.PROJECT, project.id, budgetMonthlyCents, 80, true, now)
        }
        logActivity(companyId, "user", "board", "You", "project.created", "project", project.id, "Created project: ${project.name}")
        project
    }

    // --- Agents & Governance ---
    suspend fun createAgentDirect(
        companyId: String,
        name: String,
        role: AgentRole,
        title: String,
        capabilities: String = "",
        systemPrompt: String = "",
        reportsTo: String? = null,
        adapterType: AdapterType = AdapterType.LOCAL_SCRIPTED,
        model: String = "offline-deterministic",
        endpointUrl: String = "",
        apiKeySecretName: String? = null,
        budgetMonthlyCents: Long = 0L,
        heartbeatIntervalMinutes: Int = 0,
        status: AgentStatus = AgentStatus.IDLE,
        actorType: String = "user",
        actorId: String = "board",
        actorName: String = "You",
    ): AgentEntity = db.withTransaction {
        requireCompany(companyId)
        if (reportsTo != null) requireAgent(companyId, reportsTo)
        val now = clock()
        val agent = AgentEntity(
            id = newId(),
            companyId = companyId,
            name = name.trim(),
            role = role.name,
            title = title.trim().ifEmpty { role.label },
            capabilities = capabilities.trim(),
            systemPrompt = systemPrompt.trim(),
            status = status.name,
            reportsTo = reportsTo,
            adapterType = adapterType.name,
            model = model.trim().ifEmpty { defaultModelFor(adapterType) },
            endpointUrl = endpointUrl.trim(),
            apiKeySecretName = apiKeySecretName?.trim()?.ifEmpty { null },
            heartbeatIntervalMinutes = heartbeatIntervalMinutes.coerceAtLeast(0),
            budgetMonthlyCents = budgetMonthlyCents.coerceAtLeast(0L),
            spendMonthUtc = currentMonthUtc(now),
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertAgent(agent)
        if (budgetMonthlyCents > 0L) {
            upsertBudgetPolicyInternal(companyId, BudgetScopeType.AGENT, agent.id, budgetMonthlyCents, 80, true, now)
        }
        logActivity(companyId, actorType, actorId, actorName, "agent.created", "agent", agent.id, "Hired ${agent.name} (${role.label})")
        agent
    }

    suspend fun updateAgent(agent: AgentEntity, actorName: String = "You"): AgentEntity = db.withTransaction {
        requireAgent(agent.companyId, agent.id)
        val now = clock()
        val updated = agent.copy(updatedAt = now)
        dao.upsertAgent(updated)
        if (updated.budgetMonthlyCents > 0L) {
            val existing = dao.getBudgetPolicy(
                updated.companyId,
                BudgetScopeType.AGENT.name,
                updated.id,
                BudgetWindowKind.MONTHLY.name
            )
            if (existing == null || existing.amountCents != updated.budgetMonthlyCents) {
                upsertBudgetPolicyInternal(
                    updated.companyId,
                    BudgetScopeType.AGENT,
                    updated.id,
                    updated.budgetMonthlyCents,
                    existing?.warnPercent ?: 80,
                    existing?.hardStopEnabled ?: true,
                    now
                )
            }
        }
        logActivity(updated.companyId, "user", "board", actorName, "agent.updated", "agent", updated.id, "Updated agent ${updated.name}")
        updated
    }

    suspend fun setAgentPaused(companyId: String, agentId: String, pause: Boolean, reason: String = "manual"): AgentEntity =
        db.withTransaction {
            val agent = requireAgent(companyId, agentId)
            val now = clock()
            val updated = agent.copy(
                status = if (pause) AgentStatus.PAUSED.name else AgentStatus.IDLE.name,
                pauseReason = if (pause) reason else null,
                pausedAt = if (pause) now else null,
                updatedAt = now,
            )
            dao.upsertAgent(updated)
            if (pause) cancelQueuedRunsForAgent(companyId, agentId, now)
            logActivity(
                companyId, "user", "board", "You",
                if (pause) "agent.paused" else "agent.resumed",
                "agent", agentId,
                if (pause) "Paused ${agent.name} ($reason)" else "Resumed ${agent.name}"
            )
            updated
        }

    // --- Issues & Atomic Checkout ---
    suspend fun createIssue(
        companyId: String,
        title: String,
        description: String = "",
        priority: IssuePriority = IssuePriority.MEDIUM,
        status: IssueStatus = IssueStatus.TODO,
        projectId: String? = null,
        goalId: String? = null,
        parentId: String? = null,
        assigneeAgentId: String? = null,
        createdByAgentId: String? = null,
        originKind: String = "manual",
        workMode: IssueWorkMode = IssueWorkMode.STANDARD,
    ): IssueEntity = db.withTransaction {
        val company = requireCompany(companyId)
        if (projectId != null) requireProject(companyId, projectId)
        if (goalId != null) requireGoal(companyId, goalId)
        if (assigneeAgentId != null) requireAgent(companyId, assigneeAgentId)
        var resolvedParentId = parentId
        var depth = 0
        if (parentId != null) {
            val parent = requireIssue(companyId, parentId)
            depth = parent.requestDepth + 1
            // Mirror Paperclip's MAX_AGENT_TASK_HIERARCHY_DEPTH guard for agent-created tasks
            if (createdByAgentId != null && depth > 2) {
                resolvedParentId = parent.parentId
                depth = parent.requestDepth
            }
        }
        val nextNum = company.issueCounter + 1
        val now = clock()
        dao.updateCompany(company.copy(issueCounter = nextNum, updatedAt = now))
        val identifier = "${company.issuePrefix}-$nextNum"
        val issue = IssueEntity(
            id = newId(),
            companyId = companyId,
            issueNumber = nextNum,
            identifier = identifier,
            title = title.trim(),
            description = description.trim(),
            status = status.name,
            priority = priority.name,
            workMode = workMode.name,
            projectId = projectId,
            goalId = goalId,
            parentId = resolvedParentId,
            assigneeAgentId = assigneeAgentId,
            requestDepth = depth,
            createdByAgentId = createdByAgentId,
            originKind = originKind,
            startedAt = if (status == IssueStatus.IN_PROGRESS) now else null,
            completedAt = if (status == IssueStatus.DONE) now else null,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertIssue(issue)
        val actorType = if (createdByAgentId != null) "agent" else "user"
        val actorName = createdByAgentId?.let { dao.getAgent(companyId, it)?.name } ?: "You"
        logActivity(companyId, actorType, createdByAgentId ?: "board", actorName, "issue.created", "issue", issue.id, "Created $identifier: ${issue.title}")
        issue
    }

    /**
     * Atomic task checkout mirroring Paperclip's `adoptStaleCheckoutRun` semantics:
     * - Enforces company boundary.
     * - Prevents concurrent competing runs from double-claiming the same issue.
     * - Allows safe stale-lock adoption ONLY when the previous holder run is terminal or missing.
     * - Increments claimEpoch on every fresh lock transfer.
     */
    suspend fun checkoutIssue(
        companyId: String,
        issueId: String,
        agentId: String,
        runId: String,
    ): CheckoutResult = db.withTransaction {
        val issue = requireIssue(companyId, issueId)
        requireAgent(companyId, agentId)
        val status = IssueStatus.fromCode(issue.status)
        if (status.isTerminal) {
            throw ControlPlaneException("Cannot check out terminal task ${issue.identifier} (${status.label})")
        }
        val currentHolder = issue.checkoutRunId
        if (currentHolder == runId) {
            return@withTransaction CheckoutResult(issue, adoptedStaleLock = false, alreadyHeldByRun = true)
        }
        var adoptedStale = false
        if (currentHolder != null) {
            val holderRun = dao.getRunById(currentHolder)
            val holderTerminal = holderRun == null || HeartbeatRunStatus.valueOf(holderRun.status).isTerminal
            if (!holderTerminal) {
                throw CheckoutConflictException(
                    "Task ${issue.identifier} is locked by active run ${currentHolder.take(8)}",
                    currentHolder
                )
            }
            adoptedStale = true
        }
        val now = clock()
        val nextStatus = if (status == IssueStatus.BACKLOG || status == IssueStatus.TODO || status == IssueStatus.BLOCKED) {
            IssueStatus.IN_PROGRESS.name
        } else {
            issue.status
        }
        val locked = issue.copy(
            assigneeAgentId = agentId,
            checkoutRunId = runId,
            executionRunId = runId,
            executionLockedAt = now,
            claimEpoch = issue.claimEpoch + 1,
            status = nextStatus,
            statusVersion = issue.statusVersion + if (nextStatus != issue.status) 1 else 0,
            startedAt = issue.startedAt ?: now,
            updatedAt = now,
        )
        dao.upsertIssue(locked)
        val agentName = dao.getAgent(companyId, agentId)?.name ?: agentId.take(8)
        logActivity(
            companyId, "agent", agentId, agentName,
            if (adoptedStale) "issue.checkout_adopted" else "issue.checkout",
            "issue", issue.id,
            if (adoptedStale) "Adopted stale checkout lock on ${issue.identifier}" else "Checked out ${issue.identifier}",
            runId = runId
        )
        CheckoutResult(locked, adoptedStaleLock = adoptedStale, alreadyHeldByRun = false)
    }

    suspend fun releaseIssueCheckout(companyId: String, issueId: String, runId: String) = db.withTransaction {
        val issue = dao.getIssue(companyId, issueId) ?: return@withTransaction
        if (issue.checkoutRunId != runId) return@withTransaction
        dao.upsertIssue(
            issue.copy(
                checkoutRunId = null,
                executionRunId = null,
                executionLockedAt = null,
                updatedAt = clock(),
            )
        )
    }

    suspend fun updateIssueStatus(
        companyId: String,
        issueId: String,
        newStatus: IssueStatus,
        actorType: String = "user",
        actorId: String = "board",
        actorName: String = "You",
        runId: String? = null,
    ): IssueEntity = db.withTransaction {
        val issue = requireIssue(companyId, issueId)
        val now = clock()
        val updated = issue.copy(
            status = newStatus.name,
            statusVersion = issue.statusVersion + 1,
            startedAt = if (newStatus == IssueStatus.IN_PROGRESS) (issue.startedAt ?: now) else issue.startedAt,
            completedAt = if (newStatus == IssueStatus.DONE) now else null,
            cancelledAt = if (newStatus == IssueStatus.CANCELLED) now else null,
            checkoutRunId = if (newStatus.isTerminal) null else issue.checkoutRunId,
            executionRunId = if (newStatus.isTerminal) null else issue.executionRunId,
            executionLockedAt = if (newStatus.isTerminal) null else issue.executionLockedAt,
            updatedAt = now,
        )
        dao.upsertIssue(updated)
        logActivity(
            companyId, actorType, actorId, actorName,
            "issue.updated", "issue", issueId,
            "${issue.identifier} status → ${newStatus.label}",
            runId = runId
        )
        updated
    }

    suspend fun assignIssue(
        companyId: String,
        issueId: String,
        agentId: String?,
        actorType: String = "user",
        actorId: String = "board",
        actorName: String = "You",
        runId: String? = null,
    ): IssueEntity = db.withTransaction {
        val issue = requireIssue(companyId, issueId)
        if (agentId != null) requireAgent(companyId, agentId)
        val now = clock()
        val updated = issue.copy(
            assigneeAgentId = agentId,
            updatedAt = now,
        )
        dao.upsertIssue(updated)
        val targetName = agentId?.let { dao.getAgent(companyId, it)?.name } ?: "Unassigned"
        logActivity(companyId, actorType, actorId, actorName, "issue.assigned", "issue", issueId, "Assigned ${issue.identifier} → $targetName", runId)
        updated
    }

    suspend fun addComment(
        companyId: String,
        issueId: String,
        body: String,
        authorType: CommentAuthorType = CommentAuthorType.USER,
        authorId: String = "board",
        authorName: String = "You",
        runId: String? = null,
    ): IssueCommentEntity = db.withTransaction {
        val issue = requireIssue(companyId, issueId)
        val now = clock()
        val comment = IssueCommentEntity(
            id = newId(),
            companyId = companyId,
            issueId = issueId,
            authorType = authorType.name,
            authorId = authorId,
            authorName = authorName,
            body = body.trim(),
            runId = runId,
            createdAt = now,
        )
        dao.insertComment(comment)
        dao.upsertIssue(issue.copy(updatedAt = now))
        logActivity(companyId, authorType.code, authorId, authorName, "issue.comment_added", "issue", issueId, "Commented on ${issue.identifier}", runId)
        comment
    }

    suspend fun saveDocument(
        companyId: String,
        issueId: String,
        title: String,
        contentMarkdown: String,
        kind: String = "plan",
        updatedBy: String = "You",
    ): IssueDocumentEntity = db.withTransaction {
        val issue = requireIssue(companyId, issueId)
        val existing = dao.listDocuments(companyId, issueId).firstOrNull { it.title.equals(title.trim(), true) }
        val doc = IssueDocumentEntity(
            id = existing?.id ?: newId(),
            companyId = companyId,
            issueId = issueId,
            title = title.trim().ifEmpty { "Document" },
            kind = kind,
            contentMarkdown = contentMarkdown,
            updatedBy = updatedBy,
            updatedAt = clock(),
        )
        dao.upsertDocument(doc)
        logActivity(companyId, "user", "board", updatedBy, "issue.document_saved", "issue", issueId, "Saved doc '${doc.title}' on ${issue.identifier}")
        doc
    }

    // --- Approvals & Governance ---
    suspend fun requestApproval(
        companyId: String,
        type: ApprovalType,
        title: String,
        description: String,
        requestedByAgentId: String? = null,
        targetIssueId: String? = null,
        payloadJson: String = "{}",
    ): ApprovalEntity = db.withTransaction {
        requireCompany(companyId)
        val now = clock()
        val approval = ApprovalEntity(
            id = newId(),
            companyId = companyId,
            type = type.name,
            title = title.trim(),
            description = description.trim(),
            requestedByAgentId = requestedByAgentId,
            targetIssueId = targetIssueId,
            status = ApprovalStatus.PENDING.name,
            payloadJson = payloadJson,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertApproval(approval)
        val actorName = requestedByAgentId?.let { dao.getAgent(companyId, it)?.name } ?: "System"
        logActivity(companyId, if (requestedByAgentId != null) "agent" else "system", requestedByAgentId ?: "system", actorName, "approval.requested", "approval", approval.id, "Approval requested: ${approval.title}")
        approval
    }

    suspend fun decideApproval(
        companyId: String,
        approvalId: String,
        approve: Boolean,
        note: String = "",
    ): ApprovalEntity = db.withTransaction {
        val approval = dao.getApproval(companyId, approvalId)
            ?: throw CrossCompanyAccessException("Approval not found in company")
        if (approval.status != ApprovalStatus.PENDING.name) {
            throw ControlPlaneException("Approval is already ${approval.status}")
        }
        val now = clock()
        val newStatus = if (approve) ApprovalStatus.APPROVED else ApprovalStatus.REJECTED
        val updated = approval.copy(
            status = newStatus.name,
            decisionNote = note.trim().ifEmpty { null },
            decidedAt = now,
            updatedAt = now,
        )
        dao.upsertApproval(updated)
        if (approve) {
            executeApprovedPayload(companyId, updated, now)
        } else if (updated.targetIssueId != null) {
            dao.insertComment(
                IssueCommentEntity(
                    id = newId(),
                    companyId = companyId,
                    issueId = updated.targetIssueId,
                    authorType = CommentAuthorType.SYSTEM.name,
                    authorId = "governance",
                    authorName = "Governance",
                    body = "Approval rejected: ${updated.title}${if (note.isNotBlank()) " — $note" else ""}",
                    createdAt = now,
                )
            )
        }
        logActivity(
            companyId, "user", "board", "You",
            if (approve) "approval.approved" else "approval.rejected",
            "approval", approvalId,
            "${if (approve) "Approved" else "Rejected"}: ${approval.title}"
        )
        updated
    }

    private suspend fun executeApprovedPayload(companyId: String, approval: ApprovalEntity, now: Long) {
        when (ApprovalType.valueOf(approval.type)) {
            ApprovalType.HIRE_AGENT -> {
                val payload = runCatching {
                    AgentActionProtocol.json.decodeFromString<HireAgentApprovalPayload>(approval.payloadJson)
                }.getOrNull() ?: return
                val agent = AgentEntity(
                    id = newId(),
                    companyId = companyId,
                    name = payload.name,
                    role = AgentRole.fromCode(payload.role).name,
                    title = payload.title.ifEmpty { AgentRole.fromCode(payload.role).label },
                    capabilities = payload.capabilities,
                    systemPrompt = payload.systemPrompt,
                    status = AgentStatus.IDLE.name,
                    reportsTo = payload.reportsTo,
                    adapterType = AdapterType.fromCode(payload.adapterType).name,
                    model = payload.model,
                    budgetMonthlyCents = payload.budgetMonthlyCents,
                    spendMonthUtc = currentMonthUtc(now),
                    createdAt = now,
                    updatedAt = now,
                )
                dao.upsertAgent(agent)
                if (payload.budgetMonthlyCents > 0L) {
                    upsertBudgetPolicyInternal(companyId, BudgetScopeType.AGENT, agent.id, payload.budgetMonthlyCents, 80, true, now)
                }
                logActivity(companyId, "system", "governance", "Governance", "agent.hired_via_approval", "agent", agent.id, "Hired ${agent.name} after approval")
            }

            ApprovalType.BUDGET_OVERRIDE -> {
                val payload = runCatching {
                    AgentActionProtocol.json.decodeFromString<BudgetOverrideApprovalPayload>(approval.payloadJson)
                }.getOrNull() ?: return
                val scopeType = BudgetScopeType.valueOf(payload.scopeType)
                upsertBudgetPolicyInternal(companyId, scopeType, payload.scopeId, payload.newLimitCents, 80, true, now)
                resumeBudgetHeldScope(companyId, scopeType, payload.scopeId, payload.newLimitCents, now)
            }

            ApprovalType.APPROVE_ACTION, ApprovalType.CEO_STRATEGY -> {
                val targetId = approval.targetIssueId ?: return
                val issue = dao.getIssue(companyId, targetId) ?: return
                dao.insertComment(
                    IssueCommentEntity(
                        id = newId(),
                        companyId = companyId,
                        issueId = targetId,
                        authorType = CommentAuthorType.SYSTEM.name,
                        authorId = "governance",
                        authorName = "Governance",
                        body = "Approved: ${approval.title}. Agent may proceed.",
                        createdAt = now,
                    )
                )
                if (issue.status == IssueStatus.BLOCKED.name || issue.status == IssueStatus.IN_REVIEW.name) {
                    dao.upsertIssue(issue.copy(status = IssueStatus.TODO.name, updatedAt = now))
                }
            }
        }
    }

    // --- Budgets & Hard-Stop Auto-Pause ---
    suspend fun assertBudgetAllowsRun(companyId: String, agentId: String, projectId: String?) {
        val company = requireCompany(companyId)
        if (company.status == CompanyStatus.PAUSED.name) {
            throw BudgetHardStopException(
                if (company.pauseReason == "budget") "Company paused: monthly budget hard limit reached"
                else "Company is paused (${company.pauseReason ?: "manual"})"
            )
        }
        val agent = requireAgent(companyId, agentId)
        if (agent.status == AgentStatus.PAUSED.name || agent.status == AgentStatus.TERMINATED.name) {
            throw BudgetHardStopException(
                if (agent.pauseReason == "budget") "${agent.name} paused: agent budget hard limit reached"
                else "${agent.name} is ${agent.status.lowercase()}"
            )
        }
        if (projectId != null) {
            val project = dao.getProject(companyId, projectId)
            if (project?.pauseReason == "budget") {
                throw BudgetHardStopException("Project ${project.name} paused: budget hard limit reached")
            }
        }
    }

    suspend fun upsertBudgetPolicy(
        companyId: String,
        scopeType: BudgetScopeType,
        scopeId: String,
        amountCents: Long,
        warnPercent: Int = 80,
        hardStopEnabled: Boolean = true,
        windowKind: BudgetWindowKind = BudgetWindowKind.MONTHLY,
    ): BudgetPolicyEntity = db.withTransaction {
        requireCompany(companyId)
        val now = clock()
        val policy = upsertBudgetPolicyInternal(
            companyId, scopeType, scopeId, amountCents.coerceAtLeast(0L),
            warnPercent.coerceIn(10, 100), hardStopEnabled, now, windowKind
        )
        // If raised above current spend, clear budget hold automatically.
        val observed = observedSpendFor(companyId, scopeType, scopeId, windowKind, now)
        if (observed < amountCents) {
            resumeBudgetHeldScope(companyId, scopeType, scopeId, amountCents, now)
        }
        logActivity(
            companyId, "user", "board", "You", "budget.policy_saved", "budget_policy", policy.id,
            "Set ${scopeType.label} budget limit to ${formatCents(amountCents)} (warn ${policy.warnPercent}%, hard stop ${if (hardStopEnabled) "ON" else "OFF"})"
        )
        policy
    }

    private suspend fun upsertBudgetPolicyInternal(
        companyId: String,
        scopeType: BudgetScopeType,
        scopeId: String,
        amountCents: Long,
        warnPercent: Int,
        hardStopEnabled: Boolean,
        now: Long,
        windowKind: BudgetWindowKind = BudgetWindowKind.MONTHLY,
    ): BudgetPolicyEntity {
        val existing = dao.getBudgetPolicy(companyId, scopeType.name, scopeId, windowKind.name)
        val policy = BudgetPolicyEntity(
            id = existing?.id ?: newId(),
            companyId = companyId,
            scopeType = scopeType.name,
            scopeId = scopeId,
            windowKind = windowKind.name,
            amountCents = amountCents,
            warnPercent = warnPercent,
            hardStopEnabled = hardStopEnabled,
            isActive = true,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        dao.upsertBudgetPolicy(policy)
        when (scopeType) {
            BudgetScopeType.COMPANY -> dao.getCompany(companyId)?.let { dao.updateCompany(it.copy(budgetMonthlyCents = amountCents, updatedAt = now)) }
            BudgetScopeType.AGENT -> dao.getAgent(companyId, scopeId)?.let { dao.upsertAgent(it.copy(budgetMonthlyCents = amountCents, updatedAt = now)) }
            BudgetScopeType.PROJECT -> dao.getProject(companyId, scopeId)?.let { dao.upsertProject(it.copy(budgetMonthlyCents = amountCents, updatedAt = now)) }
        }
        return policy
    }

    suspend fun recordCostAndEnforceBudgets(
        companyId: String,
        agentId: String,
        issueId: String?,
        projectId: String?,
        goalId: String?,
        runId: String?,
        provider: String,
        model: String,
        inputTokens: Int,
        cachedInputTokens: Int,
        outputTokens: Int,
        costCents: Double,
        costStatus: CostStatus,
    ): List<BudgetIncidentEntity> = db.withTransaction {
        val now = clock()
        val month = currentMonthUtc(now)
        val safeCost = costCents.coerceAtLeast(0.0)
        dao.insertCostEvent(
            CostEventEntity(
                id = newId(),
                companyId = companyId,
                agentId = agentId,
                issueId = issueId,
                projectId = projectId,
                goalId = goalId,
                heartbeatRunId = runId,
                provider = provider,
                model = model,
                inputTokens = inputTokens.coerceAtLeast(0),
                cachedInputTokens = cachedInputTokens.coerceAtLeast(0),
                outputTokens = outputTokens.coerceAtLeast(0),
                costCents = safeCost,
                costStatus = costStatus.name,
                occurredAt = now,
            )
        )
        // Update rollups with UTC month rollover
        val company = requireCompany(companyId)
        val newCompanySpend = (if (company.spendMonthUtc == month) company.spentMonthlyCents else 0.0) + safeCost
        dao.updateCompany(company.copy(spendMonthUtc = month, spentMonthlyCents = newCompanySpend, updatedAt = now))

        val agent = requireAgent(companyId, agentId)
        val newAgentSpend = (if (agent.spendMonthUtc == month) agent.spentMonthlyCents else 0.0) + safeCost
        dao.upsertAgent(agent.copy(spendMonthUtc = month, spentMonthlyCents = newAgentSpend, updatedAt = now))

        if (projectId != null) {
            dao.getProject(companyId, projectId)?.let { project ->
                val newProjSpend = (if (project.spendMonthUtc == month) project.spentMonthlyCents else 0.0) + safeCost
                dao.upsertProject(project.copy(spendMonthUtc = month, spentMonthlyCents = newProjSpend, updatedAt = now))
            }
        }

        val triggered = mutableListOf<BudgetIncidentEntity>()
        val policies = dao.listActiveBudgetPolicies(companyId)
        for (policy in policies) {
            if (policy.amountCents <= 0L) continue
            val scopeType = BudgetScopeType.valueOf(policy.scopeType)
            val relevant = when (scopeType) {
                BudgetScopeType.COMPANY -> policy.scopeId == companyId
                BudgetScopeType.AGENT -> policy.scopeId == agentId
                BudgetScopeType.PROJECT -> policy.scopeId == projectId
            }
            if (!relevant) continue
            val observed = observedSpendFor(companyId, scopeType, policy.scopeId, BudgetWindowKind.valueOf(policy.windowKind), now)
            val warnThreshold = policy.amountCents * (policy.warnPercent / 100.0)

            if (observed >= policy.amountCents && policy.hardStopEnabled) {
                if (dao.findOpenBudgetIncident(companyId, policy.id, "hard_stop") == null) {
                    val inc = BudgetIncidentEntity(
                        id = newId(),
                        companyId = companyId,
                        policyId = policy.id,
                        scopeType = policy.scopeType,
                        scopeId = policy.scopeId,
                        severity = "hard_stop",
                        observedCents = observed,
                        limitCents = policy.amountCents,
                        message = "${scopeType.label} budget hard limit reached (${formatCents(observed.toLong())} / ${formatCents(policy.amountCents)}). Auto-paused.",
                        createdAt = now,
                    )
                    dao.upsertBudgetIncident(inc)
                    triggered += inc
                }
                applyBudgetHardStop(companyId, scopeType, policy.scopeId, now)
            } else if (observed >= warnThreshold) {
                if (dao.findOpenBudgetIncident(companyId, policy.id, "warning") == null) {
                    val inc = BudgetIncidentEntity(
                        id = newId(),
                        companyId = companyId,
                        policyId = policy.id,
                        scopeType = policy.scopeType,
                        scopeId = policy.scopeId,
                        severity = "warning",
                        observedCents = observed,
                        limitCents = policy.amountCents,
                        message = "${scopeType.label} spend crossed ${policy.warnPercent}% warning threshold (${formatCents(observed.toLong())} / ${formatCents(policy.amountCents)}).",
                        createdAt = now,
                    )
                    dao.upsertBudgetIncident(inc)
                    triggered += inc
                    logActivity(companyId, "system", "budget", "Budget Guard", "budget.warning", "budget_incident", inc.id, inc.message)
                }
            }
        }
        triggered
    }

    private suspend fun applyBudgetHardStop(companyId: String, scopeType: BudgetScopeType, scopeId: String, now: Long) {
        when (scopeType) {
            BudgetScopeType.COMPANY -> {
                val c = dao.getCompany(companyId) ?: return
                dao.updateCompany(c.copy(status = CompanyStatus.PAUSED.name, pauseReason = "budget", pausedAt = now, updatedAt = now))
                dao.listQueuedRuns(companyId).forEach {
                    dao.upsertRun(it.copy(status = HeartbeatRunStatus.CANCELLED.name, error = "Cancelled by company budget hard-stop", finishedAt = now))
                }
                logActivity(companyId, "system", "budget", "Budget Guard", "budget.hard_stop", "company", companyId, "Hard-stop auto-paused company ${c.name}")
            }
            BudgetScopeType.AGENT -> {
                val a = dao.getAgent(companyId, scopeId) ?: return
                dao.upsertAgent(a.copy(status = AgentStatus.PAUSED.name, pauseReason = "budget", pausedAt = now, updatedAt = now))
                cancelQueuedRunsForAgent(companyId, scopeId, now)
                logActivity(companyId, "system", "budget", "Budget Guard", "budget.hard_stop", "agent", scopeId, "Hard-stop auto-paused agent ${a.name}")
            }
            BudgetScopeType.PROJECT -> {
                val p = dao.getProject(companyId, scopeId) ?: return
                dao.upsertProject(p.copy(pauseReason = "budget", pausedAt = now, updatedAt = now))
                logActivity(companyId, "system", "budget", "Budget Guard", "budget.hard_stop", "project", scopeId, "Hard-stop auto-paused project ${p.name}")
            }
        }
    }

    private suspend fun resumeBudgetHeldScope(companyId: String, scopeType: BudgetScopeType, scopeId: String, newLimitCents: Long, now: Long) {
        dao.listOpenIncidentsForScope(companyId, scopeType.name, scopeId).forEach {
            dao.upsertBudgetIncident(it.copy(resolved = true, resolvedAt = now))
        }
        when (scopeType) {
            BudgetScopeType.COMPANY -> dao.getCompany(companyId)?.let {
                if (it.pauseReason == "budget") dao.updateCompany(it.copy(status = CompanyStatus.ACTIVE.name, pauseReason = null, pausedAt = null, budgetMonthlyCents = newLimitCents, updatedAt = now))
            }
            BudgetScopeType.AGENT -> dao.getAgent(companyId, scopeId)?.let {
                if (it.pauseReason == "budget") dao.upsertAgent(it.copy(status = AgentStatus.IDLE.name, pauseReason = null, pausedAt = null, budgetMonthlyCents = newLimitCents, updatedAt = now))
            }
            BudgetScopeType.PROJECT -> dao.getProject(companyId, scopeId)?.let {
                if (it.pauseReason == "budget") dao.upsertProject(it.copy(pauseReason = null, pausedAt = null, budgetMonthlyCents = newLimitCents, updatedAt = now))
            }
        }
    }

    private suspend fun observedSpendFor(companyId: String, scopeType: BudgetScopeType, scopeId: String, windowKind: BudgetWindowKind, now: Long): Double {
        if (windowKind == BudgetWindowKind.LIFETIME) {
            return when (scopeType) {
                BudgetScopeType.COMPANY -> dao.sumCompanyLifetimeCost(companyId)
                BudgetScopeType.AGENT -> dao.sumAgentLifetimeCost(companyId, scopeId)
                BudgetScopeType.PROJECT -> dao.sumProjectLifetimeCost(companyId, scopeId)
            }
        }
        val month = currentMonthUtc(now)
        return when (scopeType) {
            BudgetScopeType.COMPANY -> dao.getCompany(companyId)?.let { if (it.spendMonthUtc == month) it.spentMonthlyCents else 0.0 } ?: 0.0
            BudgetScopeType.AGENT -> dao.getAgent(companyId, scopeId)?.let { if (it.spendMonthUtc == month) it.spentMonthlyCents else 0.0 } ?: 0.0
            BudgetScopeType.PROJECT -> dao.getProject(companyId, scopeId)?.let { if (it.spendMonthUtc == month) it.spentMonthlyCents else 0.0 } ?: 0.0
        }
    }

    private suspend fun cancelQueuedRunsForAgent(companyId: String, agentId: String, now: Long) {
        dao.listQueuedRunsForAgent(companyId, agentId).forEach {
            dao.upsertRun(it.copy(status = HeartbeatRunStatus.CANCELLED.name, error = "Cancelled: agent paused", finishedAt = now))
        }
    }

    // --- Secrets ---
    suspend fun saveSecret(companyId: String, name: String, value: String, description: String = ""): SecretMetadataEntity {
        requireCompany(companyId)
        val cleanName = name.trim().uppercase().replace(Regex("[^A-Z0-9_]"), "_")
        require(cleanName.isNotEmpty()) { "Secret name cannot be empty" }
        require(value.isNotEmpty()) { "Secret value cannot be empty" }
        val existing = dao.getSecretByName(companyId, cleanName)
        val vaultKey = existing?.vaultKey ?: "secret_${companyId}_${cleanName}"
        secretsVault.put(vaultKey, value)
        val meta = SecretMetadataEntity(
            id = existing?.id ?: newId(),
            companyId = companyId,
            name = cleanName,
            description = description.trim(),
            vaultKey = vaultKey,
            maskedPreview = maskSecretValue(value),
            updatedAt = clock(),
        )
        dao.upsertSecret(meta)
        logActivity(companyId, "user", "board", "You", "secret.saved", "secret", meta.id, "Saved encrypted secret $cleanName")
        return meta
    }

    suspend fun deleteSecret(companyId: String, secret: SecretMetadataEntity) {
        secretsVault.remove(secret.vaultKey)
        dao.deleteSecret(companyId, secret.id)
        logActivity(companyId, "user", "board", "You", "secret.deleted", "secret", secret.id, "Deleted secret ${secret.name}")
    }

    suspend fun resolveSecretValue(companyId: String, name: String?): String? {
        if (name.isNullOrBlank()) return null
        val meta = dao.getSecretByName(companyId, name.trim()) ?: return null
        return secretsVault.get(meta.vaultKey)
    }

    // --- Routines ---
    suspend fun createRoutine(
        companyId: String,
        name: String,
        promptTemplate: String,
        agentId: String,
        intervalMinutes: Int = 60,
        projectId: String? = null,
        goalId: String? = null,
        priority: IssuePriority = IssuePriority.MEDIUM,
    ): RoutineEntity = db.withTransaction {
        requireCompany(companyId)
        requireAgent(companyId, agentId)
        val now = clock()
        val safeInterval = intervalMinutes.coerceAtLeast(15)
        val routine = RoutineEntity(
            id = newId(),
            companyId = companyId,
            name = name.trim(),
            promptTemplate = promptTemplate.trim(),
            agentId = agentId,
            projectId = projectId,
            goalId = goalId,
            priority = priority.name,
            intervalMinutes = safeInterval,
            status = RoutineStatus.ACTIVE.name,
            nextRunAt = now + safeInterval * 60_000L,
            createdAt = now,
        )
        dao.upsertRoutine(routine)
        logActivity(companyId, "user", "board", "You", "routine.created", "routine", routine.id, "Created routine '${routine.name}' (every ${safeInterval}m)")
        routine
    }

    suspend fun triggerRoutineTask(companyId: String, routineId: String): Pair<RoutineEntity, IssueEntity> = db.withTransaction {
        val routine = dao.getRoutine(companyId, routineId) ?: throw CrossCompanyAccessException("Routine not found")
        val now = clock()
        val issue = createIssue(
            companyId = companyId,
            title = "[Routine] ${routine.name}",
            description = routine.promptTemplate,
            priority = IssuePriority.fromCode(routine.priority),
            status = IssueStatus.TODO,
            projectId = routine.projectId,
            goalId = routine.goalId,
            assigneeAgentId = routine.agentId,
            originKind = "routine",
        )
        val updated = routine.copy(
            lastRunAt = now,
            nextRunAt = now + routine.intervalMinutes * 60_000L,
            runCount = routine.runCount + 1,
        )
        dao.upsertRoutine(updated)
        updated to issue
    }

    // --- Quick Start Seed ---
    suspend fun seedQuickStartCompany(): CompanyEntity {
        val company = createCompany(
            name = "Acme AI Labs",
            description = "Autonomous mobile-first AI company running natively on Android.",
            issuePrefix = "ACM",
            budgetMonthlyCents = 2500L,
            requireHireApproval = true,
        )
        val rootGoal = createGoal(
            company.id,
            title = "Ship a focused productivity app to 10,000 active users",
            description = "Deliver fast mobile UX, retain users via daily value, and keep AI burn under $25/mo.",
            level = GoalLevel.COMPANY,
        )
        val mvpGoal = createGoal(
            company.id,
            title = "Launch v1.0 MVP and onboard first 100 beta users",
            description = "Stabilize onboarding, polish UI copy, and pass smoke tests.",
            level = GoalLevel.TEAM,
            parentId = rootGoal.id,
        )
        val ceo = createAgentDirect(
            companyId = company.id,
            name = "Atlas",
            role = AgentRole.CEO,
            title = "Chief Executive Officer",
            capabilities = "Strategy, delegation, prioritization, executive reviews",
            systemPrompt = "Break company goals into clear tasks, delegate to specialists, and request approval before hiring.",
            budgetMonthlyCents = 1000L,
        )
        val eng = createAgentDirect(
            companyId = company.id,
            name = "Nova",
            role = AgentRole.ENGINEER,
            title = "Lead Engineer",
            capabilities = "Android, Kotlin, APIs, architecture, debugging",
            reportsTo = ceo.id,
            budgetMonthlyCents = 1000L,
        )
        val qa = createAgentDirect(
            companyId = company.id,
            name = "Sentinel",
            role = AgentRole.QA,
            title = "QA Lead",
            capabilities = "Edge-case testing, checklists, release verification",
            reportsTo = ceo.id,
            budgetMonthlyCents = 500L,
        )
        val project = createProject(
            companyId = company.id,
            name = "Mobile App v1",
            description = "Core standalone Android release.",
            goalId = mvpGoal.id,
            leadAgentId = ceo.id,
            budgetMonthlyCents = 2000L,
        )
        val task1 = createIssue(
            companyId = company.id,
            title = "Draft v1.0 launch plan and delegate engineering checks",
            description = "Review MVP goal ancestry and break down remaining blockers for Nova and Sentinel.",
            priority = IssuePriority.HIGH,
            status = IssueStatus.TODO,
            projectId = project.id,
            goalId = mvpGoal.id,
            assigneeAgentId = ceo.id,
        )
        createIssue(
            companyId = company.id,
            title = "Audit offline storage & encrypted secrets flow",
            description = "Verify Room persistence and Keystore AES-GCM secret storage work offline.",
            priority = IssuePriority.MEDIUM,
            status = IssueStatus.TODO,
            projectId = project.id,
            goalId = mvpGoal.id,
            assigneeAgentId = eng.id,
        )
        createIssue(
            companyId = company.id,
            title = "Prepare mobile smoke-test checklist",
            description = "Check atomic task locks, budget hard-stop pauses, and approval gates.",
            priority = IssuePriority.MEDIUM,
            status = IssueStatus.BACKLOG,
            projectId = project.id,
            goalId = mvpGoal.id,
            assigneeAgentId = qa.id,
        )
        addComment(
            company.id,
            task1.id,
            "Tip: Tap 'Run Agent' above to wake Atlas on-device using the offline runner, or switch Atlas to OpenAI/OpenRouter/Claude/Gemini in Team settings!",
            CommentAuthorType.SYSTEM,
            "system",
            "Paperclip"
        )
        val hirePayload = AgentActionProtocol.json.encodeToString(
            HireAgentApprovalPayload(
                name = "Pulse",
                role = AgentRole.CMO.code,
                title = "Growth & Marketing Lead",
                capabilities = "Positioning, launch posts, beta waitlist",
                reportsTo = ceo.id,
                budgetMonthlyCents = 400L,
            )
        )
        requestApproval(
            companyId = company.id,
            type = ApprovalType.HIRE_AGENT,
            title = "Hire Pulse (CMO)",
            description = "Atlas proposes hiring Pulse to run beta launch messaging. Monthly budget cap: $4.00.",
            requestedByAgentId = ceo.id,
            payloadJson = hirePayload,
        )
        createRoutine(
            companyId = company.id,
            name = "Executive standup check-in",
            promptTemplate = "Summarize open blockers across active projects and confirm budget headroom.",
            agentId = ceo.id,
            intervalMinutes = 360,
            projectId = project.id,
            goalId = mvpGoal.id,
            priority = IssuePriority.LOW,
        )
        return company
    }

    // --- Helpers ---
    suspend fun logActivity(
        companyId: String,
        actorType: String,
        actorId: String,
        actorName: String,
        action: String,
        entityType: String,
        entityId: String,
        summary: String,
        runId: String? = null,
    ) {
        dao.insertActivity(
            ActivityLogEntity(
                id = newId(),
                companyId = companyId,
                actorType = actorType,
                actorId = actorId,
                actorName = actorName,
                action = action,
                entityType = entityType,
                entityId = entityId,
                summary = summary,
                runId = runId,
                createdAt = clock(),
            )
        )
    }

    private suspend fun requireCompany(companyId: String): CompanyEntity =
        dao.getCompany(companyId) ?: throw CrossCompanyAccessException("Company not found: $companyId")

    private suspend fun requireGoal(companyId: String, goalId: String): GoalEntity =
        dao.getGoal(companyId, goalId) ?: throw CrossCompanyAccessException("Goal not found in company")

    private suspend fun requireProject(companyId: String, projectId: String): ProjectEntity =
        dao.getProject(companyId, projectId) ?: throw CrossCompanyAccessException("Project not found in company")

    private suspend fun requireAgent(companyId: String, agentId: String): AgentEntity =
        dao.getAgent(companyId, agentId) ?: throw CrossCompanyAccessException("Agent not found in company")

    private suspend fun requireIssue(companyId: String, issueId: String): IssueEntity =
        dao.getIssue(companyId, issueId) ?: throw CrossCompanyAccessException("Task not found in company")
}

fun defaultModelFor(adapterType: AdapterType): String = when (adapterType) {
    AdapterType.LOCAL_SCRIPTED -> "offline-deterministic"
    AdapterType.OPENAI_COMPATIBLE -> "gpt-4o-mini"
    AdapterType.ANTHROPIC -> "claude-sonnet-4-5"
    AdapterType.GEMINI -> "gemini-2.5-flash"
    AdapterType.HTTP_WEBHOOK -> "custom-http"
}

fun formatCents(cents: Long): String {
    val dollars = cents / 100.0
    return "$%.2f".format(dollars)
}

fun formatCentsExact(cents: Double): String {
    val dollars = cents / 100.0
    return if (dollars > 0.0 && dollars < 0.01) "$%.4f".format(dollars) else "$%.2f".format(dollars)
}
