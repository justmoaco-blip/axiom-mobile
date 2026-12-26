@file:Suppress("FunctionNaming")

package com.danielealbano.androidremotecontrolmcp.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielealbano.androidremotecontrolmcp.services.vault.VaultFillRecord
import com.danielealbano.androidremotecontrolmcp.services.vault.VaultSlot
import com.danielealbano.androidremotecontrolmcp.services.vault.VoiceLanguage
import com.danielealbano.androidremotecontrolmcp.ui.chat.VoiceDraftFormat
import com.danielealbano.androidremotecontrolmcp.ui.viewmodels.AssistViewModel
import com.danielealbano.androidremotecontrolmcp.ui.viewmodels.VaultViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shows what is kept and lets it be fixed by hand. Adding and updating happen by talking to the
 * assistant (the app's single voice input); typing is the fallback for what must not be said aloud.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VaultViewModel = hiltViewModel(),
    assistViewModel: AssistViewModel = hiltViewModel(),
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val language by assistViewModel.voiceLanguage.collectAsStateWithLifecycle()

    SecureWindow()

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Private vault") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = { ManualEntryMenu(onManualAdd = viewModel::startNew) },
            windowInsets = WindowInsets(0),
        )
        VaultList(viewModel = viewModel, language = language, modifier = Modifier.weight(1f))
    }

    form?.let { current ->
        VaultEditDialog(
            form = current,
            onChange = viewModel::updateForm,
            onSave = viewModel::save,
            onDismiss = viewModel::dismissForm,
        )
    }
}

@Composable
private fun ManualEntryMenu(onManualAdd: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "More")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Enter manually (recommended for passwords)") },
                onClick = {
                    open = false
                    onManualAdd()
                },
            )
        }
    }
}

@Composable
private fun VaultList(
    viewModel: VaultViewModel,
    language: VoiceLanguage,
    modifier: Modifier = Modifier,
) {
    val slots by viewModel.slots.collectAsStateWithLifecycle()
    val log by viewModel.fillLog.collectAsStateWithLifecycle()
    val loadError by viewModel.loadError.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SayItHint(language) }
        item { PrivacyNote(loadError, onReset = viewModel::resetVault) }
        item {
            Text(
                if (slots.isEmpty()) "No entries yet." else "Saved (tap an item to edit it manually)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        items(slots, key = { it.id }) { slot ->
            SlotCard(slot = slot, onEdit = { viewModel.startEdit(slot.id) }, onDelete = { viewModel.delete(slot.id) })
        }
        if (log.isNotEmpty()) {
            item { Text("Recent autofill history", style = MaterialTheme.typography.titleMedium) }
            items(log.take(LOG_ROWS), key = { "${it.timestamp}-${it.slotId}-${it.packageName}" }) {
                LogRow(it, slots)
            }
        }
        item { Row(Modifier.padding(bottom = 24.dp)) {} }
    }
}

private const val LOG_ROWS = 20

/** Where adding happens now: the one voice input, with sentences that work in the chosen language. */
@Composable
private fun SayItHint(language: VoiceLanguage) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tell the assistant what to save", style = MaterialTheme.typography.titleLarge)
            Text("On the Chat page, press and hold the microphone or long-press the power button, then say:", style = MaterialTheme.typography.bodyMedium)
            VoiceDraftFormat.examples(language).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(
                "Your phone will ask you to confirm first. These details are not sent to the AI.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun PrivacyNote(
    loadError: String?,
    onReset: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "Stored encrypted on this phone only. The assistant can see the label, but the phone fills the actual value directly into the input field.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        loadError?.let { ResetRow(it, onReset) }
    }
}

@Composable
private fun ResetRow(
    error: String,
    onReset: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    Text(
        "$error. A backup may have been restored or the file may be damaged. The encryption key is not on this phone, so the contents cannot be recovered.",
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
    TextButton(onClick = { confirm = true }) { Text("Clear vault and start over") }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Clear the vault?") },
            text = { Text("All saved entries will be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    onReset()
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

/** One saved entry: tap to fix it by hand; delete lives in the ⋮ menu. */
@Composable
private fun SlotCard(
    slot: VaultSlot,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    Card(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(slot.label, style = MaterialTheme.typography.titleMedium)
                Text(slotSummary(slot), style = MaterialTheme.typography.bodySmall)
            }
            SlotMenu(slot.label, onEdit = onEdit, onDelete = { confirmDelete = true })
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete “${slot.label}”?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private fun slotSummary(slot: VaultSlot): String =
    buildString {
        append(slot.category.label)
        if (slot.sensitive) append(" · Ask before each autofill")
        if (slot.allowedPackages.isNotEmpty()) append(" · Limited to ${slot.allowedPackages.size} apps")
    }

@Composable
private fun SlotMenu(
    label: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "More actions for “$label”")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Edit manually") },
                onClick = {
                    open = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text("Delete") },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun LogRow(
    record: VaultFillRecord,
    slots: List<VaultSlot>,
) {
    val label = slots.firstOrNull { it.id == record.slotId }?.label ?: record.slotId
    val time =
        remember(record.timestamp) {
            SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(record.timestamp))
        }
    Text(
        "$time  $label → ${record.packageName}  ${record.outcome}",
        style = MaterialTheme.typography.bodySmall,
    )
}
