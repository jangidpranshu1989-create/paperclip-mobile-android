package ing.paperclip.mobile.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class CompanyStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    ARCHIVED("Archived");
}

@Serializable
enum class AgentRole(val code: String, val label: String) {
    CEO("ceo", "CEO"),
    CTO("cto", "CTO"),
    CMO("cmo", "CMO"),
    CFO("cfo", "CFO"),
    SECURITY("security", "Security"),
    ENGINEER("engineer", "Engineer"),
    DESIGNER("designer", "Designer"),
    PM("pm", "PM"),
    QA("qa", "QA"),
    DEVOPS("devops", "DevOps"),
    RESEARCHER("researcher", "Researcher"),
    GENERAL("general", "General");

    companion object {
        fun fromCode(code: String): AgentRole =
            entries.firstOrNull { it.code.equals(code, true) || it.name.equals(code, true) } ?: GENERAL
    }
}

@Serializable
enum class AgentStatus(val label: String) {
    ACTIVE("Active"),
    IDLE("Idle"),
    RUNNING("Running"),
    PAUSED("Paused"),
    ERROR("Error"),
    PENDING_APPROVAL("Pending Approval"),
    TERMINATED("Terminated");
}

@Serializable
enum class AdapterType(val code: String, val label: String, val description: String) {
    LOCAL_SCRIPTED(
        "local_scripted",
        "Local Offline Runner",
        "Zero-key deterministic on-device agent for offline testing & task workflows"
    ),
    OPENAI_COMPATIBLE(
        "openai_compatible",
        "OpenAI / OpenRouter / Ollama",
        "Any OpenAI Chat Completions API (OpenAI, OpenRouter, Groq, DeepSeek, LAN Ollama)"
    ),
    ANTHROPIC(
        "anthropic",
        "Anthropic Claude",
        "Direct HTTPS calls to Anthropic Messages API"
    ),
    GEMINI(
        "gemini",
        "Google Gemini",
        "Direct HTTPS calls to Gemini generateContent API"
    ),
    HTTP_WEBHOOK(
        "http",
        "HTTP Agent Webhook",
        "Paperclip-compatible HTTP endpoint receiving heartbeat context JSON"
    );

    companion object {
        fun fromCode(code: String): AdapterType =
            entries.firstOrNull { it.code.equals(code, true) || it.name.equals(code, true) } ?: LOCAL_SCRIPTED
    }
}

@Serializable
enum class IssueStatus(val code: String, val label: String) {
    BACKLOG("backlog", "Backlog"),
    TODO("todo", "To do"),
    IN_PROGRESS("in_progress", "In progress"),
    IN_REVIEW("in_review", "In review"),
    DONE("done", "Done"),
    BLOCKED("blocked", "Blocked"),
    CANCELLED("cancelled", "Cancelled");

    val isTerminal: Boolean get() = this == DONE || this == CANCELLED
    val isActiveWork: Boolean get() = this == TODO || this == IN_PROGRESS || this == IN_REVIEW || this == BLOCKED

    companion object {
        fun fromCode(code: String): IssueStatus =
            entries.firstOrNull { it.code.equals(code, true) || it.name.equals(code, true) } ?: BACKLOG
    }
}

@Serializable
enum class IssuePriority(val code: String, val label: String, val rank: Int) {
    CRITICAL("critical", "Critical", 4),
    HIGH("high", "High", 3),
    MEDIUM("medium", "Medium", 2),
    LOW("low", "Low", 1);

    companion object {
        fun fromCode(code: String): IssuePriority =
            entries.firstOrNull { it.code.equals(code, true) || it.name.equals(code, true) } ?: MEDIUM
    }
}

@Serializable
enum class IssueWorkMode(val code: String, val label: String) {
    STANDARD("standard", "Standard"),
    ASK("ask", "Ask"),
    PLANNING("planning", "Planning");
}

@Serializable
enum class GoalLevel(val code: String, val label: String) {
    COMPANY("company", "Company"),
    TEAM("team", "Team"),
    AGENT("agent", "Agent"),
    TASK("task", "Task");
}

@Serializable
enum class GoalStatus(val code: String, val label: String) {
    PLANNED("planned", "Planned"),
    ACTIVE("active", "Active"),
    ACHIEVED("achieved", "Achieved"),
    CANCELLED("cancelled", "Cancelled");
}

@Serializable
enum class ProjectStatus(val code: String, val label: String) {
    BACKLOG("backlog", "Backlog"),
    PLANNED("planned", "Planned"),
    IN_PROGRESS("in_progress", "In progress"),
    COMPLETED("completed", "Completed"),
    CANCELLED("cancelled", "Cancelled");
}

@Serializable
enum class ApprovalType(val code: String, val label: String) {
    HIRE_AGENT("hire_agent", "Hire Agent"),
    BUDGET_OVERRIDE("budget_override", "Budget Override"),
    APPROVE_ACTION("approve_action", "Action Approval"),
    CEO_STRATEGY("approve_ceo_strategy", "Strategy Review");
}

@Serializable
enum class ApprovalStatus(val code: String, val label: String) {
    PENDING("pending", "Pending"),
    APPROVED("approved", "Approved"),
    REJECTED("rejected", "Rejected");
}

@Serializable
enum class HeartbeatRunStatus(val code: String, val label: String) {
    QUEUED("queued", "Queued"),
    RUNNING("running", "Running"),
    SUCCEEDED("succeeded", "Succeeded"),
    FAILED("failed", "Failed"),
    CANCELLED("cancelled", "Cancelled");

    val isTerminal: Boolean get() = this == SUCCEEDED || this == FAILED || this == CANCELLED
}

@Serializable
enum class InvocationSource(val code: String, val label: String) {
    ON_DEMAND("on_demand", "Manual"),
    ASSIGNMENT("assignment", "Assignment"),
    TIMER("timer", "Scheduled"),
    ROUTINE("routine", "Routine"),
    DELEGATION("delegation", "Delegation"),
    APPROVAL("approval", "Approval");
}

@Serializable
enum class BudgetScopeType(val code: String, val label: String) {
    COMPANY("company", "Company"),
    AGENT("agent", "Agent"),
    PROJECT("project", "Project");
}

@Serializable
enum class BudgetWindowKind(val code: String, val label: String) {
    MONTHLY("monthly", "Monthly"),
    LIFETIME("lifetime", "Lifetime");
}

@Serializable
enum class CostStatus(val code: String, val label: String) {
    REPORTED("reported", "Reported"),
    ESTIMATED("estimated", "Estimated"),
    UNPRICED("unpriced", "Unpriced");
}

@Serializable
enum class RoutineStatus(val code: String, val label: String) {
    ACTIVE("active", "Active"),
    PAUSED("paused", "Paused");
}

@Serializable
enum class CommentAuthorType(val code: String) {
    USER("user"),
    AGENT("agent"),
    SYSTEM("system");
}

@Serializable
enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System");
}
