package ing.paperclip.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ing.paperclip.mobile.core.engine.formatCentsExact
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.ui.AppUiState
import ing.paperclip.mobile.ui.components.*
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors

@Composable
fun HomeScreen(
    state: AppUiState,
    onSwitchCompany: (String) -> Unit,
    onCreateCompany: (String, String, String, Double) -> Unit,
    onToggleCompanyPause: (Boolean) -> Unit,
    onOpenTasks: () -> Unit,
    onOpenTask: (String) -> Unit,
    onOpenTeam: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenCosts: () -> Unit,
    onWakeTeam: () -> Unit,
    onQuickNewTask: () -> Unit,
    onDecideApproval: (String, Boolean) -> Unit,
) {
    val extra = LocalPaperclipColors.current
    val company = state.activeCompany ?: return
    var showNewCompany by remember { mutableStateOf(false) }

    val openTasks = state.issues.count { !IssueStatus.fromCode(it.status).isTerminal }
    val liveTasks = state.issues.count { it.status == IssueStatus.IN_PROGRESS.name }
    val pendingApprovals = state.approvals.filter { it.status == ApprovalStatus.PENDING.name }
    val activeAgents = state.agents.count { it.status != AgentStatus.PAUSED.name && it.status != AgentStatus.TERMINATED.name }
    val paused = company.status == CompanyStatus.PAUSED.name
    val isTeamBusy = state.runningAgentIds.isNotEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(company.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        SemanticChip(company.issuePrefix, extra.muted)
                    }
                    if (company.description.isNotBlank()) {
                        Text(company.description, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = { onToggleCompanyPause(!paused) }) {
                    Icon(
                        if (paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                        contentDescription = if (paused) "Resume company" else "Pause company",
                        tint = if (paused) PaperclipColors.Warning else MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.companies, key = { it.id }) { c ->
                    FilterChip(
                        selected = c.id == company.id,
                        onClick = { onSwitchCompany(c.id) },
                        label = { Text(c.name, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Outlined.Business, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
                item {
                    AssistChip(
                        onClick = { showNewCompany = true },
                        label = { Text("New") },
                        leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
            }
        }

        if (paused) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (company.pauseReason == "budget") PaperclipColors.Destructive else PaperclipColors.Warning).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, (if (company.pauseReason == "budget") PaperclipColors.Destructive else PaperclipColors.Warning).copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (company.pauseReason == "budget") "Budget hard-stop active" else "Company paused",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (company.pauseReason == "budget") PaperclipColors.Destructive else PaperclipColors.Warning,
                            )
                            Text(
                                if (company.pauseReason == "budget") "Raise monthly limit to resume agent heartbeats." else "Heartbeats are halted until resumed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        TextButton(onClick = { if (company.pauseReason == "budget") onOpenCosts() else onToggleCompanyPause(false) }) {
                            Text(if (company.pauseReason == "budget") "Budgets" else "Resume", color = PaperclipColors.LivenessBlue)
                        }
                    }
                }
            }
        }

        // 2x2 KPI grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("Open Tasks", "$openTasks", PaperclipColors.LivenessBlue, Icons.Outlined.TaskAlt, Modifier.weight(1f), onOpenTasks)
                    MetricTile("Active Agents", "$activeAgents / ${state.agents.size}", PaperclipColors.Success, Icons.Outlined.Groups, Modifier.weight(1f), onOpenTeam)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile(
                        "Approvals",
                        "${pendingApprovals.size}",
                        if (pendingApprovals.isNotEmpty()) PaperclipColors.Warning else extra.muted,
                        Icons.Outlined.VerifiedUser,
                        Modifier.weight(1f),
                        onOpenInbox,
                    )
                    MetricTile("Live Runs", "$liveTasks", PaperclipColors.ReviewViolet, Icons.Outlined.Bolt, Modifier.weight(1f), onOpenTasks)
                }
            }
        }

        // Budget burn card
        item {
            PaperclipCard(onClick = onOpenCosts) {
                BudgetBar(
                    label = "Monthly Budget (${company.spendMonthUtc.ifEmpty { "UTC" }})",
                    spentCents = company.spentMonthlyCents,
                    limitCents = company.budgetMonthlyCents,
                    pauseReason = company.pauseReason,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Hard-stop auto-pause enabled via Budget Guard • Tap to edit policies",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                )
            }
        }

        // Quick actions
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onQuickNewTask,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Task")
                }
                OutlinedButton(
                    onClick = onWakeTeam,
                    enabled = !isTeamBusy && !paused,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, extra.border),
                ) {
                    if (isTeamBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isTeamBusy) "Running..." else "Wake Team")
                }
            }
        }

        // Pending approvals preview
        if (pendingApprovals.isNotEmpty()) {
            item { SectionHeader("Needs Your Decision", "Inbox", onOpenInbox) }
            items(pendingApprovals.take(2), key = { it.id }) { approval ->
                PaperclipCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SemanticChip("Pending", PaperclipColors.Warning, Icons.Outlined.Gavel)
                        Text(approval.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (approval.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(approval.description, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onDecideApproval(approval.id, true) },
                            modifier = Modifier.weight(1f).height(40.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PaperclipColors.Success, contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                        ) { Text("Approve") }
                        OutlinedButton(
                            onClick = { onDecideApproval(approval.id, false) },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(8.dp),
                        ) { Text("Reject", color = PaperclipColors.Destructive) }
                    }
                }
            }
        }

        // Active tasks preview
        val focusTasks = state.issues.filter { !IssueStatus.fromCode(it.status).isTerminal }.take(4)
        if (focusTasks.isNotEmpty()) {
            item { SectionHeader("Active Tasks", "See all", onOpenTasks) }
            items(focusTasks, key = { it.id }) { issue ->
                val status = IssueStatus.fromCode(issue.status)
                val assignee = state.agents.firstOrNull { it.id == issue.assigneeAgentId }
                PaperclipCard(onClick = { onOpenTask(issue.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IssueIdentifierBadge(issue.identifier)
                        SemanticChip(status.label, statusColor(status))
                        Spacer(Modifier.weight(1f))
                        if (issue.checkoutRunId != null) {
                            Icon(Icons.Outlined.Lock, contentDescription = "Locked", tint = PaperclipColors.LivenessBlue, modifier = Modifier.size(14.dp))
                        }
                        if (assignee != null) {
                            Text(assignee.name, style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(issue.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Recent activity
        item { SectionHeader("Recent Activity", "Audit Log", onOpenInbox) }
        if (state.activityLog.isEmpty()) {
            item {
                PaperclipCard { Text("No activity yet. Wake an agent or create a task.", style = MaterialTheme.typography.bodySmall, color = extra.muted) }
            }
        } else {
            items(state.activityLog.take(6), key = { it.id }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenInbox() }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (entry.action.contains("hard_stop") || entry.action.contains("fail")) PaperclipColors.Destructive else PaperclipColors.LivenessBlue)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${entry.actorName} • ${entry.action}", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                    }
                    Text(relativeTime(entry.createdAt), style = MaterialTheme.typography.labelSmall, color = extra.muted)
                }
            }
        }

        // Spend footer summary
        item {
            val totalTokens = state.costEvents.sumOf { it.inputTokens + it.outputTokens }
            Text(
                "Total logged: ${formatCentsExact(state.costEvents.sumOf { it.costCents })} • $totalTokens tokens • 100% on-device SQLite",
                style = MaterialTheme.typography.labelSmall,
                color = extra.muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }

    if (showNewCompany) {
        CreateCompanyDialog(
            onDismiss = { showNewCompany = false },
            onConfirm = { n, d, p, b ->
                showNewCompany = false
                onCreateCompany(n, d, p, b)
            },
        )
    }
}
