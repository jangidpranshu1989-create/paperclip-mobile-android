package ing.paperclip.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ing.paperclip.mobile.core.engine.formatCents
import ing.paperclip.mobile.core.engine.formatCentsExact
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors

@Composable
fun PaperclipCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val extra = LocalPaperclipColors.current
    val shape = RoundedCornerShape(14.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extra.border),
        ) {
            Column(modifier = Modifier.padding(14.dp), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extra.border),
        ) {
            Column(modifier = Modifier.padding(14.dp), content = content)
        }
    }
}

@Composable
fun statusColor(status: IssueStatus): Color = when (status) {
    IssueStatus.BACKLOG, IssueStatus.CANCELLED -> LocalPaperclipColors.current.muted
    IssueStatus.TODO -> PaperclipColors.Warning
    IssueStatus.IN_PROGRESS -> PaperclipColors.LivenessBlue
    IssueStatus.IN_REVIEW -> PaperclipColors.ReviewViolet
    IssueStatus.DONE -> PaperclipColors.Success
    IssueStatus.BLOCKED -> PaperclipColors.Destructive
}

@Composable
fun agentStatusColor(status: String): Color = when (runCatching { AgentStatus.valueOf(status) }.getOrDefault(AgentStatus.IDLE)) {
    AgentStatus.RUNNING -> PaperclipColors.LivenessBlue
    AgentStatus.ACTIVE, AgentStatus.IDLE -> PaperclipColors.Success
    AgentStatus.PAUSED, AgentStatus.PENDING_APPROVAL -> PaperclipColors.Warning
    AgentStatus.ERROR, AgentStatus.TERMINATED -> PaperclipColors.Destructive
}

@Composable
fun priorityColor(priority: IssuePriority): Color = when (priority) {
    IssuePriority.CRITICAL -> PaperclipColors.Destructive
    IssuePriority.HIGH -> PaperclipColors.HighOrange
    IssuePriority.MEDIUM -> PaperclipColors.Warning
    IssuePriority.LOW -> LocalPaperclipColors.current.muted
}

@Composable
fun SemanticChip(text: String, color: Color, icon: ImageVector? = null) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
        }
        Text(text, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
fun IssueIdentifierBadge(identifier: String) {
    val extra = LocalPaperclipColors.current
    Text(
        text = identifier,
        color = extra.muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
fun AgentAvatar(name: String, role: String, status: String, sizeDp: Int = 38) {
    val dotColor = agentStatusColor(status)
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"
    val roleColor = when (AgentRole.fromCode(role)) {
        AgentRole.CEO, AgentRole.CTO -> PaperclipColors.LivenessBlue
        AgentRole.ENGINEER, AgentRole.DEVOPS -> PaperclipColors.Success
        AgentRole.QA, AgentRole.SECURITY -> PaperclipColors.ReviewViolet
        AgentRole.CMO, AgentRole.DESIGNER -> PaperclipColors.HighOrange
        else -> PaperclipColors.Warning
    }
    Box(modifier = Modifier.size(sizeDp.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(roleColor.copy(alpha = 0.2f))
                .border(1.dp, roleColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(initial, color = roleColor, fontWeight = FontWeight.Bold, fontSize = (sizeDp * 0.42).sp)
        }
        Box(
            modifier = Modifier
                .size(11.dp)
                .align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(2.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
    }
}

@Composable
fun BudgetBar(
    label: String,
    spentCents: Double,
    limitCents: Long,
    pauseReason: String? = null,
    modifier: Modifier = Modifier,
) {
    val extra = LocalPaperclipColors.current
    val pct = if (limitCents > 0L) (spentCents / limitCents.toDouble()).coerceIn(0.0, 1.0).toFloat() else 0f
    val barColor = when {
        pauseReason == "budget" || pct >= 1f -> PaperclipColors.Destructive
        pct >= 0.8f -> PaperclipColors.Warning
        else -> PaperclipColors.LivenessBlue
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (limitCents > 0L) "${formatCentsExact(spentCents)} / ${formatCents(limitCents)}" else "${formatCentsExact(spentCents)} (no cap)",
                style = MaterialTheme.typography.labelMedium,
                color = barColor,
                fontFamily = FontFamily.Monospace,
            )
        }
        LinearProgressIndicator(
            progress = { if (limitCents > 0L) pct else 0f },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = barColor,
            trackColor = extra.elevated,
        )
    }
}

@Composable
fun MetricTile(label: String, value: String, accent: Color, icon: ImageVector, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val extra = LocalPaperclipColors.current
    PaperclipCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = extra.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun SectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                Text(actionLabel, color = PaperclipColors.LivenessBlue, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun EmptyPlaceholder(icon: ImageVector, title: String, subtitle: String, ctaLabel: String? = null, onCta: (() -> Unit)? = null) {
    val extra = LocalPaperclipColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(extra.elevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = extra.muted, modifier = Modifier.size(28.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = extra.muted)
        if (ctaLabel != null && onCta != null) {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onCta,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(ctaLabel)
            }
        }
    }
}

fun relativeTime(epochMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - epochMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "just now"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86400 -> "${diffSec / 3600}h ago"
        else -> "${diffSec / 86400}d ago"
    }
}

fun adapterShortLabel(code: String): String = when (AdapterType.fromCode(code)) {
    AdapterType.LOCAL_SCRIPTED -> "Offline"
    AdapterType.OPENAI_COMPATIBLE -> "OpenAI/Compat"
    AdapterType.ANTHROPIC -> "Claude"
    AdapterType.GEMINI -> "Gemini"
    AdapterType.HTTP_WEBHOOK -> "HTTP"
}
