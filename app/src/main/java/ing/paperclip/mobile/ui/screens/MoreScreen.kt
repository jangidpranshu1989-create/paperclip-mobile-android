package ing.paperclip.mobile.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ing.paperclip.mobile.core.model.ThemeMode
import ing.paperclip.mobile.ui.AppUiState
import ing.paperclip.mobile.ui.components.PaperclipCard
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors
import kotlinx.coroutines.launch

@Composable
fun MoreScreen(
    state: AppUiState,
    onNavigate: (String) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onExportCompany: suspend () -> String?,
    onImportCompany: (String) -> Unit,
    onDeleteCompany: () -> Unit,
) {
    val extra = LocalPaperclipColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showImport by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Control Plane", style = MaterialTheme.typography.headlineSmall) }

        item {
            PaperclipCard {
                MenuRow(Icons.Outlined.Flag, "Goals & Ancestry", "${state.goals.size} goals linked across tasks", PaperclipColors.LivenessBlue) { onNavigate("goals") }
                HorizontalDivider(color = extra.border, modifier = Modifier.padding(vertical = 8.dp))
                MenuRow(Icons.Outlined.Folder, "Projects", "${state.projects.size} projects", PaperclipColors.ReviewViolet) { onNavigate("projects") }
                HorizontalDivider(color = extra.border, modifier = Modifier.padding(vertical = 8.dp))
                MenuRow(Icons.Outlined.Schedule, "Scheduled Routines", "${state.routines.size} WorkManager schedules", PaperclipColors.Success) { onNavigate("routines") }
                HorizontalDivider(color = extra.border, modifier = Modifier.padding(vertical = 8.dp))
                MenuRow(Icons.Outlined.AccountBalanceWallet, "Costs & Budget Guard", "${state.budgetPolicies.size} policies • ${state.costEvents.size} receipts", PaperclipColors.Warning) { onNavigate("costs") }
            }
        }

        item {
            PaperclipCard {
                MenuRow(Icons.Outlined.Key, "Encrypted Secrets Vault", "${state.secrets.size} AES-256-GCM Keystore secrets", PaperclipColors.Success) { onNavigate("secrets") }
                HorizontalDivider(color = extra.border, modifier = Modifier.padding(vertical = 8.dp))
                MenuRow(Icons.Outlined.CloudSync, "Remote Paperclip Server", "Optional companion mode (${state.remoteServers.size} saved)", PaperclipColors.LivenessBlue) { onNavigate("remote") }
            }
        }

        item {
            PaperclipCard {
                MenuRow(Icons.Outlined.Share, "Export Company JSON", "Portable org/tasks/goals bundle (secrets scrubbed)", extra.muted) {
                    scope.launch {
                        val json = onExportCompany() ?: return@launch
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_SUBJECT, "${state.activeCompany?.name ?: "company"}-paperclip.json")
                            putExtra(Intent.EXTRA_TEXT, json)
                        }
                        context.startActivity(Intent.createChooser(intent, "Export Paperclip Company"))
                    }
                }
                HorizontalDivider(color = extra.border, modifier = Modifier.padding(vertical = 8.dp))
                MenuRow(Icons.Outlined.FileUpload, "Import Company JSON", "Restore company template onto device", extra.muted) { showImport = true }
            }
        }

        item {
            PaperclipCard {
                Text("Appearance", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.themeMode == mode,
                            onClick = { onThemeChange(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (state.activeCompany != null) {
            item {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = PaperclipColors.Destructive, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete '${state.activeCompany.name}'", color = PaperclipColors.Destructive)
                }
            }
        }

        item {
            Text(
                "Paperclip Mobile v0.1.0 • Native Kotlin + Jetpack Compose + Room SQLite + WorkManager.\n100% standalone on-device control plane — no PC required.",
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }

    if (showImport) {
        ImportJsonDialog(
            onDismiss = { showImport = false },
            onConfirm = { raw -> showImport = false; onImportCompany(raw) },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Company?") },
            text = { Text("This permanently deletes '${state.activeCompany?.name}' and all its tasks, agents, runs, and costs from this phone.") },
            confirmButton = {
                Button(
                    onClick = { showDeleteConfirm = false; onDeleteCompany() },
                    colors = ButtonDefaults.buttonColors(containerColor = PaperclipColors.Destructive, contentColor = Color.White),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, tint: Color, onClick: () -> Unit) {
    val extra = LocalPaperclipColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = extra.muted)
    }
}
