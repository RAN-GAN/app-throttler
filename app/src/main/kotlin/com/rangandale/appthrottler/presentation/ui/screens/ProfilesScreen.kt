package com.rangandale.appthrottler.presentation.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rangandale.appthrottler.domain.model.BuiltInScenarios
import com.rangandale.appthrottler.domain.model.PresetProfiles
import com.rangandale.appthrottler.domain.model.Scenario
import com.rangandale.appthrottler.domain.model.ScenarioStep
import com.rangandale.appthrottler.domain.model.asStep
import com.rangandale.appthrottler.domain.model.ThrottleProfile
import com.rangandale.appthrottler.presentation.ui.formatLatency
import com.rangandale.appthrottler.presentation.ui.formatPacketLoss
import com.rangandale.appthrottler.presentation.ui.formatSpeedLimit
import com.rangandale.appthrottler.presentation.viewmodel.VpnControlViewModel

@Composable
fun ProfilesScreen(
    contentPadding: PaddingValues,
    viewModel: VpnControlViewModel,
    onStartVpn: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val startWith: (ThrottleProfile) -> Unit = { profile ->
        viewModel.loadProfile(profile)
        onStartVpn()
    }

    var scenarioEdit by remember { mutableStateOf<ScenarioEditRequest?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(text = "Profiles", style = MaterialTheme.typography.headlineLarge) }

        item { SectionHeader("Saved") }
        if (uiState.savedProfiles.isEmpty()) {
            item {
                Text(
                    text = "No saved profiles yet. Tune the sliders in Settings and tap \"Save as profile\".",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(uiState.savedProfiles, key = { it.id }) { profile ->
            SwipeToDelete(onDelete = { viewModel.deleteProfile(profile) }) {
                ProfileCard(
                    profile = profile,
                    isLoaded = uiState.profileName == profile.name,
                    onLoad = { viewModel.loadProfile(profile) },
                    onStart = { startWith(profile) },
                    onDelete = { viewModel.deleteProfile(profile) },
                )
            }
        }

        item { SectionHeader("Presets") }
        items(PresetProfiles.all, key = { "preset-${it.name}" }) { profile ->
            ProfileCard(
                profile = profile,
                isLoaded = uiState.profileName == profile.name,
                onLoad = { viewModel.loadProfile(profile) },
                onStart = { startWith(profile) },
                onDelete = null,
            )
        }

        item { SectionHeader("Scenarios") }
        item {
            Text(
                text = "A scenario steps through several network conditions while the VPN runs, " +
                    "then returns to your settings.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(uiState.customScenarios, key = { "scenario-${it.name}" }) { scenario ->
            ScenarioCard(
                scenario = scenario,
                canRun = uiState.isVpnRunning,
                isBuiltIn = false,
                onRun = { viewModel.runScenario(scenario) },
                onEdit = { scenarioEdit = ScenarioEditRequest(scenario, isBuiltIn = false) },
                onDelete = { viewModel.deleteScenario(scenario) },
            )
        }
        items(BuiltInScenarios.all, key = { "builtin-${it.name}" }) { scenario ->
            ScenarioCard(
                scenario = scenario,
                canRun = uiState.isVpnRunning,
                isBuiltIn = true,
                onRun = { viewModel.runScenario(scenario) },
                onEdit = { scenarioEdit = ScenarioEditRequest(scenario, isBuiltIn = true) },
                onDelete = null,
            )
        }
        item {
            OutlinedButton(onClick = { scenarioEdit = ScenarioEditRequest(initial = null, isBuiltIn = false) }) {
                Text("New scenario")
            }
        }
    }

    scenarioEdit?.let { request ->
        ScenarioEditor(
            initial = request.initial,
            isBuiltIn = request.isBuiltIn,
            profiles = uiState.savedProfiles + PresetProfiles.all,
            onDismiss = { scenarioEdit = null },
            onSave = { scenario ->
                scenarioEdit = null
                viewModel.saveScenario(scenario)
            },
        )
    }
}

private data class ScenarioEditRequest(val initial: Scenario?, val isBuiltIn: Boolean)

@Composable
private fun ScenarioCard(
    scenario: Scenario,
    canRun: Boolean,
    isBuiltIn: Boolean,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = scenario.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete ${scenario.name}")
                    }
                }
            }
            Text(text = scenario.steps.joinToString(" → ") { "${it.label} ${it.seconds} s" })
            val totalLabel = if (scenario.effectiveLoopCount > 1) {
                "${scenario.totalSeconds} s in total (${scenario.effectiveLoopCount}×)"
            } else {
                "${scenario.totalSeconds} s in total"
            }
            Text(
                text = totalLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onRun, enabled = canRun) { Text(if (canRun) "Run" else "Start the VPN to run") }
                OutlinedButton(onClick = onEdit) { Text(if (isBuiltIn) "Duplicate" else "Edit") }
            }
        }
    }
}

@Composable
private fun ScenarioEditor(
    initial: Scenario?,
    isBuiltIn: Boolean,
    profiles: List<ThrottleProfile>,
    onDismiss: () -> Unit,
    onSave: (Scenario) -> Unit,
) {
    var name by remember {
        mutableStateOf(
            when {
                initial == null -> ""
                isBuiltIn -> "${initial.name} (copy)"
                else -> initial.name
            },
        )
    }
    val steps = remember {
        mutableStateListOf<ScenarioStep>().apply {
            initial?.steps?.let(::addAll)
        }
    }
    var loopsText by remember { mutableStateOf((initial?.effectiveLoopCount ?: 1).toString()) }
    var selected by remember { mutableStateOf(profiles.first()) }
    var seconds by remember { mutableStateOf("30") }
    var menuOpen by remember { mutableStateOf(false) }

    val duration = seconds.toIntOrNull()?.takeIf { it in 1..3600 }
    val loopCount = loopsText.toIntOrNull()?.takeIf { it in 1..99 }
    val stepSeconds = steps.sumOf { it.seconds }
    val totalSeconds = stepSeconds * (loopCount ?: 1)
    val trimmedName = name.trim()
    val collidesWithBuiltIn = BuiltInScenarios.all.any { it.name.equals(trimmedName, ignoreCase = true) }
    val saveAsNew = isBuiltIn || (initial != null && trimmedName != initial.name)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    when {
                        initial == null -> "New scenario"
                        isBuiltIn -> "Duplicate scenario"
                        else -> "Edit scenario"
                    },
                )
                Text(
                    text = if ((loopCount ?: 1) > 1) "$stepSeconds s × $loopCount = $totalSeconds s total"
                    else "$totalSeconds s total",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        isError = collidesWithBuiltIn,
                        supportingText = if (collidesWithBuiltIn) {
                            { Text("Choose a new name") }
                        } else {
                            null
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = loopsText,
                        onValueChange = { loopsText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Loops") },
                        isError = loopCount == null,
                        singleLine = true,
                        modifier = Modifier.weight(0.42f),
                    )
                }
                steps.forEachIndexed { index, step ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${index + 1}. ${step.label} (${step.seconds} s)",
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                val moved = steps.removeAt(index)
                                steps.add(index - 1, moved)
                            },
                            enabled = index > 0,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move step ${index + 1} up")
                        }
                        IconButton(
                            onClick = {
                                val moved = steps.removeAt(index)
                                steps.add(index + 1, moved)
                            },
                            enabled = index < steps.lastIndex,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move step ${index + 1} down")
                        }
                        IconButton(
                            onClick = { steps.add(index + 1, step.copy()) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Duplicate step ${index + 1}")
                        }
                        IconButton(
                            onClick = { steps.removeAt(index) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove step ${index + 1}")
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(onClick = { menuOpen = true }) { Text(selected.name) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            profiles.forEach { profile ->
                                DropdownMenuItem(
                                    text = { Text(profile.name) },
                                    onClick = { selected = profile; menuOpen = false },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = seconds,
                        onValueChange = { seconds = it.filter(Char::isDigit).take(4) },
                        label = { Text("Seconds") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f),
                    )
                }
                OutlinedButton(onClick = { duration?.let { steps.add(selected.asStep(it)) } }, enabled = duration != null) {
                    Text("Add step")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(Scenario(trimmedName, steps.toList(), loopCount ?: 1)) },
                enabled = trimmedName.isNotEmpty() && !collidesWithBuiltIn && steps.isNotEmpty() && loopCount != null,
            ) { Text(if (saveAsNew) "Save as new" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) onDelete()
            value != SwipeToDismissBoxValue.Settled
        },
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                    Alignment.CenterStart
                } else {
                    Alignment.CenterEnd
                },
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
    ) {
        content()
    }
}

@Composable
private fun ProfileCard(
    profile: ThrottleProfile,
    isLoaded: Boolean,
    onLoad: () -> Unit,
    onStart: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete ${profile.name}")
                    }
                }
            }
            Text(text = "↓ ${formatSpeedLimit(profile.downloadSpeedKbps)} · ↑ ${formatSpeedLimit(profile.uploadSpeedKbps)}")
            Text(
                text = "${formatLatency(profile.latencyMs, profile.jitterMs)} latency · " +
                    "${formatPacketLoss(profile.packetLossPercent)} loss",
            )
            if (!profile.isPreset) {
                Text(
                    text = if (profile.selectedAppPackages.isEmpty()) {
                        "Keeps the currently selected apps"
                    } else {
                        "${profile.selectedAppPackages.size} app(s)"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.padding(top = 8.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onLoad, enabled = !isLoaded) { Text(if (isLoaded) "Loaded" else "Load") }
                Button(onClick = onStart) { Text("Start") }
            }
        }
    }
}
