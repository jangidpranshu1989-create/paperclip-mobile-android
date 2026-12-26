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
import androidx.compose.ui.unit.dp
import ing.paperclip.mobile.core.engine.defaultModelFor
import ing.paperclip.mobile.core.engine.formatCentsExact
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.ui.AppUiState
import ing.paperclip.mobile.ui.MainViewModel
import ing.paperclip.mobile.ui.components.*
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors

@Composable
fun AgentDetailScreen(
    agentId: String,
    state: AppUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val extra = LocalPaperclipColors.current
    val agent = state.agents.firstOrNull { it.id == agentId }
    if (agent == null) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Agent not found")
            TextButton(onClick = onBack) { Text("Back") }
        }
        return
    }
    val runs by viewModel.observeRunsForAgent(agentId).collectAsState(initial = emptyList())
    val isBusy = agentId in state.runningAgentIds
    val paused = agent.status == AgentStatus.PAUSED.name

    var adapter by remember(agent.id, agent.adapterType) { mutableStateOf(AdapterType.fromCode(agent.adapterType)) }
    var model by remember(agent.id, agent.model) { mutableStateOf(agent.model) }
    var endpoint by remember(agent.id, agent.endpointUrl) { mutableStateOf(agent.endpointUrl) }
    var secretName by remember(agent.id, agent.apiKeySecretName) { mutableStateOf(agent.apiKeySecretName) }
    var budget by remember(agent.id, agent.budgetMonthlyCents) { mutableStateOf((agent.budgetMonthlyCents / 100.0).toString()) }
    var interval by remember(agent.id, agent.heartbeatIntervalMinutes) { mutableStateOf(agent.heartbeatIntervalMinutes.toString()) }
    var systemPrompt by remember(agent.id, agent.systemPrompt) { mutableStateOf(agent.systemPrompt) }
    var selectedRunId by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(extra.rail).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            AgentAvatar(agent.name, agent.role, if (isBusy) AgentStatus.RUNNING.name else agent.status, sizeDp = 36)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(agent.name, style = MaterialTheme.typography.titleMedium)
                Text("${agent.title} • ${agent.status}", style = MaterialTheme.typography.labelSmall, color = extra.muted)
            }
            IconButton(onClick = { viewModel.toggleAgentPause(agent.id, !paused) }) {
                Icon(if (paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, contentDescription = null)
            }
            Button(
                onClick = { viewModel.wakeAgent(agent.id) },
                enabled = !isBusy && !paused,
                colors = ButtonDefaults.buttonColors(containerColor = PaperclipColors.LivenessBlue, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(if (isBusy) "Running" else "Wake")
            }
        }
        HorizontalDivider(color = extra.border)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                PaperclipCard {
                    BudgetBar("Monthly Spend & Cap", agent.spentMonthlyCents, agent.budgetMonthlyCents, agent.pauseReason)
                    if (agent.errorReason != null) {
                        Spacer(Modifier.height(6.dp))
                        Text("Last error: ${agent.errorReason}", style = MaterialTheme.typography.bodySmall, color = PaperclipColors.Destructive)
                    }
                }
            }

            item {
                PaperclipCard {
                    Text("Runtime & Adapter Configuration", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AdapterType.entries) { ad ->
                            FilterChip(
                                selected = adapter == ad,
                                onClick = { adapter = ad; model = defaultModelFor(ad) },
                                label = { Text(adapterShortLabel(ad.name)) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("Base / Webhook URL (optional)") }, placeholder = { Text("https://openrouter.ai/api/v1") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (state.secrets.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Encrypted API Key Secret", style = MaterialTheme.typography.labelMedium, color = extra.muted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(selected = secretName == null, onClick = { secretName = null }, label = { Text("None") }) }
                            items(state.secrets) { s -> FilterChip(selected = secretName == s.name, onClick = { secretName = s.name }, label = { Text(s.name) }) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = budget, onValueChange = { budget = it }, label = { Text("Budget ($/mo)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = interval, onValueChange = { interval = it }, label = { Text("Auto wake (min)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = systemPrompt, onValueChange = { systemPrompt = it }, label = { Text("System Prompt / Role Instructions") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            viewModel.updateAgent(
                                agent.copy(
                                    adapterType = adapter.name,
                                    model = model.trim().ifEmpty { defaultModelFor(adapter) },
                                    endpointUrl = endpoint.trim(),
                                    apiKeySecretName = secretName,
                                    budgetMonthlyCents = ((budget.toDoubleOrNull() ?: 0.0) * 100).toLong().coerceAtLeast(0L),
                                    heartbeatIntervalMinutes = (interval.toIntOrNull() ?: 0).coerceAtLeast(0),
                                    systemPrompt = systemPrompt.trim(),
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) { Text("Save Configuration") }
                }
            }

            item { SectionHeader("Heartbeat Run History (${runs.size})") }
            items(runs, key = { it.id }) { run ->
                val runColor = when (HeartbeatRunStatus.valueOf(run.status)) {
                    HeartbeatRunStatus.SUCCEEDED -> PaperclipColors.Success
                    HeartbeatRunStatus.RUNNING -> PaperclipColors.LivenessBlue
                    HeartbeatRunStatus.FAILED, HeartbeatRunStatus.CANCELLED -> PaperclipColors.Destructive
                    HeartbeatRunStatus.QUEUED -> PaperclipColors.Warning
                }
                val expanded = selectedRunId == run.id
                PaperclipCard(onClick = { selectedRunId = if (expanded) null else run.id }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SemanticChip(run.status, runColor)
                        Text(run.model, style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        Spacer(Modifier.weight(1f))
                        Text(formatCentsExact(run.costCents), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, color = extra.muted)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(run.summary ?: run.error ?: "Running...", style = MaterialTheme.typography.bodySmall)
                    Text("${run.inputTokens + run.outputTokens} tok • ${relativeTime(run.createdAt)}", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                    if (expanded) {
                        val events by viewModel.observeRunEvents(run.id).collectAsState(initial = emptyList())
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = extra.border)
                        Spacer(Modifier.height(6.dp))
                        events.forEach { ev ->
                            Text(
                                "[${ev.seq}] ${ev.eventType}: ${ev.message}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = if (ev.level == "error") PaperclipColors.Destructive else extra.muted,
                            )
                        }
                    }
                }
            }
        }
    }
}
