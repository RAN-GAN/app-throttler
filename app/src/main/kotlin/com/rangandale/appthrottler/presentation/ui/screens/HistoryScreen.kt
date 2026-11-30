package com.rangandale.appthrottler.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rangandale.appthrottler.data.repository.HostChangeStatus
import com.rangandale.appthrottler.data.repository.SessionComparison
import com.rangandale.appthrottler.domain.model.SessionSummary
import com.rangandale.appthrottler.presentation.ui.formatBytes
import com.rangandale.appthrottler.presentation.ui.formatDuration
import com.rangandale.appthrottler.presentation.ui.formatSessionTimestamp
import com.rangandale.appthrottler.presentation.ui.formatSignedBytes
import com.rangandale.appthrottler.presentation.ui.formatSignedCount
import com.rangandale.appthrottler.presentation.ui.formatSignedDuration
import com.rangandale.appthrottler.presentation.viewmodel.HistoryViewModel

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
) {
    val uiState by viewModel.uiState.collectAsState()
    var inspectedSession by remember { mutableStateOf<SessionSummary?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val statusText = when (uiState.selectedIds.size) {
                0 -> "Select two sessions to compare"
                1 -> "Select one more session to compare"
                else -> "Comparing 2 sessions"
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
                if (uiState.selectedIds.isNotEmpty()) {
                    TextButton(onClick = viewModel::clearSelection) {
                        Text("Clear selection")
                    }
                }
                if (uiState.sessions.isNotEmpty()) {
                    TextButton(onClick = viewModel::clearHistory) {
                        Text("Clear all")
                    }
                }
            }
        }

        if (uiState.sessions.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No recorded sessions yet.\nStart and stop the VPN to save a session summary.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                uiState.comparison?.let { comparison ->
                    item(key = "comparison_card") {
                        ComparisonDeltaCard(comparison = comparison)
                    }
                }

                items(uiState.sessions, key = { it.id }) { session ->
                    val isSelected = session.id in uiState.selectedIds
                    SessionSummaryRow(
                        session = session,
                        isSelected = isSelected,
                        onToggleSelect = { viewModel.toggleSelection(session.id) },
                        onInspect = { inspectedSession = session },
                        onDelete = { viewModel.deleteSession(session.id) },
                    )
                }
            }
        }
    }

    inspectedSession?.let { session ->
        SessionDetailDialog(
            session = session,
            onDismiss = { inspectedSession = null },
        )
    }
}

@Composable
private fun ComparisonDeltaCard(comparison: SessionComparison) {
    val baseline = comparison.baseline
    val current = comparison.current

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Run Comparison (A → B)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "A: ${baseline.profileName.ifBlank { "Custom" }} (${formatSessionTimestamp(baseline.startTimeMs)})\n" +
                    "B: ${current.profileName.ifBlank { "Custom" }} (${formatSessionTimestamp(current.startTimeMs)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            DeltaHeaderRow()
            DeltaMetricRow(
                label = "Duration",
                a = formatDuration(baseline.durationMs),
                b = formatDuration(current.durationMs),
                delta = formatSignedDuration(comparison.durationDeltaMs),
            )
            DeltaMetricRow(
                label = "Download",
                a = formatBytes(baseline.bytesDown),
                b = formatBytes(current.bytesDown),
                delta = formatSignedBytes(comparison.bytesDownDelta),
            )
            DeltaMetricRow(
                label = "Upload",
                a = formatBytes(baseline.bytesUp),
                b = formatBytes(current.bytesUp),
                delta = formatSignedBytes(comparison.bytesUpDelta),
            )
            DeltaMetricRow(
                label = "Total",
                a = formatBytes(baseline.totalBytes),
                b = formatBytes(current.totalBytes),
                delta = formatSignedBytes(comparison.totalBytesDelta),
            )
            DeltaMetricRow(
                label = "Blocked",
                a = baseline.blockedAttempts.toString(),
                b = current.blockedAttempts.toString(),
                delta = formatSignedCount(comparison.blockedDelta),
            )
            DeltaMetricRow(
                label = "Errors",
                a = baseline.errorCount.toString(),
                b = current.errorCount.toString(),
                delta = formatSignedCount(comparison.errorDelta),
            )

            if (comparison.hostChanges.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                Text(
                    text = "Top-host changes",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                comparison.hostChanges.take(10).forEach { hostDelta ->
                    val statusTag = when (hostDelta.status) {
                        HostChangeStatus.NEW -> "NEW"
                        HostChangeStatus.REMOVED -> "REMOVED"
                        HostChangeStatus.CHANGED -> formatSignedBytes(hostDelta.bytesDelta)
                        HostChangeStatus.UNCHANGED -> "0 B"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = hostDelta.host,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        Text(
                            text = "${formatBytes(hostDelta.baselineBytes)} → ${formatBytes(hostDelta.currentBytes)} ($statusTag)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeltaHeaderRow() {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text("Metric", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
        Text("Run A", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("Run B", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("Delta", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun DeltaMetricRow(label: String, a: String, b: String, delta: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.1f))
        Text(a, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(b, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(delta, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SessionSummaryRow(
    session: SessionSummary,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onInspect: () -> Unit,
    onDelete: () -> Unit,
) {
    val border = if (isSelected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        CardDefaults.outlinedCardBorder()
    }
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect),
        border = border,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "${session.profileName.ifBlank { "Custom" }} • ${formatSessionTimestamp(session.startTimeMs)}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatDuration(session.durationMs)} · ↓ ${formatBytes(session.bytesDown)} · ↑ ${formatBytes(session.bytesUp)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${session.blockedAttempts} blocked · ${session.errorCount} errors · ${session.topHosts.size} hosts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete session")
            }
        }
    }
}

@Composable
private fun SessionDetailDialog(
    session: SessionSummary,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = session.profileName.ifBlank { "Custom" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${formatSessionTimestamp(session.startTimeMs)} (${formatDuration(session.durationMs)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "↓ ${formatBytes(session.bytesDown)} · ↑ ${formatBytes(session.bytesUp)} · ${session.blockedAttempts} blocked · ${session.errorCount} errors",
                    style = MaterialTheme.typography.bodySmall,
                )

                if (session.appTotals.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Per-app totals", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    session.appTotals.forEach { app ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Text(
                                text = "↓ ${formatBytes(app.bytesDown)} · ↑ ${formatBytes(app.bytesUp)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (session.topHosts.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Top hosts", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    session.topHosts.forEach { host ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = host.host,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Text(
                                text = formatBytes(host.totalBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}
