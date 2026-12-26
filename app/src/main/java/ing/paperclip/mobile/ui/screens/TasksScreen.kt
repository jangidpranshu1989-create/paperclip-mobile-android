package ing.paperclip.mobile.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.ui.AppUiState
import ing.paperclip.mobile.ui.components.*
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors

@Composable
fun TasksScreen(
    state: AppUiState,
    openCreateInitially: Boolean,
    onConsumedCreateTrigger: () -> Unit,
    onOpenTask: (String) -> Unit,
    onCreateTask: (title: String, desc: String, priority: IssuePriority, assigneeId: String?, goalId: String?, projectId: String?) -> Unit,
) {
    val extra = LocalPaperclipColors.current
    var search by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf<IssueStatus?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    LaunchedEffect(openCreateInitially) {
        if (openCreateInitially) {
            showCreate = true
            onConsumedCreateTrigger()
        }
    }

    val filtered = remember(state.issues, search, selectedStatus) {
        state.issues.filter { issue ->
            val stMatch = selectedStatus == null || IssueStatus.fromCode(issue.status) == selectedStatus
            val q = search.trim()
            val qMatch = q.isEmpty() || issue.title.contains(q, true) || issue.identifier.contains(q, true) || issue.description.contains(q, true)
            stMatch && qMatch
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("New Task") },
            )
        },
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(extra.rail)
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Tasks", style = MaterialTheme.typography.headlineSmall)
                    Text("${filtered.size} shown", style = MaterialTheme.typography.labelMedium, color = extra.muted)
                }
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search tasks or ID (e.g. ACM-1)") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) { Icon(Icons.Outlined.Close, contentDescription = "Clear") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = selectedStatus == null, onClick = { selectedStatus = null }, label = { Text("All (${state.issues.size})") })
                    }
                    items(IssueStatus.entries) { st ->
                        val cnt = state.issues.count { IssueStatus.fromCode(it.status) == st }
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = if (selectedStatus == st) null else st },
                            label = { Text("${st.label} ($cnt)") },
                        )
                    }
                }
            }
            HorizontalDivider(color = extra.border)

            if (filtered.isEmpty()) {
                EmptyPlaceholder(
                    Icons.Outlined.TaskAlt,
                    if (state.issues.isEmpty()) "No tasks yet" else "No matching tasks",
                    if (state.issues.isEmpty()) "Create a task and assign it to an AI agent to start executing." else "Try clearing filters or search terms.",
                    ctaLabel = "Create Task",
                    onCta = { showCreate = true },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.id }) { issue ->
                        val st = IssueStatus.fromCode(issue.status)
                        val pr = IssuePriority.fromCode(issue.priority)
                        val assignee = state.agents.firstOrNull { it.id == issue.assigneeAgentId }
                        val running = issue.id in state.runningIssueIds
                        PaperclipCard(onClick = { onOpenTask(issue.id) }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IssueIdentifierBadge(issue.identifier)
                                SemanticChip(st.label, statusColor(st))
                                SemanticChip(pr.label, priorityColor(pr))
                                Spacer(Modifier.weight(1f))
                                if (running || issue.checkoutRunId != null) {
                                    SemanticChip("Locked", PaperclipColors.LivenessBlue, Icons.Outlined.Lock)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(issue.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (issue.description.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(issue.description, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (assignee != null) {
                                        AgentAvatar(assignee.name, assignee.role, assignee.status, sizeDp = 22)
                                        Text(assignee.name, style = MaterialTheme.typography.labelMedium, color = extra.muted)
                                    } else {
                                        Icon(Icons.Outlined.PersonOutline, contentDescription = null, tint = extra.muted, modifier = Modifier.size(16.dp))
                                        Text("Unassigned", style = MaterialTheme.typography.labelMedium, color = extra.muted)
                                    }
                                }
                                Text(relativeTime(issue.updatedAt), style = MaterialTheme.typography.labelSmall, color = extra.muted)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateTaskDialog(
            agents = state.agents,
            goals = state.goals,
            projects = state.projects,
            onDismiss = { showCreate = false },
            onConfirm = { t, d, p, a, g, pr ->
                showCreate = false
                onCreateTask(t, d, p, a, g, pr)
            },
        )
    }
}

@Composable
fun CreateTaskDialog(
    agents: List<AgentEntity>,
    goals: List<GoalEntity>,
    projects: List<ProjectEntity>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, desc: String, priority: IssuePriority, assigneeId: String?, goalId: String?, projectId: String?) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(IssuePriority.MEDIUM) }
    var assigneeId by remember { mutableStateOf(agents.firstOrNull()?.id) }
    var goalId by remember { mutableStateOf(goals.firstOrNull()?.id) }
    var projectId by remember { mutableStateOf(projects.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Details / acceptance criteria") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                Text("Priority", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(IssuePriority.entries) { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.label) })
                    }
                }
                if (agents.isNotEmpty()) {
                    Text("Assignee", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(selected = assigneeId == null, onClick = { assigneeId = null }, label = { Text("None") })
                        }
                        items(agents) { a ->
                            FilterChip(selected = assigneeId == a.id, onClick = { assigneeId = a.id }, label = { Text(a.name) })
                        }
                    }
                }
                if (projects.isNotEmpty()) {
                    Text("Project", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(selected = projectId == null, onClick = { projectId = null }, label = { Text("None") })
                        }
                        items(projects) { p ->
                            FilterChip(selected = projectId == p.id, onClick = { projectId = p.id }, label = { Text(p.name) })
                        }
                    }
                }
                if (goals.isNotEmpty()) {
                    Text("Goal", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(selected = goalId == null, onClick = { goalId = null }, label = { Text("None") })
                        }
                        items(goals) { g ->
                            FilterChip(selected = goalId == g.id, onClick = { goalId = g.id }, label = { Text(g.title.take(18)) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(title, desc, priority, assigneeId, goalId, projectId) }, enabled = title.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
