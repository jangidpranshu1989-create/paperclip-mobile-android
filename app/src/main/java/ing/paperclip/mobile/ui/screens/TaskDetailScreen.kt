package ing.paperclip.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ing.paperclip.mobile.core.engine.formatCentsExact
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.ui.AppUiState
import ing.paperclip.mobile.ui.MainViewModel
import ing.paperclip.mobile.ui.components.*
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors

@Composable
fun TaskDetailScreen(
    issueId: String,
    state: AppUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenTask: (String) -> Unit,
) {
    val extra = LocalPaperclipColors.current
    val issue = state.issues.firstOrNull { it.id == issueId }
    if (issue == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Task not found")
            TextButton(onClick = onBack) { Text("Back") }
        }
        return
    }

    val comments by viewModel.observeComments(issueId).collectAsState(initial = emptyList())
    val docs by viewModel.observeDocuments(issueId).collectAsState(initial = emptyList())
    val subtasks by viewModel.observeSubtasks(issueId).collectAsState(initial = emptyList())
    val runs by viewModel.observeRunsForIssue(issueId).collectAsState(initial = emptyList())
    var goalAncestry by remember(issue.goalId, issue.projectId) { mutableStateOf<List<GoalEntity>>(emptyList()) }
    LaunchedEffect(issue.goalId, issue.projectId) {
        goalAncestry = viewModel.getGoalAncestry(issue.goalId, issue.projectId)
    }

    var activeTab by remember { mutableIntStateOf(0) }
    var draftMessage by remember { mutableStateOf("") }
    var showNewSubtask by remember { mutableStateOf(false) }
    var showNewDoc by remember { mutableStateOf(false) }
    val status = IssueStatus.fromCode(issue.status)
    val assignee = state.agents.firstOrNull { it.id == issue.assigneeAgentId }
    val isRunning = issue.id in state.runningIssueIds

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extra.rail)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IssueIdentifierBadge(issue.identifier)
                    if (issue.checkoutRunId != null) {
                        SemanticChip("Checkout Lock", PaperclipColors.LivenessBlue, Icons.Outlined.Lock)
                    }
                }
                Text(issue.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
            Button(
                onClick = { viewModel.runAgentOnIssue(issue.id, issue.assigneeAgentId) },
                enabled = !isRunning && !status.isTerminal,
                colors = ButtonDefaults.buttonColors(containerColor = PaperclipColors.LivenessBlue, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                if (isRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text(if (isRunning) "Running" else "Run", style = MaterialTheme.typography.labelLarge)
            }
        }
        HorizontalDivider(color = extra.border)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Goal Ancestry Banner
            if (goalAncestry.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PaperclipColors.LivenessBlue.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, PaperclipColors.LivenessBlue.copy(alpha = 0.30f)),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Flag, contentDescription = null, tint = PaperclipColors.LivenessBlue, modifier = Modifier.size(16.dp))
                            Text(goalAncestry.joinToString(" › ") { it.title }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            // Title & Description
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(issue.title, style = MaterialTheme.typography.titleLarge)
                    if (issue.description.isNotBlank()) {
                        Text(issue.description, style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                    }
                }
            }

            // Quick status chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(IssueStatus.entries) { st ->
                        FilterChip(
                            selected = st == status,
                            onClick = { viewModel.updateIssueStatus(issue.id, st) },
                            label = { Text(st.label) },
                        )
                    }
                }
            }

            // Assignee selector
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Assignee:", style = MaterialTheme.typography.labelLarge, color = extra.muted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.agents) { a ->
                            FilterChip(
                                selected = a.id == assignee?.id,
                                onClick = { viewModel.assignIssue(issue.id, a.id) },
                                label = { Text("${a.name} (${AgentRole.fromCode(a.role).label})") },
                            )
                        }
                    }
                }
            }

            // Sub-navigation tabs
            item {
                TabRow(selectedTabIndex = activeTab, containerColor = extra.rail, modifier = Modifier.clip(RoundedCornerShape(10.dp))) {
                    Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Thread (${comments.size})") })
                    Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Sub (${subtasks.size})") })
                    Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Docs (${docs.size})") })
                    Tab(selected = activeTab == 3, onClick = { activeTab = 3 }, text = { Text("Runs (${runs.size})") })
                }
            }

            when (activeTab) {
                0 -> {
                    if (comments.isEmpty()) {
                        item { Text("No messages yet. Post instructions or tap Run to wake the assigned agent.", style = MaterialTheme.typography.bodySmall, color = extra.muted) }
                    } else {
                        items(comments, key = { it.id }) { c ->
                            // Paperclip DESIGN.md Ownership Rule: ONLY viewer messages get solid #2563eb bubble.
                            val isUser = c.authorType == CommentAuthorType.USER.name
                            val isSystem = c.authorType == CommentAuthorType.SYSTEM.name
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
                            ) {
                                Text("${c.authorName} • ${relativeTime(c.createdAt)}", style = MaterialTheme.typography.labelSmall, color = extra.muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = when {
                                        isUser -> PaperclipColors.LivenessBlue
                                        isSystem -> extra.elevated
                                        else -> MaterialTheme.colorScheme.surface
                                    },
                                    border = if (isUser) null else BorderStroke(1.dp, extra.border),
                                    modifier = Modifier.widthIn(max = 310.dp),
                                ) {
                                    Text(
                                        c.body,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        OutlinedButton(onClick = { showNewSubtask = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Subtask")
                        }
                    }
                    items(subtasks, key = { it.id }) { sub ->
                        val st = IssueStatus.fromCode(sub.status)
                        PaperclipCard(onClick = { onOpenTask(sub.id) }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IssueIdentifierBadge(sub.identifier)
                                SemanticChip(st.label, statusColor(st))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(sub.title, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                2 -> {
                    item {
                        OutlinedButton(onClick = { showNewDoc = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Document")
                        }
                    }
                    items(docs, key = { it.id }) { doc ->
                        PaperclipCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(doc.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                SemanticChip(doc.kind, PaperclipColors.ReviewViolet)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(doc.contentMarkdown, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                3 -> {
                    items(runs, key = { it.id }) { run ->
                        val runColor = when (HeartbeatRunStatus.valueOf(run.status)) {
                            HeartbeatRunStatus.SUCCEEDED -> PaperclipColors.Success
                            HeartbeatRunStatus.RUNNING -> PaperclipColors.LivenessBlue
                            HeartbeatRunStatus.FAILED, HeartbeatRunStatus.CANCELLED -> PaperclipColors.Destructive
                            HeartbeatRunStatus.QUEUED -> PaperclipColors.Warning
                        }
                        PaperclipCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SemanticChip(run.status, runColor)
                                Text(adapterShortLabel(run.adapterType), style = MaterialTheme.typography.labelSmall, color = extra.muted)
                                Spacer(Modifier.weight(1f))
                                Text(formatCentsExact(run.costCents), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, color = extra.muted)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(run.summary ?: run.error ?: "No summary", style = MaterialTheme.typography.bodySmall)
                            Text("${run.inputTokens + run.outputTokens} tokens • ${relativeTime(run.createdAt)}", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        }
                    }
                }
            }
        }

        // Bottom composer
        HorizontalDivider(color = extra.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extra.rail)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draftMessage,
                onValueChange = { draftMessage = it },
                placeholder = { Text("Instruct agent or leave note...") },
                modifier = Modifier.weight(1f),
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
            )
            IconButton(
                onClick = {
                    viewModel.addComment(issue.id, draftMessage)
                    draftMessage = ""
                },
                enabled = draftMessage.isNotBlank(),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = PaperclipColors.LivenessBlue,
                    contentColor = Color.White,
                    disabledContainerColor = extra.elevated,
                ),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send")
            }
        }
    }

    if (showNewSubtask) {
        CreateTaskDialog(
            agents = state.agents,
            goals = state.goals,
            projects = state.projects,
            onDismiss = { showNewSubtask = false },
            onConfirm = { t, d, p, a, g, pr ->
                showNewSubtask = false
                viewModel.createIssue(t, d, p, a, g ?: issue.goalId, pr ?: issue.projectId, parentId = issue.id)
            },
        )
    }

    if (showNewDoc) {
        var title by remember { mutableStateOf("Notes") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewDoc = false },
            title = { Text("Save Document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Markdown content") }, minLines = 4, maxLines = 8)
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.saveDocument(issue.id, title, body); showNewDoc = false }, enabled = body.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNewDoc = false }) { Text("Cancel") } },
        )
    }
}
