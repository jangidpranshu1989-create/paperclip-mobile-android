package ing.paperclip.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ing.paperclip.mobile.core.engine.formatCents
import ing.paperclip.mobile.core.engine.formatCentsExact
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.ui.AppUiState
import ing.paperclip.mobile.ui.MainViewModel
import ing.paperclip.mobile.ui.components.*
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors

@Composable
private fun SubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    fabLabel: String? = null,
    onFab: (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val extra = LocalPaperclipColors.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().background(extra.rail).padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
                    Text(title, style = MaterialTheme.typography.titleLarge)
                }
                HorizontalDivider(color = extra.border)
            }
        },
        floatingActionButton = {
            if (fabLabel != null && onFab != null) {
                ExtendedFloatingActionButton(
                    onClick = onFab,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(fabLabel) },
                )
            }
        },
        content = content,
    )
}

@Composable
fun GoalsScreen(state: AppUiState, viewModel: MainViewModel, onBack: () -> Unit) {
    val extra = LocalPaperclipColors.current
    var showCreate by remember { mutableStateOf(false) }

    SubScreenScaffold("Goals & Ancestry", onBack, "New Goal", { showCreate = true }) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.goals.isEmpty()) {
                item { EmptyPlaceholder(Icons.Outlined.Flag, "No goals yet", "Define company goals so every agent task carries clear context.") }
            }
            items(state.goals, key = { it.id }) { goal ->
                val achieved = goal.status == GoalStatus.ACHIEVED.name
                val parent = state.goals.firstOrNull { it.id == goal.parentId }
                PaperclipCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SemanticChip(goal.level, PaperclipColors.LivenessBlue)
                        SemanticChip(goal.status, if (achieved) PaperclipColors.Success else PaperclipColors.Warning)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { viewModel.updateGoalStatus(goal.id, if (achieved) GoalStatus.ACTIVE else GoalStatus.ACHIEVED) }) {
                            Icon(if (achieved) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, contentDescription = "Toggle achieved", tint = if (achieved) PaperclipColors.Success else extra.muted)
                        }
                    }
                    Text(goal.title, style = MaterialTheme.typography.titleSmall)
                    if (parent != null) Text("Parent: ${parent.title}", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                    if (goal.description.isNotBlank()) Text(goal.description, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
            }
        }
    }

    if (showCreate) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var level by remember { mutableStateOf(GoalLevel.COMPANY) }
        var parentId by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New Goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Goal title") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 3)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(GoalLevel.entries) { l -> FilterChip(selected = level == l, onClick = { level = l }, label = { Text(l.label) }) }
                    }
                    if (state.goals.isNotEmpty()) {
                        Text("Parent goal", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(selected = parentId == null, onClick = { parentId = null }, label = { Text("Top-level") }) }
                            items(state.goals) { g -> FilterChip(selected = parentId == g.id, onClick = { parentId = g.id }, label = { Text(g.title.take(18)) }) }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { viewModel.createGoal(title, desc, level, parentId); showCreate = false }, enabled = title.isNotBlank()) { Text("Create") } },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ProjectsScreen(state: AppUiState, viewModel: MainViewModel, onBack: () -> Unit) {
    val extra = LocalPaperclipColors.current
    var showCreate by remember { mutableStateOf(false) }

    SubScreenScaffold("Projects", onBack, "New Project", { showCreate = true }) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.projects.isEmpty()) {
                item { EmptyPlaceholder(Icons.Outlined.Folder, "No projects yet", "Group tasks, budgets, and goals into projects.") }
            }
            items(state.projects, key = { it.id }) { p ->
                val count = state.issues.count { it.projectId == p.id }
                val goal = state.goals.firstOrNull { it.id == p.goalId }
                PaperclipCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        SemanticChip("$count tasks", PaperclipColors.ReviewViolet)
                    }
                    if (goal != null) Text("Goal: ${goal.title}", style = MaterialTheme.typography.labelSmall, color = PaperclipColors.LivenessBlue)
                    if (p.description.isNotBlank()) Text(p.description, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    if (p.budgetMonthlyCents > 0L) {
                        Spacer(Modifier.height(8.dp))
                        BudgetBar("Project Budget", p.spentMonthlyCents, p.budgetMonthlyCents, p.pauseReason)
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var budget by remember { mutableStateOf("10") }
        var goalId by remember { mutableStateOf(state.goals.firstOrNull()?.id) }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 3)
                    OutlinedTextField(value = budget, onValueChange = { budget = it }, label = { Text("Budget ($/mo)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    if (state.goals.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(state.goals) { g -> FilterChip(selected = goalId == g.id, onClick = { goalId = g.id }, label = { Text(g.title.take(18)) }) }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { viewModel.createProject(name, desc, goalId, null, budget.toDoubleOrNull() ?: 0.0); showCreate = false }, enabled = name.isNotBlank()) { Text("Create") } },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun RoutinesScreen(state: AppUiState, viewModel: MainViewModel, onBack: () -> Unit) {
    val extra = LocalPaperclipColors.current
    var showCreate by remember { mutableStateOf(false) }

    SubScreenScaffold("Scheduled Routines", onBack, "New Routine", { showCreate = true }) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text("Android WorkManager runs due routines automatically in the background (min 15 min interval).", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            items(state.routines, key = { it.id }) { rt ->
                val agent = state.agents.firstOrNull { it.id == rt.agentId }
                val active = rt.status == RoutineStatus.ACTIVE.name
                PaperclipCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SemanticChip(if (active) "Active" else "Paused", if (active) PaperclipColors.Success else PaperclipColors.Warning)
                        Text("Every ${rt.intervalMinutes}m", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        Spacer(Modifier.weight(1f))
                        Text("${rt.runCount} runs", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(rt.name, style = MaterialTheme.typography.titleMedium)
                    Text(rt.promptTemplate, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Agent: ${agent?.name ?: "Unknown"}", style = MaterialTheme.typography.labelSmall, color = extra.muted, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.toggleRoutineStatus(rt) }) { Text(if (active) "Pause" else "Resume") }
                        Button(onClick = { viewModel.runRoutineNow(rt) }, shape = RoundedCornerShape(8.dp)) { Text("Run Now") }
                    }
                }
            }
        }
    }

    if (showCreate && state.agents.isNotEmpty()) {
        var name by remember { mutableStateOf("") }
        var prompt by remember { mutableStateOf("") }
        var interval by remember { mutableStateOf("60") }
        var agentId by remember { mutableStateOf(state.agents.first().id) }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New Routine") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Task prompt") }, minLines = 2)
                    OutlinedTextField(value = interval, onValueChange = { interval = it }, label = { Text("Interval (minutes, min 15)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.agents) { a -> FilterChip(selected = agentId == a.id, onClick = { agentId = a.id }, label = { Text(a.name) }) }
                    }
                }
            },
            confirmButton = { Button(onClick = { viewModel.createRoutine(name, prompt, agentId, interval.toIntOrNull() ?: 60); showCreate = false }, enabled = name.isNotBlank()) { Text("Create") } },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun CostsScreen(state: AppUiState, viewModel: MainViewModel, onBack: () -> Unit) {
    val extra = LocalPaperclipColors.current
    val company = state.activeCompany ?: return
    var limitInput by remember(company.budgetMonthlyCents) { mutableStateOf((company.budgetMonthlyCents / 100.0).toString()) }
    var hardStop by remember { mutableStateOf(state.budgetPolicies.firstOrNull { it.scopeType == BudgetScopeType.COMPANY.name }?.hardStopEnabled ?: true) }
    val totalTokens = state.costEvents.sumOf { it.inputTokens + it.outputTokens }

    SubScreenScaffold("Costs & Budget Guard", onBack) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                PaperclipCard {
                    BudgetBar("Company Monthly Cap", company.spentMonthlyCents, company.budgetMonthlyCents, company.pauseReason)
                    Spacer(Modifier.height(6.dp))
                    Text("Total logged tokens: $totalTokens • Receipts: ${state.costEvents.size}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
            }
            item {
                PaperclipCard {
                    Text("Edit Company Policy", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = limitInput, onValueChange = { limitInput = it }, label = { Text("Monthly Limit (USD)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("Hard-stop auto-pause at 100%", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = hardStop, onCheckedChange = { hardStop = it })
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.saveBudgetPolicy(BudgetScopeType.COMPANY, company.id, limitInput.toDoubleOrNull() ?: 25.0, 80, hardStop) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                    ) { Text("Save Policy (auto-resumes if raised)") }
                }
            }
            item { SectionHeader("Cost Events Ledger") }
            if (state.costEvents.isEmpty()) {
                item { Text("No token cost events yet.", style = MaterialTheme.typography.bodySmall, color = extra.muted) }
            }
            items(state.costEvents, key = { it.id }) { ev ->
                PaperclipCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(ev.model, style = MaterialTheme.typography.titleSmall)
                        Text(formatCentsExact(ev.costCents), fontFamily = FontFamily.Monospace, color = PaperclipColors.LivenessBlue)
                    }
                    Text("${ev.provider} • ${ev.inputTokens} in / ${ev.outputTokens} out • ${ev.costStatus} • ${relativeTime(ev.occurredAt)}", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                }
            }
        }
    }
}

@Composable
fun SecretsScreen(state: AppUiState, viewModel: MainViewModel, onBack: () -> Unit) {
    val extra = LocalPaperclipColors.current
    var showAdd by remember { mutableStateOf(false) }

    SubScreenScaffold("Encrypted Secrets Vault", onBack, "Add Secret", { showAdd = true }) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                PaperclipCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = PaperclipColors.Success)
                        Text("Values are encrypted with Android Keystore AES-256-GCM. Plaintext keys never enter Room DB or export bundles.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
            }
            if (state.secrets.isEmpty()) {
                item { EmptyPlaceholder(Icons.Outlined.Key, "No secrets saved", "Store OPENAI_API_KEY, ANTHROPIC_API_KEY, or GEMINI_API_KEY to enable live cloud agents.") }
            }
            items(state.secrets, key = { it.id }) { sec ->
                PaperclipCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sec.name, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleSmall)
                            Text(sec.maskedPreview, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                            if (sec.description.isNotBlank()) Text(sec.description, style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        }
                        IconButton(onClick = { viewModel.deleteSecret(sec) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = PaperclipColors.Destructive)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("OPENAI_API_KEY") }
        var value by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Encrypted Secret") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("OPENAI_API_KEY", "OPENROUTER_API_KEY", "ANTHROPIC_API_KEY", "GEMINI_API_KEY")) { preset ->
                            FilterChip(selected = name == preset, onClick = { name = preset }, label = { Text(preset.removeSuffix("_API_KEY")) })
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it.uppercase() }, label = { Text("Key Name") }, singleLine = true)
                    OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Secret Value") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (optional)") }, singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { viewModel.saveSecret(name, value, desc); showAdd = false }, enabled = name.isNotBlank() && value.isNotBlank()) { Text("Encrypt & Save") } },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun RemoteServerScreen(state: AppUiState, viewModel: MainViewModel, onBack: () -> Unit) {
    val extra = LocalPaperclipColors.current
    var showAdd by remember { mutableStateOf(false) }

    SubScreenScaffold("Remote Paperclip Server", onBack, "Connect Server", { showAdd = true }) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text("Optional companion mode: connect to a self-hosted or cloud Paperclip Node.js + Postgres server over HTTP to inspect health and remote companies.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            items(state.remoteServers, key = { it.id }) { srv ->
                val health = state.remoteHealthPreview[srv.id]
                val comps = state.remoteCompaniesPreview[srv.id].orEmpty()
                PaperclipCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(srv.label, style = MaterialTheme.typography.titleMedium)
                            Text(srv.baseUrl, style = MaterialTheme.typography.bodySmall, color = extra.muted, fontFamily = FontFamily.Monospace)
                        }
                        SemanticChip(srv.lastHealthStatus, if (health?.ok == true) PaperclipColors.Success else extra.muted)
                    }
                    if (comps.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Companies: ${comps.joinToString { it.name }}", style = MaterialTheme.typography.bodySmall, color = PaperclipColors.LivenessBlue)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.testRemoteServer(srv) }, shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f)) { Text("Test Connection") }
                        OutlinedButton(onClick = { viewModel.deleteRemoteServer(srv) }, shape = RoundedCornerShape(8.dp)) { Text("Remove", color = PaperclipColors.Destructive) }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var label by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("http://192.168.1.10:3100") }
        var token by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Remote Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Server URL") }, singleLine = true)
                    OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Bearer API Key (optional)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { viewModel.addRemoteServer(label, url, token); showAdd = false }, enabled = url.startsWith("http")) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }
}
