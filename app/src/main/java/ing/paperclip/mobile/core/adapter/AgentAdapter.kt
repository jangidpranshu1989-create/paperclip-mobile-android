package ing.paperclip.mobile.core.adapter

import ing.paperclip.mobile.core.model.*

data class AdapterExecutionRequest(
    val runId: String,
    val company: CompanyEntity,
    val agent: AgentEntity,
    val issue: IssueEntity,
    val goalAncestry: List<GoalEntity>,
    val orgPeers: List<AgentEntity>,
    val comments: List<IssueCommentEntity>,
    val documents: List<IssueDocumentEntity>,
    val priorSessionSummary: String?,
    val systemPrompt: String,
    val userPrompt: String,
    val apiKey: String?,
    val onEvent: suspend (level: String, eventType: String, message: String) -> Unit = { _, _, _ -> },
)

data class AdapterExecutionResult(
    val rawOutput: String,
    val provider: String,
    val model: String,
    val inputTokens: Int = 0,
    val cachedInputTokens: Int = 0,
    val outputTokens: Int = 0,
    val reportedCostCents: Double? = null,
    val costStatus: CostStatus = CostStatus.ESTIMATED,
    val errorMessage: String? = null,
)

interface AgentAdapter {
    val adapterType: AdapterType
    suspend fun execute(request: AdapterExecutionRequest): AdapterExecutionResult
}
