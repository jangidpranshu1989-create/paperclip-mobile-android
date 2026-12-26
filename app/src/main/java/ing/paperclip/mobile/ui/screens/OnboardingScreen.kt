package ing.paperclip.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ing.paperclip.mobile.ui.components.PaperclipCard
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors

@Composable
fun OnboardingScreen(
    onQuickStart: () -> Unit,
    onCreateCompany: (name: String, desc: String, prefix: String, budgetDollars: Double) -> Unit,
    onImportJson: (String) -> Unit,
) {
    val extra = LocalPaperclipColors.current
    var showCreate by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(PaperclipColors.LivenessBlue),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.AttachFile, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Paperclip Mobile",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                "Run an entire AI-agent company natively on your phone — no PC required.",
                style = MaterialTheme.typography.bodyLarge,
                color = extra.muted,
            )
        }

        PaperclipCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureRow(Icons.Outlined.Lock, "Atomic task checkout & single-assignee locks")
                FeatureRow(Icons.Outlined.AccountTree, "Org charts, goals & goal-ancestry injection")
                FeatureRow(Icons.Outlined.Shield, "Approvals & budget hard-stop auto-pause")
                FeatureRow(Icons.Outlined.Key, "Android Keystore AES-256 encrypted secrets")
                FeatureRow(Icons.Outlined.Bolt, "Direct OpenAI, Claude, Gemini, Ollama & Offline runners")
            }
        }

        Button(
            onClick = onQuickStart,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Icon(Icons.Outlined.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Quick Start: Acme AI Labs", fontWeight = FontWeight.SemiBold)
        }

        OutlinedButton(
            onClick = { showCreate = true },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, extra.border),
        ) {
            Icon(Icons.Outlined.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Create Blank Company")
        }

        TextButton(
            onClick = { showImport = true },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Import Company JSON", color = PaperclipColors.LivenessBlue)
        }
    }

    if (showCreate) {
        CreateCompanyDialog(
            onDismiss = { showCreate = false },
            onConfirm = { n, d, p, b ->
                showCreate = false
                onCreateCompany(n, d, p, b)
            },
        )
    }

    if (showImport) {
        ImportJsonDialog(
            onDismiss = { showImport = false },
            onConfirm = { raw ->
                showImport = false
                onImportJson(raw)
            },
        )
    }
}

@Composable
private fun FeatureRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, contentDescription = null, tint = PaperclipColors.LivenessBlue, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun CreateCompanyDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, prefix: String, budgetDollars: Double) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var prefix by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("25") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Company") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Mission / description") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it.uppercase().take(5) }, label = { Text("Prefix") }, placeholder = { Text("PAP") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = budget, onValueChange = { budget = it }, label = { Text("Budget ($/mo)") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, description, prefix, budget.toDoubleOrNull() ?: 0.0) },
                enabled = name.isNotBlank(),
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ImportJsonDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var raw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Company JSON") },
        text = {
            OutlinedTextField(
                value = raw,
                onValueChange = { raw = it },
                label = { Text("Paste exported JSON bundle") },
                minLines = 5,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(raw) }, enabled = raw.isNotBlank()) { Text("Import") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
