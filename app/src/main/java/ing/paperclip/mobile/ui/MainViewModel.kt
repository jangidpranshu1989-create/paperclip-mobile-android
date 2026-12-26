package ing.paperclip.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ing.paperclip.mobile.AppContainer
import ing.paperclip.mobile.core.engine.HeartbeatOutcome
import ing.paperclip.mobile.core.engine.defaultModelFor
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.core.remote.RemoteCompanySummary
import ing.paperclip.mobile.core.remote.RemoteHealthResult
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class AppUiState(
    val loading: Boolean = true,
    val companies: List<CompanyEntity> = emptyList(),
    val activeCompany: CompanyEntity? = null,
    val goals: List<GoalEntity> = emptyList(),
    val projects: List<ProjectEntity> = emptyList(),
    val agents: List<AgentEntity> = emptyList(),
    val issues: List<IssueEntity> = emptyList(),
    val runs: List<HeartbeatRunEntity> = emptyList(),
    val approvals: List<ApprovalEntity> = emptyList(),
    val budgetPolicies: List<BudgetPolicyEntity> = emptyList(),
    val budgetIncidents: List<BudgetIncidentEntity> = emptyList(),
    val costEvents: List<CostEventEntity> = emptyList(),
    val activityLog: List<ActivityLogEntity> = emptyList(),
    val secrets: List<SecretMetadataEntity> = emptyList(),
    val routines: List<RoutineEntity> = emptyList(),
    val remoteServers: List<RemoteServerEntity> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.DARK,
    val runningIssueIds: Set<String> = emptySet(),
    val runningAgentIds: Set<String> = emptySet(),
    val snackbarMessage: String? = null,
    val remoteHealthPreview: Map<String, RemoteHealthResult> = emptyMap(),
    val remoteCompaniesPreview: Map<String, List<RemoteCompanySummary>> = emptyMap(),
)

private data class CompanySlice(
    val goals: List<GoalEntity> = emptyList(),
    val projects: List<ProjectEntity> = emptyList(),
    val agents: List<AgentEntity> = emptyList(),
    val issues: List<IssueEntity> = emptyList(),
    val runs: List<HeartbeatRunEntity> = emptyList(),
    val approvals: List<ApprovalEntity> = emptyList(),
    val budgetPolicies: List<BudgetPolicyEntity> = emptyList(),
    val budgetIncidents: List<BudgetIncidentEntity> = emptyList(),
    val costEvents: List<CostEventEntity> = emptyList(),
    val activityLog: List<ActivityLogEntity> = emptyList(),
    val secrets: List<SecretMetadataEntity> = emptyList(),
    val routines: List<RoutineEntity> = emptyList(),
)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val dao = container.db.dao()
    private val engine = container.engine
    private val heartbeat = container.heartbeatEngine
    private val portability = container.portability
    private val prefs = container.prefs

    private val runningIssueIds = MutableStateFlow<Set<String>>(emptySet())
    private val runningAgentIds = MutableStateFlow<Set<String>>(emptySet())
    private val snackbar = MutableStateFlow<String?>(null)
    private val remoteHealth = MutableStateFlow<Map<String, RemoteHealthResult>>(emptyMap())
    private val remoteCompanies = MutableStateFlow<Map<String, List<RemoteCompanySummary>>>(emptyMap())

    private val activeCompanyFlow: StateFlow<CompanyEntity?> = combine(
        dao.observeCompanies(),
        prefs.activeCompanyId,
    ) { companies, savedId ->
        companies.firstOrNull { it.id == savedId } ?: companies.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val companySliceFlow: Flow<CompanySlice> = activeCompanyFlow.flatMapLatest { company ->
        if (company == null) {
            flowOf(CompanySlice())
        } else {
            val cid = company.id
            val partA = combine(
                dao.observeGoals(cid),
                dao.observeProjects(cid),
                dao.observeAgents(cid),
                dao.observeIssues(cid),
                dao.observeRuns(cid),
            ) { g, p, a, i, r -> listOf(g, p, a, i, r) }

            val partB = combine(
                dao.observeApprovals(cid),
                dao.observeBudgetPolicies(cid),
                dao.observeBudgetIncidents(cid),
                dao.observeCostEvents(cid),
                dao.observeActivityLog(cid),
            ) { ap, bp, bi, ce, al -> listOf(ap, bp, bi, ce, al) }

            val partC = combine(
                dao.observeSecrets(cid),
                dao.observeRoutines(cid),
            ) { sc, rt -> sc to rt }

            @Suppress("UNCHECKED_CAST")
            combine(partA, partB, partC) { a, b, c ->
                CompanySlice(
                    goals = a[0] as List<GoalEntity>,
                    projects = a[1] as List<ProjectEntity>,
                    agents = a[2] as List<AgentEntity>,
                    issues = a[3] as List<IssueEntity>,
                    runs = a[4] as List<HeartbeatRunEntity>,
                    approvals = b[0] as List<ApprovalEntity>,
                    budgetPolicies = b[1] as List<BudgetPolicyEntity>,
                    budgetIncidents = b[2] as List<BudgetIncidentEntity>,
                    costEvents = b[3] as List<CostEventEntity>,
                    activityLog = b[4] as List<ActivityLogEntity>,
                    secrets = c.first,
                    routines = c.second,
                )
            }
        }
    }

    val uiState: StateFlow<AppUiState> = combine(
        combine(dao.observeCompanies(), activeCompanyFlow, companySliceFlow) { cs, active, slice -> Triple(cs, active, slice) },
        combine(dao.observeRemoteServers(), prefs.themeMode, runningIssueIds, runningAgentIds, snackbar) { rs, tm, ri, ra, sb ->
            listOf(rs, tm, ri, ra, sb)
        },
        combine(remoteHealth, remoteCompanies) { rh, rc -> rh to rc },
    ) { (companies, active, slice), misc, (rh, rc) ->
        @Suppress("UNCHECKED_CAST")
        AppUiState(
            loading = false,
            companies = companies,
            activeCompany = active,
            goals = slice.goals,
            projects = slice.projects,
            agents = slice.agents,
            issues = slice.issues,
            runs = slice.runs,
            approvals = slice.approvals,
            budgetPolicies = slice.budgetPolicies,
            budgetIncidents = slice.budgetIncidents,
            costEvents = slice.costEvents,
            activityLog = slice.activityLog,
            secrets = slice.secrets,
            routines = slice.routines,
            remoteServers = misc[0] as List<RemoteServerEntity>,
            themeMode = misc[1] as ThemeMode,
            runningIssueIds = misc[2] as Set<String>,
            runningAgentIds = misc[3] as Set<String>,
            snackbarMessage = misc[4] as String?,
            remoteHealthPreview = rh,
            remoteCompaniesPreview = rc,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState())

    fun clearSnackbar() { snackbar.value = null }
    private fun toast(msg: String) { snackbar.value = msg }

    // --- Detail Flow Helpers ---
    fun observeComments(issueId: String): Flow<List<IssueCommentEntity>> =
        activeCompanyFlow.flatMapLatest { c -> if (c == null) flowOf(emptyList()) else dao.observeComments(c.id, issueId) }

    fun observeDocuments(issueId: String): Flow<List<IssueDocumentEntity>> =
        activeCompanyFlow.flatMapLatest { c -> if (c == null) flowOf(emptyList()) else dao.observeDocuments(c.id, issueId) }

    fun observeSubtasks(issueId: String): Flow<List<IssueEntity>> =
        activeCompanyFlow.flatMapLatest { c -> if (c == null) flowOf(emptyList()) else dao.observeSubtasks(c.id, issueId) }

    fun observeRunsForIssue(issueId: String): Flow<List<HeartbeatRunEntity>> =
        activeCompanyFlow.flatMapLatest { c -> if (c == null) flowOf(emptyList()) else dao.observeRunsForIssue(c.id, issueId) }

    fun observeRunsForAgent(agentId: String): Flow<List<HeartbeatRunEntity>> =
        activeCompanyFlow.flatMapLatest { c -> if (c == null) flowOf(emptyList()) else dao.observeRunsForAgent(c.id, agentId) }

    fun observeRunEvents(runId: String): Flow<List<HeartbeatRunEventEntity>> =
        activeCompanyFlow.flatMapLatest { c -> if (c == null) flowOf(emptyList()) else dao.observeRunEvents(c.id, runId) }

    suspend fun getGoalAncestry(goalId: String?, projectId: String?): List<GoalEntity> {
        val cid = activeCompanyFlow.value?.id ?: return emptyList()
        return engine.buildGoalAncestry(cid, goalId, projectId)
    }

    // --- Companies ---
    fun quickStartCompany() = launchSafe("Failed to initialize starter company") {
        val company = engine.seedQuickStartCompany()
        prefs.setActiveCompanyId(company.id)
        prefs.setOnboardingDone(true)
        toast("Created ${company.name} with 3 agents & starter tasks")
    }

    fun createCompany(name: String, description: String, prefix: String, budgetDollars: Double) =
        launchSafe("Could not create company") {
            require(name.isNotBlank()) { "Company name is required" }
            val company = engine.createCompany(
                name = name,
                description = description,
                issuePrefix = prefix.ifBlank { null },
                budgetMonthlyCents = (budgetDollars * 100).toLong().coerceAtLeast(0L),
            )
            prefs.setActiveCompanyId(company.id)
            prefs.setOnboardingDone(true)
            toast("Created ${company.name}")
        }

    fun switchCompany(companyId: String) = viewModelScope.launch { prefs.setActiveCompanyId(companyId) }

    fun toggleCompanyPause(pause: Boolean) = launchSafe("Could not update company") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.toggleCompanyPause(c.id, pause)
        toast(if (pause) "${c.name} paused" else "${c.name} resumed")
    }

    fun deleteActiveCompany() = launchSafe("Could not delete company") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.deleteCompany(c.id)
        toast("Deleted ${c.name}")
    }

    // --- Tasks ---
    fun createIssue(
        title: String,
        description: String,
        priority: IssuePriority,
        assigneeAgentId: String?,
        goalId: String?,
        projectId: String?,
        parentId: String? = null,
    ) = launchSafe("Could not create task") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        require(title.isNotBlank()) { "Task title is required" }
        val created = engine.createIssue(
            companyId = c.id,
            title = title,
            description = description,
            priority = priority,
            status = IssueStatus.TODO,
            projectId = projectId,
            goalId = goalId,
            parentId = parentId,
            assigneeAgentId = assigneeAgentId,
        )
        toast("Created ${created.identifier}")
    }

    fun updateIssueStatus(issueId: String, status: IssueStatus) = launchSafe("Could not update status") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.updateIssueStatus(c.id, issueId, status)
    }

    fun assignIssue(issueId: String, agentId: String?) = launchSafe("Could not assign task") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.assignIssue(c.id, issueId, agentId)
    }

    fun addComment(issueId: String, body: String) = launchSafe("Could not post message") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        if (body.isBlank()) return@launchSafe
        engine.addComment(c.id, issueId, body, CommentAuthorType.USER, "board", "You")
    }

    fun saveDocument(issueId: String, title: String, content: String) = launchSafe("Could not save document") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.saveDocument(c.id, issueId, title, content, "note", "You")
        toast("Saved '$title'")
    }

    // --- Heartbeats ---
    fun runAgentOnIssue(issueId: String, agentId: String?) = launchSafe("Agent run failed") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        val targetAgent = agentId ?: uiState.value.agents.firstOrNull { it.status != AgentStatus.PAUSED.name }?.id
            ?: return@launchSafe toast("Hire an agent first in Team")
        runningIssueIds.update { it + issueId }
        runningAgentIds.update { it + targetAgent }
        try {
            when (val outcome = heartbeat.wakeAgent(c.id, targetAgent, issueId, InvocationSource.ON_DEMAND)) {
                is HeartbeatOutcome.Succeeded -> toast("Done: ${outcome.summary.take(90)}")
                is HeartbeatOutcome.Blocked -> toast("Blocked: ${outcome.reason}")
                is HeartbeatOutcome.Skipped -> toast(outcome.reason)
                is HeartbeatOutcome.Failed -> toast("Failed: ${outcome.error.take(100)}")
            }
        } finally {
            runningIssueIds.update { it - issueId }
            runningAgentIds.update { it - targetAgent }
        }
    }

    fun wakeAgent(agentId: String) = launchSafe("Could not wake agent") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        runningAgentIds.update { it + agentId }
        try {
            when (val outcome = heartbeat.wakeAgent(c.id, agentId, null, InvocationSource.ON_DEMAND)) {
                is HeartbeatOutcome.Succeeded -> toast("Run OK: ${outcome.summary.take(80)}")
                is HeartbeatOutcome.Blocked -> toast("Blocked: ${outcome.reason}")
                is HeartbeatOutcome.Skipped -> toast(outcome.reason)
                is HeartbeatOutcome.Failed -> toast("Failed: ${outcome.error.take(90)}")
            }
        } finally {
            runningAgentIds.update { it - agentId }
        }
    }

    fun wakeAllIdleAgents() = launchSafe("Team wake failed") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        val idle = uiState.value.agents.filter { it.status == AgentStatus.IDLE.name || it.status == AgentStatus.ACTIVE.name }
        if (idle.isEmpty()) { toast("No idle agents to wake"); return@launchSafe }
        var ran = 0
        for (a in idle) {
            runningAgentIds.update { it + a.id }
            try {
                val res = heartbeat.wakeAgent(c.id, a.id, null, InvocationSource.ON_DEMAND)
                if (res is HeartbeatOutcome.Succeeded) ran++
            } finally {
                runningAgentIds.update { it - a.id }
            }
        }
        toast("Team heartbeat finished ($ran completed work)")
    }

    // --- Agents ---
    fun hireAgent(
        name: String,
        role: AgentRole,
        title: String,
        capabilities: String,
        reportsTo: String?,
        adapterType: AdapterType,
        model: String,
        endpointUrl: String,
        secretName: String?,
        budgetDollars: Double,
        intervalMinutes: Int,
        systemPrompt: String,
    ) = launchSafe("Could not hire agent") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        require(name.isNotBlank()) { "Agent name is required" }
        val agent = engine.createAgentDirect(
            companyId = c.id,
            name = name,
            role = role,
            title = title,
            capabilities = capabilities,
            systemPrompt = systemPrompt,
            reportsTo = reportsTo,
            adapterType = adapterType,
            model = model.ifBlank { defaultModelFor(adapterType) },
            endpointUrl = endpointUrl,
            apiKeySecretName = secretName,
            budgetMonthlyCents = (budgetDollars * 100).toLong().coerceAtLeast(0L),
            heartbeatIntervalMinutes = intervalMinutes,
        )
        toast("Hired ${agent.name} (${role.label})")
    }

    fun updateAgent(agent: AgentEntity) = launchSafe("Could not save agent") {
        engine.updateAgent(agent)
        toast("Saved ${agent.name}")
    }

    fun toggleAgentPause(agentId: String, pause: Boolean) = launchSafe("Could not update agent") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.setAgentPaused(c.id, agentId, pause)
    }

    // --- Goals & Projects ---
    fun createGoal(title: String, description: String, level: GoalLevel, parentId: String?) = launchSafe("Could not create goal") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        require(title.isNotBlank()) { "Goal title is required" }
        engine.createGoal(c.id, title, description, level, parentId)
        toast("Created goal")
    }

    fun updateGoalStatus(goalId: String, status: GoalStatus) = launchSafe("Could not update goal") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.updateGoalStatus(c.id, goalId, status)
    }

    fun createProject(name: String, description: String, goalId: String?, leadAgentId: String?, budgetDollars: Double) =
        launchSafe("Could not create project") {
            val c = activeCompanyFlow.value ?: return@launchSafe
            require(name.isNotBlank()) { "Project name is required" }
            engine.createProject(c.id, name, description, goalId, leadAgentId, (budgetDollars * 100).toLong())
            toast("Created project $name")
        }

    // --- Approvals ---
    fun decideApproval(approvalId: String, approve: Boolean, note: String = "") = launchSafe("Approval update failed") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.decideApproval(c.id, approvalId, approve, note)
        toast(if (approve) "Approved" else "Rejected")
    }

    // --- Budgets ---
    fun saveBudgetPolicy(scopeType: BudgetScopeType, scopeId: String, limitDollars: Double, warnPercent: Int, hardStop: Boolean) =
        launchSafe("Could not save budget policy") {
            val c = activeCompanyFlow.value ?: return@launchSafe
            engine.upsertBudgetPolicy(c.id, scopeType, scopeId, (limitDollars * 100).toLong().coerceAtLeast(0L), warnPercent, hardStop)
            toast("Budget policy updated")
        }

    // --- Secrets ---
    fun saveSecret(name: String, value: String, description: String) = launchSafe("Could not encrypt secret") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.saveSecret(c.id, name, value, description)
        toast("Encrypted & saved $name")
    }

    fun deleteSecret(secret: SecretMetadataEntity) = launchSafe("Could not delete secret") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        engine.deleteSecret(c.id, secret)
        toast("Removed ${secret.name}")
    }

    // --- Routines ---
    fun createRoutine(name: String, prompt: String, agentId: String, intervalMinutes: Int) = launchSafe("Could not create routine") {
        val c = activeCompanyFlow.value ?: return@launchSafe
        require(name.isNotBlank()) { "Routine name required" }
        engine.createRoutine(c.id, name, prompt, agentId, intervalMinutes)
        toast("Scheduled routine '$name'")
    }

    fun toggleRoutineStatus(routine: RoutineEntity) = launchSafe("Could not toggle routine") {
        val next = if (routine.status == RoutineStatus.ACTIVE.name) RoutineStatus.PAUSED.name else RoutineStatus.ACTIVE.name
        dao.upsertRoutine(routine.copy(status = next))
    }

    fun runRoutineNow(routine: RoutineEntity) = launchSafe("Routine execution failed") {
        val (_, issue) = engine.triggerRoutineTask(routine.companyId, routine.id)
        runningIssueIds.update { it + issue.id }
        runningAgentIds.update { it + routine.agentId }
        try {
            heartbeat.wakeAgent(routine.companyId, routine.agentId, issue.id, InvocationSource.ROUTINE)
            toast("Ran routine '${routine.name}' → ${issue.identifier}")
        } finally {
            runningIssueIds.update { it - issue.id }
            runningAgentIds.update { it - routine.agentId }
        }
    }

    // --- Portability ---
    suspend fun exportActiveCompanyJson(): String? {
        val c = activeCompanyFlow.value ?: return null
        return runCatching { portability.exportCompanyJson(c.id) }
            .onFailure { toast("Export failed: ${it.message}") }
            .getOrNull()
    }

    fun importCompanyJson(rawJson: String) = launchSafe("Invalid company JSON") {
        val imported = portability.importCompanyJson(rawJson)
        prefs.setActiveCompanyId(imported.id)
        prefs.setOnboardingDone(true)
        toast("Imported ${imported.name}")
    }

    // --- Remote Server Companion ---
    fun addRemoteServer(label: String, baseUrl: String, token: String) = launchSafe("Could not save server") {
        require(baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) { "URL must start with http:// or https://" }
        val id = UUID.randomUUID().toString()
        val tokenKey = if (token.isNotBlank()) "remote_token_$id".also { container.secretsVault.put(it, token.trim()) } else null
        dao.upsertRemoteServer(
            RemoteServerEntity(id = id, label = label.trim().ifEmpty { baseUrl }, baseUrl = baseUrl.trim(), tokenVaultKey = tokenKey, createdAt = System.currentTimeMillis())
        )
        toast("Added remote server")
    }

    fun testRemoteServer(server: RemoteServerEntity) = launchSafe("Connection failed") {
        val token = server.tokenVaultKey?.let { container.secretsVault.get(it) }
        val health = container.remoteClient.checkHealth(server.baseUrl, token)
        remoteHealth.update { it + (server.id to health) }
        dao.upsertRemoteServer(
            server.copy(lastHealthStatus = if (health.ok) "ok (${health.version})" else "error", lastCheckedAt = System.currentTimeMillis())
        )
        if (health.ok) {
            val comps = runCatching { container.remoteClient.fetchCompanies(server.baseUrl, token) }.getOrDefault(emptyList())
            remoteCompanies.update { it + (server.id to comps) }
            toast("Connected (${comps.size} remote companies)")
        } else {
            toast("Health error: ${health.message}")
        }
    }

    fun deleteRemoteServer(server: RemoteServerEntity) = launchSafe("Could not delete server") {
        server.tokenVaultKey?.let { container.secretsVault.remove(it) }
        dao.deleteRemoteServer(server.id)
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefs.setThemeMode(mode) }

    private fun launchSafe(fallback: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }.onFailure { toast(it.message ?: fallback) }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(container) as T
    }
}
