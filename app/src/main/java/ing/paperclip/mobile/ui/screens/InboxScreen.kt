package ing.paperclip.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ing.paperclip.mobile.core.engine.formatCents
import ing.paperclip.mobile.core.engine.formatCentsExact
import ing.paperclip.mobile.core.model.ApprovalStatus
import ing.paperclip.mobile.ui.AppUiState
import ing.paperclip.mobile.ui.components.*
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors

@Composable
fun InboxScreen(
    state: AppUiState,
    onDecideApproval: (String, Boolean, String) -> Unit,
    onOpenCosts: () -> Unit,
) {
    val extra = LocalPaperclipColors.current
    var tab by remember { mutableIntStateOf(0) }
    val pendingCount = state.approvals.count { it.status == ApprovalStatus.PENDING.name }
    val openIncidents = state.budgetIncidents.count { !it.resolved }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier.fillMaxWidth().background(extra.rail).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Inbox", style = MaterialTheme.typography.headlineSmall)
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.clip(RoundedCornerShape(10.dp))) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Approvals ($pendingCount)") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Alerts ($openIncidents)") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Activity") })
            }
        }
        HorizontalDivider(color = extra.border)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (tab) {
                0 -> {
                    if (state.approvals.isEmpty()) {
                        item {
                            EmptyPlaceholder(Icons.Outlined.VerifiedUser, "All caught up", "Hire requests, budget overrides, and governed actions appear here.")
                        }
                    } else {
                        items(state.approvals, key = { it.id }) { ap ->
                            val isPending = ap.status == ApprovalStatus.PENDING.name
                            val badgeColor = when (ap.status) {
                                ApprovalStatus.APPROVED.name -> PaperclipColors.Success
                                ApprovalStatus.REJECTED.name -> PaperclipColors.Destructive
                                else -> PaperclipColors.Warning
                            }
                            var note by remember(ap.id) { mutableStateOf("") }
                            PaperclipCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SemanticChip(ap.status, badgeColor)
                                    SemanticChip(ap.type.replace("_", " "), extra.muted)
                                    Spacer(Modifier.weight(1f))
                                    Text(relativeTime(ap.createdAt), style = MaterialTheme.typography.labelSmall, color = extra.muted)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(ap.title, style = MaterialTheme.typography.titleMedium)
                                if (ap.description.isNotBlank()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(ap.description, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                                }
                                if (isPending) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = note, onValueChange = { note = it },
                                        placeholder = { Text("Optional decision note") },
                                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onDecideApproval(ap.id, true, note) },
                                            modifier = Modifier.weight(1f).height(44.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = PaperclipColors.Success, contentColor = Color.White),
                                            shape = RoundedCornerShape(10.dp),
                                        ) { Text("Approve") }
                                        OutlinedButton(
                                            onClick = { onDecideApproval(ap.id, false, note) },
                                            modifier = Modifier.weight(1f).height(44.dp),
                                            shape = RoundedCornerShape(10.dp),
                                        ) { Text("Reject", color = PaperclipColors.Destructive) }
                                    }
                                } else if (!ap.decisionNote.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("Note: ${ap.decisionNote}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (state.budgetIncidents.isEmpty()) {
                        item {
                            EmptyPlaceholder(Icons.Outlined.Shield, "No budget alerts", "Warnings at 80% and hard-stop pauses appear here.")
                        }
                    } else {
                        items(state.budgetIncidents, key = { it.id }) { inc ->
                            val isHard = inc.severity == "hard_stop"
                            val color = if (inc.resolved) PaperclipColors.Success else if (isHard) PaperclipColors.Destructive else PaperclipColors.Warning
                            PaperclipCard(onClick = onOpenCosts) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SemanticChip(if (inc.resolved) "Resolved" else if (isHard) "Hard Stop" else "Warning", color)
                                    Text(inc.scopeType, style = MaterialTheme.typography.labelSmall, color = extra.muted)
                                    Spacer(Modifier.weight(1f))
                                    Text(relativeTime(inc.createdAt), style = MaterialTheme.typography.labelSmall, color = extra.muted)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(inc.message, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${formatCentsExact(inc.observedCents)} / ${formatCents(inc.limitCents)}",
                                    style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = extra.muted,
                                )
                            }
                        }
                    }
                }
                2 -> {
                    if (state.activityLog.isEmpty()) {
                        item { EmptyPlaceholder(Icons.Outlined.History, "No audit events", "Every mutating action is recorded here.") }
                    } else {
                        items(state.activityLog, key = { it.id }) { entry ->
                            PaperclipCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    SemanticChip(entry.action, if (entry.action.contains("hard_stop") || entry.action.contains("fail")) PaperclipColors.Destructive else PaperclipColors.LivenessBlue)
                                    Text(relativeTime(entry.createdAt), style = MaterialTheme.typography.labelSmall, color = extra.muted)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(entry.summary, style = MaterialTheme.typography.bodyMedium)
                                Text("Actor: ${entry.actorName} (${entry.actorType}) • ${entry.entityType}", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                            }
                        }
                    }
                }
            }
        }
    }
}
