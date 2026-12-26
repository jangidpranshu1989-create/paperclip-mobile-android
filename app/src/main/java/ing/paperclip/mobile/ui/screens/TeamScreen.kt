package ing.paperclip.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ing.paperclip.mobile.core.engine.defaultModelFor
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.ui.AppUiState
import ing.paperclip.mobile.ui.components.*
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors

@Composable
fun TeamScreen(
    state: AppUiState,
    onOpenAgent: (String) -> Unit,
    onWakeAgent: (String) -> Unit,
    onTogglePause: (String, Boolean) -> Unit,
    onHireAgent: (
        name: String, role: AgentRole, title: String, capabilities: String, reportsTo: String?,
        adapterType: AdapterType, model: String, endpointUrl: String, secretName: String?,
        budgetDollars: Double, intervalMinutes: Int, systemPrompt: String
    ) -> Unit,
) {
    val extra = LocalPaperclipColors.current
    var orgView by remember { mutableStateOf(true) }
    var showHire by remember { mutableStateOf(false) }

    val orderedWithDepth = remember(state.agents, orgView) {
        if (!orgView) state.agents.map { it to 0 }
        else buildOrgTree(state.agents)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showHire = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Outlined.PersonAdd, contentDescription = null) },
                text = { Text("Hire Agent") },
            )
        },
    ) { pad ->
        Column(modifier = Modifier.fillMaxSize().padding(pad)) {
            Row(
                modifier = Modifier.fillMaxWidth().background(extra.rail).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Team (${state.agents.size})", style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = orgView, onClick = { orgView = true }, label = { Text("Org Chart") })
                    FilterChip(selected = !orgView, onClick = { orgView = false }, label = { Text("List") })
                }
            }
            HorizontalDivider(color = extra.border)

            if (state.agents.isEmpty()) {
                EmptyPlaceholder(
                    Icons.Outlined.Groups,
                    "No agents hired",
                    "Hire a CEO, Engineer, Researcher, or QA agent to start automating work.",
                    ctaLabel = "Hire First Agent",
                    onCta = { showHire = true },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(orderedWithDepth, key = { it.first.id }) { (agent, depth) ->
                        val isBusy = agent.id in state.runningAgentIds
                        val paused = agent.status == AgentStatus.PAUSED.name
                        Row(modifier = Modifier.fillMaxWidth().padding(start = (depth * 18).dp)) {
                            PaperclipCard(onClick = { onOpenAgent(agent.id) }) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    AgentAvatar(agent.name, agent.role, if (isBusy) AgentStatus.RUNNING.name else agent.status, sizeDp = 42)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(agent.name, style = MaterialTheme.typography.titleMedium)
                                            SemanticChip(AgentRole.fromCode(agent.role).label, PaperclipColors.LivenessBlue)
                                        }
                                        Text("${agent.title.ifEmpty { agent.role }} • ${adapterShortLabel(agent.adapterType)}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                                        if (agent.pauseReason == "budget") {
                                            Text("Paused: budget hard limit", style = MaterialTheme.typography.labelSmall, color = PaperclipColors.Destructive)
                                        }
                                    }
                                    IconButton(onClick = { onTogglePause(agent.id, !paused) }) {
                                        Icon(
                                            if (paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                            contentDescription = if (paused) "Resume" else "Pause",
                                            tint = if (paused) PaperclipColors.Warning else extra.muted,
                                        )
                                    }
                                    IconButton(onClick = { onWakeAgent(agent.id) }, enabled = !isBusy && !paused) {
                                        if (isBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        else Icon(Icons.Outlined.Bolt, contentDescription = "Wake", tint = PaperclipColors.LivenessBlue)
                                    }
                                }
                                if (agent.budgetMonthlyCents > 0L) {
                                    Spacer(Modifier.height(10.dp))
                                    BudgetBar("Budget", agent.spentMonthlyCents, agent.budgetMonthlyCents, agent.pauseReason)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHire) {
        HireAgentDialog(
            peers = state.agents,
            secrets = state.secrets,
            onDismiss = { showHire = false },
            onConfirm = { name, role, title, cap, boss, adapter, model, url, sec, budget, interval, prompt ->
                showHire = false
                onHireAgent(name, role, title, cap, boss, adapter, model, url, sec, budget, interval, prompt)
            },
        )
    }
}

private fun buildOrgTree(agents: List<AgentEntity>): List<Pair<AgentEntity, Int>> {
    val byId = agents.associateBy { it.id }
    val children = agents.groupBy { if (it.reportsTo != null && it.reportsTo in byId) it.reportsTo else null }
    val out = mutableListOf<Pair<AgentEntity, Int>>()
    val visited = mutableSetOf<String>()
    fun dfs(parentId: String?, depth: Int) {
        children[parentId].orEmpty().forEach { node ->
            if (visited.add(node.id)) {
                out += node to depth.coerceAtMost(4)
                dfs(node.id, depth + 1)
            }
        }
    }
    dfs(null, 0)
    agents.filter { it.id !in visited }.forEach { out += it to 0 }
    return out
}

@Composable
fun HireAgentDialog(
    peers: List<AgentEntity>,
    secrets: List<SecretMetadataEntity>,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String, role: AgentRole, title: String, capabilities: String, reportsTo: String?,
        adapterType: AdapterType, model: String, endpointUrl: String, secretName: String?,
        budgetDollars: Double, intervalMinutes: Int, systemPrompt: String
    ) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(AgentRole.ENGINEER) }
    var title by remember { mutableStateOf("") }
    var capabilities by remember { mutableStateOf("") }
    var reportsTo by remember { mutableStateOf(peers.firstOrNull { it.role == AgentRole.CEO.name }?.id ?: peers.firstOrNull()?.id) }
    var adapter by remember { mutableStateOf(AdapterType.LOCAL_SCRIPTED) }
    var model by remember { mutableStateOf(defaultModelFor(AdapterType.LOCAL_SCRIPTED)) }
    var endpoint by remember { mutableStateOf("") }
    var secretName by remember { mutableStateOf(secrets.firstOrNull()?.name) }
    var budget by remember { mutableStateOf("10") }
    var interval by remember { mutableStateOf("0") }
    var prompt by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hire Agent") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item {
                    Text("Role", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AgentRole.entries) { r -> FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.label) }) }
                    }
                }
                item { OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = capabilities, onValueChange = { capabilities = it }, label = { Text("Capabilities") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item {
                    Text("Adapter Runtime", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AdapterType.entries) { ad ->
                            FilterChip(
                                selected = adapter == ad,
                                onClick = { adapter = ad; model = defaultModelFor(ad) },
                                label = { Text(adapterShortLabel(ad.name)) },
                            )
                        }
                    }
                }
                item { OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                if (adapter == AdapterType.OPENAI_COMPATIBLE || adapter == AdapterType.HTTP_WEBHOOK || adapter == AdapterType.ANTHROPIC) {
                    item {
                        OutlinedTextField(
                            value = endpoint, onValueChange = { endpoint = it },
                            label = { Text(if (adapter == AdapterType.HTTP_WEBHOOK) "Webhook URL" else "Custom Base URL (optional / Ollama)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (adapter != AdapterType.LOCAL_SCRIPTED && secrets.isNotEmpty()) {
                    item {
                        Text("API Key Secret", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(selected = secretName == null, onClick = { secretName = null }, label = { Text("None") }) }
                            items(secrets) { s -> FilterChip(selected = secretName == s.name, onClick = { secretName = s.name }, label = { Text(s.name) }) }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = budget, onValueChange = { budget = it }, label = { Text("$/mo cap") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = interval, onValueChange = { interval = it }, label = { Text("Timer (min)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    }
                }
                if (peers.isNotEmpty()) {
                    item {
                        Text("Reports To", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(selected = reportsTo == null, onClick = { reportsTo = null }, label = { Text("Board (Top)") }) }
                            items(peers) { p -> FilterChip(selected = reportsTo == p.id, onClick = { reportsTo = p.id }, label = { Text(p.name) }) }
                        }
                    }
                }
                item { OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("System instructions") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth()) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(name, role, title, capabilities, reportsTo, adapter, model, endpoint, secretName, budget.toDoubleOrNull() ?: 0.0, interval.toIntOrNull() ?: 0, prompt)
                },
                enabled = name.isNotBlank(),
            ) { Text("Hire") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
