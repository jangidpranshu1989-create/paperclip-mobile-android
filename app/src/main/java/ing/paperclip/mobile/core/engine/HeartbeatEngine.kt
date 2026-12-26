package ing.paperclip.mobile.core.engine

import ing.paperclip.mobile.core.adapter.AdapterExecutionRequest
import ing.paperclip.mobile.core.adapter.AdapterRegistry
import ing.paperclip.mobile.core.db.PaperclipDatabase
import ing.paperclip.mobile.core.model.*
import kotlinx.serialization.encodeToString
import java.util.UUID

sealed class HeartbeatOutcome {
    data class Succeeded(val run: HeartbeatRunEntity, val summary: String, val actionsExecuted: Int) : HeartbeatOutcome()
    data class Skipped(val reason: String) : HeartbeatOutcome()
    data class Blocked(val reason: String) : HeartbeatOutcome()
    data class Failed(val run: HeartbeatRunEntity?, val error: String) : HeartbeatOutcome()
}

/**
 * Full on-device heartbeat orchestration engine mirroring Paperclip server's invariants:
 * 1. Budget & pause pre-flight gate.
 * 2. Atomic task checkout (prevents double-claiming, supports stale-run adoption).
 * 3. Goal-ancestry + org chart + thread + persistent session context assembly.
 * 4. Adapter execution (OpenAI/OpenRouter/Ollama, Anthropic, Gemini, HTTP Webhook, Local Offline).
 * 5. Token/cost ledger write + automatic budget warn/hard-stop enforcement.
 * 6. Structured action execution (comments, docs, subtasks, delegation, approvals, status updates).
 * 7. Guaranteed lock release + immutable run events + activity log.
 */
class HeartbeatEngine(
    private val db: PaperclipDatabase,
    private val engine: ControlPlaneEngine,
    private val adapterRegistry: AdapterRegistry,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val dao = db.dao()

    suspend fun wakeAgent(
        companyId: String,
        agentId: String,
        issueId: String? = null,
        source: InvocationSource = InvocationSource.ON_DEMAND,
    ): HeartbeatOutcome {
        val company = dao.getCompany(companyId) ?: return HeartbeatOutcome.Failed(null, "Company not found")
        val agent = dao.getAgent(companyId, agentId) ?: return HeartbeatOutcome.Failed(null, "Agent not found")

        val targetIssue = if (issueId != null) {
            dao.getIssue(companyId, issueId) ?: return HeartbeatOutcome.Failed(null, "Task not found")
        } else {
            dao.listOpenIssuesForAgent(companyId, agentId).firstOrNull()
                ?: return HeartbeatOutcome.Skipped("${agent.name} has no open assigned tasks")
        }

        try {
            engine.assertBudgetAllowsRun(companyId, agentId, targetIssue.projectId)
        } catch (e: BudgetHardStopException) {
            return HeartbeatOutcome.Blocked(e.message ?: "Blocked by budget or pause policy")
        }

        val now = clock()
        val runId = UUID.randomUUID().toString()
        val adapterType = AdapterType.fromCode(agent.adapterType)
        var run = HeartbeatRunEntity(
            id = runId,
            companyId = companyId,
            agentId = agentId,
            issueId = targetIssue.id,
            invocationSource = source.name,
            status = HeartbeatRunStatus.QUEUED.name,
            adapterType = adapterType.name,
            model = agent.model,
            createdAt = now,
        )
        dao.upsertRun(run)

        var seq = 1
        suspend fun emit(level: String, type: String, message: String) {
            dao.insertRunEvent(
                HeartbeatRunEventEntity(
                    id = UUID.randomUUID().toString(),
                    companyId = companyId,
                    runId = runId,
                    seq = seq++,
                    level = level,
                    eventType = type,
                    message = message,
                    createdAt = clock(),
                )
            )
        }

        // 1. Atomic checkout lock
        val checkout = try {
            engine.checkoutIssue(companyId, targetIssue.id, agentId, runId)
        } catch (e: CheckoutConflictException) {
            val failed = run.copy(status = HeartbeatRunStatus.CANCELLED.name, error = e.message, finishedAt = clock())
            dao.upsertRun(failed)
            return HeartbeatOutcome.Blocked(e.message ?: "Task locked by another active run")
        } catch (e: Exception) {
            val failed = run.copy(status = HeartbeatRunStatus.FAILED.name, error = e.message, finishedAt = clock())
            dao.upsertRun(failed)
            return HeartbeatOutcome.Failed(failed, e.message ?: "Checkout failed")
        }

        run = run.copy(status = HeartbeatRunStatus.RUNNING.name, startedAt = clock())
        dao.upsertRun(run)
        dao.upsertAgent(agent.copy(status = AgentStatus.RUNNING.name, lastHeartbeatAt = clock(), updatedAt = clock()))
        emit("info", "run.started", "Checked out ${checkout.issue.identifier}${if (checkout.adoptedStaleLock) " (adopted stale lock)" else ""} via ${source.label}")

        try {
            // 2. Context assembly (goal ancestry + org chart + thread + documents + session)
            val goalAncestry = engine.buildGoalAncestry(companyId, checkout.issue.goalId, checkout.issue.projectId)
            val peers = dao.listAgents(companyId)
            val comments = dao.listComments(companyId, checkout.issue.id)
            val documents = dao.listDocuments(companyId, checkout.issue.id)
            val priorSession = dao.getTaskSession(companyId, agentId, checkout.issue.id)
            val apiKey = engine.resolveSecretValue(companyId, agent.apiKeySecretName)

            val systemPrompt = buildSystemPrompt(company, agent, peers)
            val userPrompt = buildUserPrompt(checkout.issue, goalAncestry, comments, documents, priorSession)
            emit("info", "context.ready", "Loaded ${goalAncestry.size} goal(s), ${comments.size} comment(s), ${documents.size} doc(s)")

            // 3. Execute adapter
            val adapter = adapterRegistry.get(adapterType)
            val result = adapter.execute(
                AdapterExecutionRequest(
                    runId = runId,
                    company = company,
                    agent = agent,
                    issue = checkout.issue,
                    goalAncestry = goalAncestry,
                    orgPeers = peers,
                    comments = comments,
                    documents = documents,
                    priorSessionSummary = priorSession?.sessionSummary,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    apiKey = apiKey,
                    onEvent = ::emit,
                )
            )

            // 4. Parse & execute structured control-plane actions
            val parsed = AgentActionProtocol.parse(result.rawOutput)
            var actionsExecuted = 0
            for (action in parsed.actions) {
                executeAction(company, agent, checkout.issue, peers, runId, action, ::emit)
                actionsExecuted++
            }

            // 5. Persist task session memory
            dao.upsertTaskSession(
                AgentTaskSessionEntity(
                    id = priorSession?.id ?: UUID.randomUUID().toString(),
                    companyId = companyId,
                    agentId = agentId,
                    issueId = checkout.issue.id,
                    sessionSummary = parsed.sessionSummary ?: parsed.summary,
                    turnCount = (priorSession?.turnCount ?: 0) + 1,
                    lastRunId = runId,
                    updatedAt = clock(),
                )
            )

            // 6. Record usage/cost and enforce budget warn/hard-stop
            val costCents = (result.reportedCostCents ?: 0.0).coerceAtLeast(0.0)
            val incidents = engine.recordCostAndEnforceBudgets(
                companyId = companyId,
                agentId = agentId,
                issueId = checkout.issue.id,
                projectId = checkout.issue.projectId,
                goalId = checkout.issue.goalId,
                runId = runId,
                provider = result.provider,
                model = result.model,
                inputTokens = result.inputTokens,
                cachedInputTokens = result.cachedInputTokens,
                outputTokens = result.outputTokens,
                costCents = costCents,
                costStatus = result.costStatus,
            )
            incidents.forEach { inc -> emit(if (inc.severity == "hard_stop") "error" else "warn", "budget.${inc.severity}", inc.message) }

            val finished = run.copy(
                status = HeartbeatRunStatus.SUCCEEDED.name,
                summary = parsed.summary,
                model = result.model,
                inputTokens = result.inputTokens,
                cachedInputTokens = result.cachedInputTokens,
                outputTokens = result.outputTokens,
                costCents = costCents,
                costStatus = result.costStatus.name,
                finishedAt = clock(),
            )
            dao.upsertRun(finished)
            emit("info", "run.succeeded", "${parsed.summary} ($actionsExecuted actions, ${result.inputTokens + result.outputTokens} tokens)")
            engine.logActivity(companyId, "agent", agentId, agent.name, "heartbeat.succeeded", "heartbeat_run", runId, "${agent.name} completed ${checkout.issue.identifier}: ${parsed.summary}", runId)
            return HeartbeatOutcome.Succeeded(finished, parsed.summary, actionsExecuted)
        } catch (e: Exception) {
            val msg = e.message ?: e::class.simpleName ?: "Unknown execution failure"
            val failed = run.copy(
                status = HeartbeatRunStatus.FAILED.name,
                error = msg,
                finishedAt = clock(),
            )
            dao.upsertRun(failed)
            dao.getAgent(companyId, agentId)?.let { fresh ->
                if (fresh.pauseReason != "budget") {
                    dao.upsertAgent(fresh.copy(status = AgentStatus.ERROR.name, errorReason = msg, updatedAt = clock()))
                }
            }
            emit("error", "run.failed", msg)
            engine.logActivity(companyId, "agent", agentId, agent.name, "heartbeat.failed", "heartbeat_run", runId, "${agent.name} failed on ${checkout.issue.identifier}: $msg", runId)
            return HeartbeatOutcome.Failed(failed, msg)
        } finally {
            // Release lock safely and restore IDLE unless paused/error
            engine.releaseIssueCheckout(companyId, targetIssue.id, runId)
            dao.getAgent(companyId, agentId)?.let { fresh ->
                if (fresh.status == AgentStatus.RUNNING.name) {
                    dao.upsertAgent(fresh.copy(status = AgentStatus.IDLE.name, updatedAt = clock()))
                }
            }
        }
    }

    private suspend fun executeAction(
        company: CompanyEntity,
        agent: AgentEntity,
        issue: IssueEntity,
        peers: List<AgentEntity>,
        runId: String,
        action: AgentActionPayload,
        emit: suspend (String, String, String) -> Unit,
    ) {
        when (action.type.lowercase()) {
            "comment" -> {
                val body = action.body?.trim().orEmpty()
                if (body.isNotEmpty()) {
                    engine.addComment(company.id, issue.id, body, CommentAuthorType.AGENT, agent.id, agent.name, runId)
                    emit("info", "action.comment", "Posted thread comment")
                }
            }
            "save_document" -> {
                val content = action.body?.trim().orEmpty()
                if (content.isNotEmpty()) {
                    engine.saveDocument(
                        company.id, issue.id,
                        action.documentTitle ?: "Notes",
                        content,
                        action.documentKind ?: "plan",
                        agent.name
                    )
                    emit("info", "action.document", "Saved doc '${action.documentTitle ?: "Notes"}'")
                }
            }
            "create_subtask" -> {
                val title = action.title?.trim().orEmpty()
                if (title.isNotEmpty()) {
                    val assignee = action.assigneeAgentName?.let { name ->
                        peers.firstOrNull { it.name.equals(name, true) }?.id
                    }
                    val created = engine.createIssue(
                        companyId = company.id,
                        title = title,
                        description = action.description.orEmpty(),
                        priority = AgentActionProtocol.normalizePriority(action.priority),
                        status = IssueStatus.TODO,
                        projectId = issue.projectId,
                        goalId = issue.goalId,
                        parentId = issue.id,
                        assigneeAgentId = assignee,
                        createdByAgentId = agent.id,
                        originKind = "agent_delegation",
                    )
                    emit("info", "action.subtask", "Created subtask ${created.identifier}")
                }
            }
            "delegate" -> {
                val target = action.assigneeAgentName?.let { name ->
                    peers.firstOrNull { it.name.equals(name, true) }
                }
                if (target != null) {
                    engine.assignIssue(company.id, issue.id, target.id, "agent", agent.id, agent.name, runId)
                    if (!action.body.isNullOrBlank()) {
                        engine.addComment(company.id, issue.id, action.body, CommentAuthorType.AGENT, agent.id, agent.name, runId)
                    }
                    emit("info", "action.delegate", "Delegated ${issue.identifier} to ${target.name}")
                }
            }
            "request_hire_approval" -> {
                val hireName = action.title?.trim().orEmpty().ifEmpty { "New Specialist" }
                val role = AgentRole.fromCode(action.role ?: "general")
                val payload = AgentActionProtocol.json.encodeToString(
                    HireAgentApprovalPayload(
                        name = hireName,
                        role = role.code,
                        title = role.label,
                        capabilities = action.reason ?: action.description.orEmpty(),
                        reportsTo = agent.id,
                    )
                )
                engine.requestApproval(
                    companyId = company.id,
                    type = ApprovalType.HIRE_AGENT,
                    title = "Hire $hireName (${role.label})",
                    description = action.reason ?: action.description ?: "Requested by ${agent.name}",
                    requestedByAgentId = agent.id,
                    targetIssueId = issue.id,
                    payloadJson = payload,
                )
                emit("info", "action.approval", "Requested hire approval for $hireName")
            }
            "request_action_approval" -> {
                engine.requestApproval(
                    companyId = company.id,
                    type = ApprovalType.APPROVE_ACTION,
                    title = action.title ?: "Action approval for ${issue.identifier}",
                    description = action.description ?: action.body ?: action.reason ?: "Requested by ${agent.name}",
                    requestedByAgentId = agent.id,
                    targetIssueId = issue.id,
                )
                engine.updateIssueStatus(company.id, issue.id, IssueStatus.BLOCKED, "agent", agent.id, agent.name, runId)
                emit("info", "action.approval", "Requested action approval and moved task to Blocked")
            }
            "update_status" -> {
                val st = AgentActionProtocol.normalizeStatus(action.status)
                if (st != null) {
                    engine.updateIssueStatus(company.id, issue.id, st, "agent", agent.id, agent.name, runId)
                    emit("info", "action.status", "Updated status → ${st.label}")
                }
            }
            "mark_blocked" -> {
                if (!action.reason.isNullOrBlank()) {
                    engine.addComment(company.id, issue.id, "Blocked: ${action.reason}", CommentAuthorType.AGENT, agent.id, agent.name, runId)
                }
                engine.updateIssueStatus(company.id, issue.id, IssueStatus.BLOCKED, "agent", agent.id, agent.name, runId)
                emit("warn", "action.blocked", action.reason ?: "Marked blocked")
            }
            "complete_task" -> {
                if (!action.body.isNullOrBlank()) {
                    engine.addComment(company.id, issue.id, action.body, CommentAuthorType.AGENT, agent.id, agent.name, runId)
                }
                engine.updateIssueStatus(company.id, issue.id, IssueStatus.DONE, "agent", agent.id, agent.name, runId)
                emit("info", "action.complete", "Marked ${issue.identifier} Done")
            }
        }
    }

    private fun buildSystemPrompt(company: CompanyEntity, agent: AgentEntity, peers: List<AgentEntity>): String = buildString {
        appendLine("Company: ${company.name} (${company.issuePrefix})")
        if (company.description.isNotBlank()) appendLine("Mission: ${company.description}")
        appendLine("You are ${agent.name}, ${agent.title} (role: ${agent.role}).")
        if (agent.capabilities.isNotBlank()) appendLine("Capabilities: ${agent.capabilities}")
        if (agent.systemPrompt.isNotBlank()) appendLine("Role instructions: ${agent.systemPrompt}")
        appendLine("Org roster: ${peers.joinToString(", ") { "${it.name} (${AgentRole.fromCode(it.role).label})" }}")
        appendLine()
        appendLine(AgentActionProtocol.PROTOCOL_INSTRUCTIONS)
    }

    private fun buildUserPrompt(
        issue: IssueEntity,
        goalAncestry: List<GoalEntity>,
        comments: List<IssueCommentEntity>,
        documents: List<IssueDocumentEntity>,
        priorSession: AgentTaskSessionEntity?,
    ): String = buildString {
        if (goalAncestry.isNotEmpty()) {
            appendLine("Goal Ancestry (WHY this work matters):")
            goalAncestry.forEachIndexed { idx, g -> appendLine("  ${idx + 1}. [${g.level}] ${g.title}") }
            appendLine()
        }
        appendLine("Assigned Task: ${issue.identifier} — ${issue.title}")
        appendLine("Status: ${issue.status} | Priority: ${issue.priority}")
        if (issue.description.isNotBlank()) appendLine("Description:\n${issue.description}")
        if (priorSession != null) {
            appendLine("\nPrior session memory (turn ${priorSession.turnCount}):\n${priorSession.sessionSummary}")
        }
        if (documents.isNotEmpty()) {
            appendLine("\nAttached Documents:")
            documents.take(3).forEach { doc -> appendLine("- ${doc.title}: ${doc.contentMarkdown.take(500)}") }
        }
        if (comments.isNotEmpty()) {
            appendLine("\nRecent Thread:")
            comments.takeLast(8).forEach { c -> appendLine("- ${c.authorName} (${c.authorType}): ${c.body.take(400)}") }
        }
    }
}
