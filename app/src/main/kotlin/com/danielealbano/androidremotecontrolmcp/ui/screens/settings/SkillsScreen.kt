@file:Suppress("FunctionNaming")

package com.danielealbano.androidremotecontrolmcp.ui.screens.settings

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielealbano.androidremotecontrolmcp.R
import com.danielealbano.androidremotecontrolmcp.services.skill.RecorderState
import com.danielealbano.androidremotecontrolmcp.services.skill.Skill
import com.danielealbano.androidremotecontrolmcp.services.skill.SkillRunResult
import com.danielealbano.androidremotecontrolmcp.services.skill.SkillRunStatus
import com.danielealbano.androidremotecontrolmcp.services.skill.SkillSource
import com.danielealbano.androidremotecontrolmcp.ui.viewmodels.SkillsViewModel

/** Settings → Skills. Shows the editor while a recording (or an opened skill) waits to be saved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SkillsViewModel = hiltViewModel(),
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val current = draft
    if (current != null) {
        SkillEditor(draft = current, viewModel = viewModel, modifier = modifier)
        return
    }
    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings_skills_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.settings_back),
                    )
                }
            },
            windowInsets = WindowInsets(0),
        )
        SkillList(viewModel)
    }
}

@Composable
private fun SkillList(viewModel: SkillsViewModel) {
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val running by viewModel.running.collectAsStateWithLifecycle()
    val last by viewModel.lastResult.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { RecordCard(viewModel) }
        item { RunStatus(running, last, onStop = viewModel::stop) }
        items(skills, key = { it.name }) { skill ->
            SkillRow(
                skill = skill,
                busy = running != null,
                onRun = { viewModel.run(skill.name) },
                onEdit = { viewModel.edit(skill) },
                onDelete = { confirmDelete = skill.name },
            )
        }
        if (skills.isEmpty()) {
            item {
                Text(
                    "No skills yet. You can record a task yourself, or the AI can automatically save a successful task as a reusable skill for next time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    confirmDelete?.let { name ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete skill") },
            text = { Text("Delete “$name”?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(name)
                    confirmDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RecordCard(viewModel: SkillsViewModel) {
    val context = LocalContext.current
    val state by viewModel.recorderState.collectAsStateWithLifecycle()
    var refused by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Record a new skill", style = MaterialTheme.typography.titleMedium)
            Text(
                "After tapping “Start recording”, you will return to the home screen. Perform the task as usual, then tap “Done” at the top of the screen and give the skill a name." +
                    "Next time, say the skill's name to run it automatically. Replays will never tap payment or order-submission controls for you.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (state is RecorderState.Recording) {
                Text("Recording…", color = MaterialTheme.colorScheme.primary)
            } else {
                Button(onClick = {
                    refused = !viewModel.startRecording()
                    if (!refused) {
                        context.startActivity(
                            Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_HOME)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }) { Text("Start recording") }
            }
            if (refused) {
                Text("Enable this app's Accessibility service in Android settings first.", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun RunStatus(
    running: String?,
    last: SkillRunResult?,
    onStop: () -> Unit,
) {
    val text =
        when {
            running != null -> "Running “$running”…"
            last == null -> return
            last.status == SkillRunStatus.DONE -> "“${last.skillName}” completed"
            last.status == SkillRunStatus.HANDED_OVER -> "“${last.skillName}” handed over at step ${last.stoppedAt}: ${last.message}"
            last.status == SkillRunStatus.STOPPED -> "“${last.skillName}” stopped by you."
            else -> "“${last.skillName}” did not finish (step ${last.stoppedAt ?: "-"}): ${last.message}"
        }
    val failed = running == null && last?.status == SkillRunStatus.FAILED
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        if (running != null) TextButton(onClick = onStop) { Text("Stop task") }
    }
}

@Composable
private fun SkillRow(
    skill: Skill,
    busy: Boolean,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(skill.name, style = MaterialTheme.typography.titleMedium)
            val origin = if (skill.source == SkillSource.RECORDED) "Recorded" else "Auto-saved"
            val params = skill.params.joinToString("、") { "${it.name}=${it.defaultValue}" }
            Text(
                buildString {
                    append("${skill.steps.size} steps · $origin · run ${skill.runCount} times")
                    if (params.isNotEmpty()) append("\nParameters: $params")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRun, enabled = !busy) { Text("Run") }
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onDelete) { Text("Delete") }
            }
        }
    }
}
