package ing.paperclip.mobile.core.engine

import ing.paperclip.mobile.core.model.AgentRole
import ing.paperclip.mobile.core.model.IssuePriority
import ing.paperclip.mobile.core.model.IssueStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AgentStructuredResponse(
    val summary: String,
    val sessionSummary: String? = null,
    val actions: List<AgentActionPayload> = emptyList(),
)

@Serializable
data class AgentActionPayload(
    val type: String,
    val body: String? = null,
    val status: String? = null,
    val title: String? = null,
    val description: String? = null,
    val priority: String? = null,
    val assigneeAgentName: String? = null,
    val role: String? = null,
    val reason: String? = null,
    val documentTitle: String? = null,
    val documentKind: String? = null,
)

@Serializable
data class HireAgentApprovalPayload(
    val name: String,
    val role: String = AgentRole.ENGINEER.name,
    val title: String = "",
    val capabilities: String = "",
    val systemPrompt: String = "",
    val reportsTo: String? = null,
    val adapterType: String = "local_scripted",
    val model: String = "offline-deterministic",
    val budgetMonthlyCents: Long = 500L,
)

@Serializable
data class BudgetOverrideApprovalPayload(
    val scopeType: String,
    val scopeId: String,
    val newLimitCents: Long,
)

object AgentActionProtocol {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    const val PROTOCOL_INSTRUCTIONS = """
You are an AI employee operating inside Paperclip Mobile Control Plane.
Respond ONLY with a valid JSON object matching this schema (no markdown fences required, though handled):
{
  "summary": "Brief 1-2 sentence summary of what you accomplished this heartbeat.",
  "sessionSummary": "Compact memory note to carry into the next run on this task.",
  "actions": [
    { "type": "comment", "body": "Update posted to the task thread." },
    { "type": "save_document", "documentTitle": "Plan", "documentKind": "plan", "body": "# Markdown..." },
    { "type": "create_subtask", "title": "...", "description": "...", "priority": "high", "assigneeAgentName": "Nova" },
    { "type": "delegate", "assigneeAgentName": "Sentinel", "body": "Why delegating" },
    { "type": "request_hire_approval", "title": "Growth Marketer", "role": "cmo", "reason": "Need launch marketing" },
    { "type": "request_action_approval", "title": "Publish release notes", "description": "Needs board sign-off" },
    { "type": "update_status", "status": "in_review" },
    { "type": "mark_blocked", "reason": "Missing API key or dependency" },
    { "type": "complete_task", "body": "Final deliverable summary" }
  ]
}
Keep actions focused and honest. Only use statuses: backlog, todo, in_progress, in_review, blocked, done.
"""

    fun parse(rawOutput: String): AgentStructuredResponse {
        val cleaned = extractJsonObject(rawOutput.trim())
        if (cleaned != null) {
            runCatching {
                return json.decodeFromString<AgentStructuredResponse>(cleaned)
            }
        }
        // Graceful fallback: plain-text response becomes a summary + task comment.
        val trimmed = rawOutput.trim().ifEmpty { "Heartbeat completed with no text output." }
        return AgentStructuredResponse(
            summary = trimmed.take(180),
            sessionSummary = trimmed.take(300),
            actions = listOf(AgentActionPayload(type = "comment", body = trimmed))
        )
    }

    private fun extractJsonObject(text: String): String? {
        val fencedRegex = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?})\\s*```", RegexOption.IGNORE_CASE)
        val fencedMatch = fencedRegex.find(text)
        if (fencedMatch != null) return fencedMatch.groupValues[1]
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start in 0 until end) return text.substring(start, end + 1)
        return null
    }

    fun normalizeStatus(raw: String?): IssueStatus? = raw?.let { IssueStatus.fromCode(it) }
    fun normalizePriority(raw: String?): IssuePriority = raw?.let { IssuePriority.fromCode(it) } ?: IssuePriority.MEDIUM
}
