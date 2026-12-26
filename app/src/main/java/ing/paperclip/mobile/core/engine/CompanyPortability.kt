package ing.paperclip.mobile.core.engine

import androidx.room.withTransaction
import ing.paperclip.mobile.core.db.PaperclipDatabase
import ing.paperclip.mobile.core.model.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class CompanyExportBundle(
    val formatVersion: Int = 1,
    val exportedAt: Long,
    val company: CompanyEntity,
    val goals: List<GoalEntity>,
    val projects: List<ProjectEntity>,
    val agents: List<AgentEntity>,
    val issues: List<IssueEntity>,
    val routines: List<RoutineEntity>,
    val budgetPolicies: List<BudgetPolicyEntity>,
    // Secrets are intentionally scrubbed — only names are listed for user guidance.
    val requiredSecretNames: List<String> = emptyList(),
)

class CompanyPortability(
    private val db: PaperclipDatabase,
    private val engine: ControlPlaneEngine,
) {
    private val dao = db.dao()
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    suspend fun exportCompanyJson(companyId: String): String {
        val company = dao.getCompany(companyId) ?: throw CrossCompanyAccessException("Company not found")
        val agents = dao.listAgents(companyId)
        val secretNames = agents.mapNotNull { it.apiKeySecretName }.distinct().sorted()
        val bundle = CompanyExportBundle(
            exportedAt = System.currentTimeMillis(),
            company = company.copy(spentMonthlyCents = 0.0),
            goals = dao.listGoals(companyId),
            projects = dao.listProjects(companyId).map { it.copy(spentMonthlyCents = 0.0) },
            agents = agents.map {
                it.copy(
                    status = AgentStatus.IDLE.name,
                    spentMonthlyCents = 0.0,
                    pauseReason = null,
                    pausedAt = null,
                    errorReason = null,
                    // Preserve secret name reference without exporting secret material
                )
            },
            issues = dao.listIssues(companyId).map {
                it.copy(checkoutRunId = null, executionRunId = null, executionLockedAt = null)
            },
            routines = dao.listRoutines(companyId),
            budgetPolicies = dao.listActiveBudgetPolicies(companyId),
            requiredSecretNames = secretNames,
        )
        engine.logActivity(companyId, "user", "board", "You", "company.exported", "company", companyId, "Exported portable JSON bundle (secrets scrubbed)")
        return json.encodeToString(bundle)
    }

    suspend fun importCompanyJson(rawJson: String): CompanyEntity = db.withTransaction {
        val bundle = json.decodeFromString<CompanyExportBundle>(rawJson)
        val now = System.currentTimeMillis()
        val newCompanyId = UUID.randomUUID().toString()
        val existingPrefixes = dao.listCompanies().map { it.issuePrefix }.toSet()
        var prefix = bundle.company.issuePrefix.take(5).ifEmpty { "IMP" }
        var n = 1
        while (prefix in existingPrefixes) {
            prefix = "${bundle.company.issuePrefix.take(3)}$n"
            n++
        }

        val goalMap = bundle.goals.associate { it.id to UUID.randomUUID().toString() }
        val agentMap = bundle.agents.associate { it.id to UUID.randomUUID().toString() }
        val projectMap = bundle.projects.associate { it.id to UUID.randomUUID().toString() }
        val issueMap = bundle.issues.associate { it.id to UUID.randomUUID().toString() }

        val importedCompany = bundle.company.copy(
            id = newCompanyId,
            issuePrefix = prefix,
            name = "${bundle.company.name} (Imported)",
            status = CompanyStatus.ACTIVE.name,
            spentMonthlyCents = 0.0,
            pauseReason = null,
            pausedAt = null,
            createdAt = now,
            updatedAt = now,
        )
        dao.insertCompany(importedCompany)

        bundle.goals.forEach { g ->
            dao.upsertGoal(
                g.copy(
                    id = goalMap.getValue(g.id),
                    companyId = newCompanyId,
                    parentId = g.parentId?.let { goalMap[it] },
                    ownerAgentId = g.ownerAgentId?.let { agentMap[it] },
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
        bundle.agents.forEach { a ->
            dao.upsertAgent(
                a.copy(
                    id = agentMap.getValue(a.id),
                    companyId = newCompanyId,
                    reportsTo = a.reportsTo?.let { agentMap[it] },
                    status = AgentStatus.IDLE.name,
                    spentMonthlyCents = 0.0,
                    pauseReason = null,
                    pausedAt = null,
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
        bundle.projects.forEach { p ->
            dao.upsertProject(
                p.copy(
                    id = projectMap.getValue(p.id),
                    companyId = newCompanyId,
                    goalId = p.goalId?.let { goalMap[it] },
                    leadAgentId = p.leadAgentId?.let { agentMap[it] },
                    spentMonthlyCents = 0.0,
                    pauseReason = null,
                    pausedAt = null,
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
        bundle.issues.forEach { i ->
            dao.upsertIssue(
                i.copy(
                    id = issueMap.getValue(i.id),
                    companyId = newCompanyId,
                    identifier = "$prefix-${i.issueNumber}",
                    projectId = i.projectId?.let { projectMap[it] },
                    goalId = i.goalId?.let { goalMap[it] },
                    parentId = i.parentId?.let { issueMap[it] },
                    assigneeAgentId = i.assigneeAgentId?.let { agentMap[it] },
                    createdByAgentId = i.createdByAgentId?.let { agentMap[it] },
                    checkoutRunId = null,
                    executionRunId = null,
                    executionLockedAt = null,
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
        bundle.routines.forEach { r ->
            val mappedAgent = agentMap[r.agentId] ?: return@forEach
            dao.upsertRoutine(
                r.copy(
                    id = UUID.randomUUID().toString(),
                    companyId = newCompanyId,
                    agentId = mappedAgent,
                    projectId = r.projectId?.let { projectMap[it] },
                    goalId = r.goalId?.let { goalMap[it] },
                    createdAt = now,
                )
            )
        }
        bundle.budgetPolicies.forEach { bp ->
            val newScopeId = when (bp.scopeType) {
                BudgetScopeType.COMPANY.name -> newCompanyId
                BudgetScopeType.AGENT.name -> agentMap[bp.scopeId] ?: return@forEach
                BudgetScopeType.PROJECT.name -> projectMap[bp.scopeId] ?: return@forEach
                else -> return@forEach
            }
            dao.upsertBudgetPolicy(
                bp.copy(
                    id = UUID.randomUUID().toString(),
                    companyId = newCompanyId,
                    scopeId = newScopeId,
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
        engine.logActivity(newCompanyId, "user", "board", "You", "company.imported", "company", newCompanyId, "Imported company template (${bundle.agents.size} agents, ${bundle.issues.size} tasks)")
        importedCompany
    }
}
