package ing.paperclip.mobile.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ing.paperclip.mobile.core.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PaperclipDao {
    // --- Companies ---
    @Query("SELECT * FROM companies ORDER BY createdAt ASC")
    fun observeCompanies(): Flow<List<CompanyEntity>>

    @Query("SELECT * FROM companies ORDER BY createdAt ASC")
    suspend fun listCompanies(): List<CompanyEntity>

    @Query("SELECT * FROM companies WHERE id = :id LIMIT 1")
    suspend fun getCompany(id: String): CompanyEntity?

    @Query("SELECT * FROM companies WHERE id = :id LIMIT 1")
    fun observeCompany(id: String): Flow<CompanyEntity?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCompany(company: CompanyEntity)

    @Update
    suspend fun updateCompany(company: CompanyEntity)

    @Query("DELETE FROM companies WHERE id = :companyId")
    suspend fun deleteCompanyRow(companyId: String)

    // --- Goals ---
    @Query("SELECT * FROM goals WHERE companyId = :companyId ORDER BY createdAt ASC")
    fun observeGoals(companyId: String): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE companyId = :companyId ORDER BY createdAt ASC")
    suspend fun listGoals(companyId: String): List<GoalEntity>

    @Query("SELECT * FROM goals WHERE id = :id AND companyId = :companyId LIMIT 1")
    suspend fun getGoal(companyId: String, id: String): GoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(goal: GoalEntity)

    @Query("DELETE FROM goals WHERE companyId = :companyId AND id = :id")
    suspend fun deleteGoal(companyId: String, id: String)

    // --- Projects ---
    @Query("SELECT * FROM projects WHERE companyId = :companyId ORDER BY createdAt ASC")
    fun observeProjects(companyId: String): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE companyId = :companyId ORDER BY createdAt ASC")
    suspend fun listProjects(companyId: String): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :id AND companyId = :companyId LIMIT 1")
    suspend fun getProject(companyId: String, id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE companyId = :companyId AND id = :id")
    suspend fun deleteProject(companyId: String, id: String)

    // --- Agents ---
    @Query("SELECT * FROM agents WHERE companyId = :companyId ORDER BY createdAt ASC")
    fun observeAgents(companyId: String): Flow<List<AgentEntity>>

    @Query("SELECT * FROM agents WHERE companyId = :companyId ORDER BY createdAt ASC")
    suspend fun listAgents(companyId: String): List<AgentEntity>

    @Query("SELECT * FROM agents WHERE id = :id AND companyId = :companyId LIMIT 1")
    suspend fun getAgent(companyId: String, id: String): AgentEntity?

    @Query("SELECT * FROM agents WHERE id = :id LIMIT 1")
    suspend fun getAgentById(id: String): AgentEntity?

    @Query("SELECT * FROM agents WHERE id = :id AND companyId = :companyId LIMIT 1")
    fun observeAgent(companyId: String, id: String): Flow<AgentEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgent(agent: AgentEntity)

    @Query("DELETE FROM agents WHERE companyId = :companyId AND id = :id")
    suspend fun deleteAgent(companyId: String, id: String)

    @Query("SELECT * FROM agents WHERE status IN ('IDLE', 'ACTIVE') AND heartbeatIntervalMinutes > 0")
    suspend fun listScheduledAgents(): List<AgentEntity>

    // --- Issues ---
    @Query("SELECT * FROM issues WHERE companyId = :companyId ORDER BY updatedAt DESC")
    fun observeIssues(companyId: String): Flow<List<IssueEntity>>

    @Query("SELECT * FROM issues WHERE companyId = :companyId ORDER BY updatedAt DESC")
    suspend fun listIssues(companyId: String): List<IssueEntity>

    @Query("SELECT * FROM issues WHERE id = :id AND companyId = :companyId LIMIT 1")
    suspend fun getIssue(companyId: String, id: String): IssueEntity?

    @Query("SELECT * FROM issues WHERE id = :id LIMIT 1")
    suspend fun getIssueById(id: String): IssueEntity?

    @Query("SELECT * FROM issues WHERE id = :id AND companyId = :companyId LIMIT 1")
    fun observeIssue(companyId: String, id: String): Flow<IssueEntity?>

    @Query("SELECT * FROM issues WHERE companyId = :companyId AND parentId = :parentId ORDER BY createdAt ASC")
    fun observeSubtasks(companyId: String, parentId: String): Flow<List<IssueEntity>>

    @Query("SELECT * FROM issues WHERE companyId = :companyId AND assigneeAgentId = :agentId AND status IN ('TODO', 'IN_PROGRESS', 'BLOCKED') ORDER BY updatedAt ASC")
    suspend fun listOpenIssuesForAgent(companyId: String, agentId: String): List<IssueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIssue(issue: IssueEntity)

    @Query("DELETE FROM issues WHERE companyId = :companyId AND id = :id")
    suspend fun deleteIssue(companyId: String, id: String)

    // --- Comments & Documents ---
    @Query("SELECT * FROM issue_comments WHERE companyId = :companyId AND issueId = :issueId ORDER BY createdAt ASC")
    fun observeComments(companyId: String, issueId: String): Flow<List<IssueCommentEntity>>

    @Query("SELECT * FROM issue_comments WHERE companyId = :companyId AND issueId = :issueId ORDER BY createdAt ASC")
    suspend fun listComments(companyId: String, issueId: String): List<IssueCommentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComment(comment: IssueCommentEntity)

    @Query("SELECT * FROM issue_documents WHERE companyId = :companyId AND issueId = :issueId ORDER BY updatedAt DESC")
    fun observeDocuments(companyId: String, issueId: String): Flow<List<IssueDocumentEntity>>

    @Query("SELECT * FROM issue_documents WHERE companyId = :companyId AND issueId = :issueId ORDER BY updatedAt DESC")
    suspend fun listDocuments(companyId: String, issueId: String): List<IssueDocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: IssueDocumentEntity)

    // --- Heartbeat Runs & Events ---
    @Query("SELECT * FROM heartbeat_runs WHERE companyId = :companyId ORDER BY createdAt DESC LIMIT 100")
    fun observeRuns(companyId: String): Flow<List<HeartbeatRunEntity>>

    @Query("SELECT * FROM heartbeat_runs WHERE companyId = :companyId AND issueId = :issueId ORDER BY createdAt DESC")
    fun observeRunsForIssue(companyId: String, issueId: String): Flow<List<HeartbeatRunEntity>>

    @Query("SELECT * FROM heartbeat_runs WHERE companyId = :companyId AND agentId = :agentId ORDER BY createdAt DESC LIMIT 50")
    fun observeRunsForAgent(companyId: String, agentId: String): Flow<List<HeartbeatRunEntity>>

    @Query("SELECT * FROM heartbeat_runs WHERE id = :id AND companyId = :companyId LIMIT 1")
    suspend fun getRun(companyId: String, id: String): HeartbeatRunEntity?

    @Query("SELECT * FROM heartbeat_runs WHERE id = :id LIMIT 1")
    suspend fun getRunById(id: String): HeartbeatRunEntity?

    @Query("SELECT * FROM heartbeat_runs WHERE companyId = :companyId AND status = 'QUEUED'")
    suspend fun listQueuedRuns(companyId: String): List<HeartbeatRunEntity>

    @Query("SELECT * FROM heartbeat_runs WHERE companyId = :companyId AND agentId = :agentId AND status = 'QUEUED'")
    suspend fun listQueuedRunsForAgent(companyId: String, agentId: String): List<HeartbeatRunEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRun(run: HeartbeatRunEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRunEvent(event: HeartbeatRunEventEntity)

    @Query("SELECT * FROM heartbeat_run_events WHERE companyId = :companyId AND runId = :runId ORDER BY seq ASC")
    fun observeRunEvents(companyId: String, runId: String): Flow<List<HeartbeatRunEventEntity>>

    // --- Sessions ---
    @Query("SELECT * FROM agent_task_sessions WHERE companyId = :companyId AND agentId = :agentId AND issueId = :issueId LIMIT 1")
    suspend fun getTaskSession(companyId: String, agentId: String, issueId: String): AgentTaskSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTaskSession(session: AgentTaskSessionEntity)

    // --- Approvals ---
    @Query("SELECT * FROM approvals WHERE companyId = :companyId ORDER BY CASE WHEN status = 'PENDING' THEN 0 ELSE 1 END, createdAt DESC")
    fun observeApprovals(companyId: String): Flow<List<ApprovalEntity>>

    @Query("SELECT * FROM approvals WHERE companyId = :companyId AND status = 'PENDING' ORDER BY createdAt DESC")
    suspend fun listPendingApprovals(companyId: String): List<ApprovalEntity>

    @Query("SELECT * FROM approvals WHERE id = :id AND companyId = :companyId LIMIT 1")
    suspend fun getApproval(companyId: String, id: String): ApprovalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApproval(approval: ApprovalEntity)

    // --- Budgets & Costs ---
    @Query("SELECT * FROM budget_policies WHERE companyId = :companyId ORDER BY createdAt ASC")
    fun observeBudgetPolicies(companyId: String): Flow<List<BudgetPolicyEntity>>

    @Query("SELECT * FROM budget_policies WHERE companyId = :companyId AND isActive = 1")
    suspend fun listActiveBudgetPolicies(companyId: String): List<BudgetPolicyEntity>

    @Query("SELECT * FROM budget_policies WHERE companyId = :companyId AND scopeType = :scopeType AND scopeId = :scopeId AND windowKind = :windowKind LIMIT 1")
    suspend fun getBudgetPolicy(companyId: String, scopeType: String, scopeId: String, windowKind: String): BudgetPolicyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgetPolicy(policy: BudgetPolicyEntity)

    @Query("DELETE FROM budget_policies WHERE companyId = :companyId AND id = :id")
    suspend fun deleteBudgetPolicy(companyId: String, id: String)

    @Query("SELECT * FROM budget_incidents WHERE companyId = :companyId ORDER BY resolved ASC, createdAt DESC")
    fun observeBudgetIncidents(companyId: String): Flow<List<BudgetIncidentEntity>>

    @Query("SELECT * FROM budget_incidents WHERE companyId = :companyId AND policyId = :policyId AND severity = :severity AND resolved = 0 LIMIT 1")
    suspend fun findOpenBudgetIncident(companyId: String, policyId: String, severity: String): BudgetIncidentEntity?

    @Query("SELECT * FROM budget_incidents WHERE companyId = :companyId AND scopeType = :scopeType AND scopeId = :scopeId AND resolved = 0")
    suspend fun listOpenIncidentsForScope(companyId: String, scopeType: String, scopeId: String): List<BudgetIncidentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgetIncident(incident: BudgetIncidentEntity)

    @Query("SELECT * FROM cost_events WHERE companyId = :companyId ORDER BY occurredAt DESC LIMIT 200")
    fun observeCostEvents(companyId: String): Flow<List<CostEventEntity>>

    @Query("SELECT COALESCE(SUM(costCents), 0.0) FROM cost_events WHERE companyId = :companyId")
    suspend fun sumCompanyLifetimeCost(companyId: String): Double

    @Query("SELECT COALESCE(SUM(costCents), 0.0) FROM cost_events WHERE companyId = :companyId AND agentId = :agentId")
    suspend fun sumAgentLifetimeCost(companyId: String, agentId: String): Double

    @Query("SELECT COALESCE(SUM(costCents), 0.0) FROM cost_events WHERE companyId = :companyId AND projectId = :projectId")
    suspend fun sumProjectLifetimeCost(companyId: String, projectId: String): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCostEvent(event: CostEventEntity)

    // --- Activity Log ---
    @Query("SELECT * FROM activity_log WHERE companyId = :companyId ORDER BY createdAt DESC LIMIT 200")
    fun observeActivityLog(companyId: String): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivity(entry: ActivityLogEntity)

    // --- Secrets Metadata ---
    @Query("SELECT * FROM company_secrets WHERE companyId = :companyId ORDER BY name ASC")
    fun observeSecrets(companyId: String): Flow<List<SecretMetadataEntity>>

    @Query("SELECT * FROM company_secrets WHERE companyId = :companyId AND name = :name LIMIT 1")
    suspend fun getSecretByName(companyId: String, name: String): SecretMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSecret(secret: SecretMetadataEntity)

    @Query("DELETE FROM company_secrets WHERE companyId = :companyId AND id = :id")
    suspend fun deleteSecret(companyId: String, id: String)

    // --- Routines ---
    @Query("SELECT * FROM routines WHERE companyId = :companyId ORDER BY createdAt ASC")
    fun observeRoutines(companyId: String): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routines WHERE companyId = :companyId ORDER BY createdAt ASC")
    suspend fun listRoutines(companyId: String): List<RoutineEntity>

    @Query("SELECT * FROM routines WHERE status = 'ACTIVE'")
    suspend fun listActiveRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM routines WHERE id = :id AND companyId = :companyId LIMIT 1")
    suspend fun getRoutine(companyId: String, id: String): RoutineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutine(routine: RoutineEntity)

    @Query("DELETE FROM routines WHERE companyId = :companyId AND id = :id")
    suspend fun deleteRoutine(companyId: String, id: String)

    // --- Remote Servers ---
    @Query("SELECT * FROM remote_servers ORDER BY createdAt DESC")
    fun observeRemoteServers(): Flow<List<RemoteServerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRemoteServer(server: RemoteServerEntity)

    @Query("DELETE FROM remote_servers WHERE id = :id")
    suspend fun deleteRemoteServer(id: String)

    // --- Company Cascade Cleanup ---
    @Query("DELETE FROM heartbeat_run_events WHERE companyId = :companyId")
    suspend fun deleteEventsForCompany(companyId: String)
    @Query("DELETE FROM heartbeat_runs WHERE companyId = :companyId")
    suspend fun deleteRunsForCompany(companyId: String)
    @Query("DELETE FROM agent_task_sessions WHERE companyId = :companyId")
    suspend fun deleteSessionsForCompany(companyId: String)
    @Query("DELETE FROM issue_comments WHERE companyId = :companyId")
    suspend fun deleteCommentsForCompany(companyId: String)
    @Query("DELETE FROM issue_documents WHERE companyId = :companyId")
    suspend fun deleteDocumentsForCompany(companyId: String)
    @Query("DELETE FROM issues WHERE companyId = :companyId")
    suspend fun deleteIssuesForCompany(companyId: String)
    @Query("DELETE FROM approvals WHERE companyId = :companyId")
    suspend fun deleteApprovalsForCompany(companyId: String)
    @Query("DELETE FROM budget_incidents WHERE companyId = :companyId")
    suspend fun deleteIncidentsForCompany(companyId: String)
    @Query("DELETE FROM budget_policies WHERE companyId = :companyId")
    suspend fun deletePoliciesForCompany(companyId: String)
    @Query("DELETE FROM cost_events WHERE companyId = :companyId")
    suspend fun deleteCostsForCompany(companyId: String)
    @Query("DELETE FROM activity_log WHERE companyId = :companyId")
    suspend fun deleteActivityForCompany(companyId: String)
    @Query("DELETE FROM company_secrets WHERE companyId = :companyId")
    suspend fun deleteSecretsForCompany(companyId: String)
    @Query("DELETE FROM routines WHERE companyId = :companyId")
    suspend fun deleteRoutinesForCompany(companyId: String)
    @Query("DELETE FROM agents WHERE companyId = :companyId")
    suspend fun deleteAgentsForCompany(companyId: String)
    @Query("DELETE FROM projects WHERE companyId = :companyId")
    suspend fun deleteProjectsForCompany(companyId: String)
    @Query("DELETE FROM goals WHERE companyId = :companyId")
    suspend fun deleteGoalsForCompany(companyId: String)
}
