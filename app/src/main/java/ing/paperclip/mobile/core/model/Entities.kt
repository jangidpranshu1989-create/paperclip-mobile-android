package ing.paperclip.mobile.core.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "companies")
data class CompanyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val issuePrefix: String,
    val issueCounter: Int = 0,
    val status: String = CompanyStatus.ACTIVE.name,
    val budgetMonthlyCents: Long = 0L,
    val spentMonthlyCents: Double = 0.0,
    val spendMonthUtc: String = "",
    val pauseReason: String? = null,
    val pausedAt: Long? = null,
    val requireHireApproval: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "goals",
    indices = [Index("companyId"), Index("parentId")]
)
data class GoalEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val title: String,
    val description: String = "",
    val level: String = GoalLevel.COMPANY.name,
    val status: String = GoalStatus.ACTIVE.name,
    val parentId: String? = null,
    val ownerAgentId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "projects",
    indices = [Index("companyId"), Index("goalId")]
)
data class ProjectEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val goalId: String? = null,
    val name: String,
    val description: String = "",
    val status: String = ProjectStatus.IN_PROGRESS.name,
    val leadAgentId: String? = null,
    val budgetMonthlyCents: Long = 0L,
    val spentMonthlyCents: Double = 0.0,
    val spendMonthUtc: String = "",
    val pauseReason: String? = null,
    val pausedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "agents",
    indices = [Index("companyId"), Index("reportsTo")]
)
data class AgentEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val name: String,
    val role: String = AgentRole.ENGINEER.name,
    val title: String = "",
    val capabilities: String = "",
    val systemPrompt: String = "",
    val status: String = AgentStatus.IDLE.name,
    val reportsTo: String? = null,
    val adapterType: String = AdapterType.LOCAL_SCRIPTED.name,
    val model: String = "offline-deterministic",
    val endpointUrl: String = "",
    val apiKeySecretName: String? = null,
    val temperature: Double = 0.3,
    val maxOutputTokens: Int = 1200,
    val heartbeatIntervalMinutes: Int = 0, // 0 = manual/event-only
    val budgetMonthlyCents: Long = 0L,
    val spentMonthlyCents: Double = 0.0,
    val spendMonthUtc: String = "",
    val pauseReason: String? = null,
    val pausedAt: Long? = null,
    val errorReason: String? = null,
    val lastHeartbeatAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "issues",
    indices = [
        Index("companyId"),
        Index(value = ["companyId", "identifier"], unique = true),
        Index(value = ["companyId", "status"]),
        Index(value = ["companyId", "assigneeAgentId"]),
        Index("parentId"),
        Index("projectId"),
        Index("goalId"),
    ]
)
data class IssueEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val issueNumber: Int,
    val identifier: String,
    val title: String,
    val description: String = "",
    val status: String = IssueStatus.TODO.name,
    val priority: String = IssuePriority.MEDIUM.name,
    val workMode: String = IssueWorkMode.STANDARD.name,
    val projectId: String? = null,
    val goalId: String? = null,
    val parentId: String? = null,
    val assigneeAgentId: String? = null,
    // Atomic checkout lock columns mirroring Paperclip server schema
    val checkoutRunId: String? = null,
    val executionRunId: String? = null,
    val executionLockedAt: Long? = null,
    val claimEpoch: Long = 0L,
    val statusVersion: Long = 0L,
    val requestDepth: Int = 0,
    val createdByAgentId: String? = null,
    val originKind: String = "manual",
    val billingCode: String? = null,
    val startedAt: Long? = null,
    val completedAt: Long? = null,
    val cancelledAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "issue_comments",
    indices = [Index("companyId"), Index("issueId")]
)
data class IssueCommentEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val issueId: String,
    val authorType: String = CommentAuthorType.USER.name,
    val authorId: String = "board",
    val authorName: String = "You",
    val body: String,
    val runId: String? = null,
    val createdAt: Long,
)

@Serializable
@Entity(
    tableName = "issue_documents",
    indices = [Index("companyId"), Index("issueId")]
)
data class IssueDocumentEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val issueId: String,
    val title: String,
    val kind: String = "plan",
    val contentMarkdown: String,
    val updatedBy: String = "board",
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "heartbeat_runs",
    indices = [Index("companyId"), Index("agentId"), Index("issueId"), Index("status")]
)
data class HeartbeatRunEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val agentId: String,
    val issueId: String? = null,
    val invocationSource: String = InvocationSource.ON_DEMAND.name,
    val status: String = HeartbeatRunStatus.QUEUED.name,
    val adapterType: String = AdapterType.LOCAL_SCRIPTED.name,
    val model: String = "",
    val summary: String? = null,
    val error: String? = null,
    val inputTokens: Int = 0,
    val cachedInputTokens: Int = 0,
    val outputTokens: Int = 0,
    val costCents: Double = 0.0,
    val costStatus: String = CostStatus.ESTIMATED.name,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val createdAt: Long,
)

@Serializable
@Entity(
    tableName = "heartbeat_run_events",
    indices = [Index("runId"), Index("companyId")]
)
data class HeartbeatRunEventEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val runId: String,
    val seq: Int,
    val level: String = "info",
    val eventType: String,
    val message: String,
    val createdAt: Long,
)

@Serializable
@Entity(
    tableName = "agent_task_sessions",
    indices = [Index(value = ["companyId", "agentId", "issueId"], unique = true)]
)
data class AgentTaskSessionEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val agentId: String,
    val issueId: String,
    val sessionSummary: String,
    val turnCount: Int = 1,
    val lastRunId: String? = null,
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "approvals",
    indices = [Index("companyId"), Index(value = ["companyId", "status"])]
)
data class ApprovalEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val type: String,
    val title: String,
    val description: String = "",
    val requestedByAgentId: String? = null,
    val targetIssueId: String? = null,
    val status: String = ApprovalStatus.PENDING.name,
    val payloadJson: String = "{}",
    val decisionNote: String? = null,
    val decidedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "budget_policies",
    indices = [
        Index("companyId"),
        Index(value = ["companyId", "scopeType", "scopeId", "windowKind"], unique = true),
    ]
)
data class BudgetPolicyEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val scopeType: String = BudgetScopeType.COMPANY.name,
    val scopeId: String,
    val windowKind: String = BudgetWindowKind.MONTHLY.name,
    val amountCents: Long,
    val warnPercent: Int = 80,
    val hardStopEnabled: Boolean = true,
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "budget_incidents",
    indices = [Index("companyId"), Index("policyId")]
)
data class BudgetIncidentEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val policyId: String,
    val scopeType: String,
    val scopeId: String,
    val severity: String, // "warning" or "hard_stop"
    val observedCents: Double,
    val limitCents: Long,
    val message: String,
    val resolved: Boolean = false,
    val resolvedAt: Long? = null,
    val createdAt: Long,
)

@Serializable
@Entity(
    tableName = "cost_events",
    indices = [Index("companyId"), Index("agentId"), Index("issueId"), Index("projectId"), Index("occurredAt")]
)
data class CostEventEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val agentId: String,
    val issueId: String? = null,
    val projectId: String? = null,
    val goalId: String? = null,
    val heartbeatRunId: String? = null,
    val provider: String,
    val model: String,
    val inputTokens: Int = 0,
    val cachedInputTokens: Int = 0,
    val outputTokens: Int = 0,
    val costCents: Double = 0.0,
    val costStatus: String = CostStatus.ESTIMATED.name,
    val occurredAt: Long,
)

@Serializable
@Entity(
    tableName = "activity_log",
    indices = [Index("companyId"), Index("createdAt"), Index("entityType")]
)
data class ActivityLogEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val actorType: String, // "user", "agent", "system"
    val actorId: String,
    val actorName: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val summary: String,
    val runId: String? = null,
    val createdAt: Long,
)

@Serializable
@Entity(
    tableName = "company_secrets",
    indices = [Index(value = ["companyId", "name"], unique = true)]
)
data class SecretMetadataEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val name: String,
    val description: String = "",
    val vaultKey: String,
    val maskedPreview: String,
    val updatedAt: Long,
)

@Serializable
@Entity(
    tableName = "routines",
    indices = [Index("companyId"), Index("agentId")]
)
data class RoutineEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val name: String,
    val promptTemplate: String,
    val agentId: String,
    val projectId: String? = null,
    val goalId: String? = null,
    val priority: String = IssuePriority.MEDIUM.name,
    val intervalMinutes: Int = 60,
    val status: String = RoutineStatus.ACTIVE.name,
    val lastRunAt: Long? = null,
    val nextRunAt: Long? = null,
    val runCount: Int = 0,
    val createdAt: Long,
)

@Serializable
@Entity(tableName = "remote_servers")
data class RemoteServerEntity(
    @PrimaryKey val id: String,
    val label: String,
    val baseUrl: String,
    val tokenVaultKey: String? = null,
    val lastHealthStatus: String = "unknown",
    val lastCheckedAt: Long? = null,
    val createdAt: Long,
)
