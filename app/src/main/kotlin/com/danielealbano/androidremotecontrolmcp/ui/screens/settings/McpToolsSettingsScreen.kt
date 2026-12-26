@file:Suppress("FunctionNaming", "LongMethod")

package com.danielealbano.androidremotecontrolmcp.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielealbano.androidremotecontrolmcp.R
import com.danielealbano.androidremotecontrolmcp.data.model.ServerStatus
import com.danielealbano.androidremotecontrolmcp.ui.viewmodels.MainViewModel

private data class ParamEntry(
    val paramName: String,
    val displayName: String,
)

private data class ToolEntry(
    val toolName: String,
    val displayName: String,
    val params: List<ParamEntry> = emptyList(),
)

private data class ToolCategory(
    val header: String,
    val tools: List<ToolEntry>,
)

private val ALL_TOOL_CATEGORIES: List<ToolCategory> =
    listOf(
        ToolCategory(
            "Screen",
            listOf(
                ToolEntry(
                    "get_screen_state",
                    "Read screen content",
                    listOf(ParamEntry("include_screenshot", "Include screenshot")),
                ),
            ),
        ),
        ToolCategory(
            "System",
            listOf(
                ToolEntry("press_back", "Press Back"),
                ToolEntry("press_home", "Press Home"),
                ToolEntry("press_recents", "Open recent apps"),
                ToolEntry("open_notifications", "Open notification shade"),
                ToolEntry("open_quick_settings", "Open quick settings"),
                ToolEntry("dismiss_keyboard", "Dismiss keyboard"),
                ToolEntry("get_device_logs", "Read device logs"),
            ),
        ),
        ToolCategory(
            "Touch",
            listOf(
                ToolEntry("tap", "Tap"),
                ToolEntry("tap_text", "Tap text on screen"),
                ToolEntry("long_press", "Long press"),
                ToolEntry("double_tap", "Double tap"),
                ToolEntry("swipe", "Swipe"),
                ToolEntry("scroll", "Scroll"),
            ),
        ),
        ToolCategory(
            "Gestures",
            listOf(
                ToolEntry("pinch", "Pinch to zoom"),
                ToolEntry("custom_gesture", "Custom gesture"),
            ),
        ),
        ToolCategory(
            "UI element actions",
            listOf(
                ToolEntry("find_nodes", "Find elements"),
                ToolEntry("click_node", "Click element"),
                ToolEntry("long_click_node", "Long-press element"),
                ToolEntry("tap_node", "Tap element"),
                ToolEntry("scroll_to_node", "Scroll to element"),
            ),
        ),
        ToolCategory(
            "Text input",
            listOf(
                ToolEntry("type_append_text", "Append text"),
                ToolEntry("type_insert_text", "Insert text"),
                ToolEntry("type_replace_text", "Replace text"),
                ToolEntry("type_clear_text", "Clear text"),
                ToolEntry("press_key", "Press key"),
            ),
        ),
        ToolCategory(
            "Tools",
            listOf(
                ToolEntry("get_clipboard", "Read clipboard"),
                ToolEntry("set_clipboard", "Write clipboard"),
                ToolEntry("wait_for_node", "Wait for element"),
                ToolEntry("wait_for_idle", "Wait for UI to become idle"),
                ToolEntry("get_node_details", "Read element details"),
            ),
        ),
        ToolCategory(
            "File operations",
            listOf(
                ToolEntry("list_storage_locations", "List storage locations"),
                ToolEntry("list_files", "List files"),
                ToolEntry("read_file", "Read file"),
                ToolEntry("write_file", "Write file"),
                ToolEntry("append_file", "Append to file"),
                ToolEntry("file_replace", "Replace file contents"),
                ToolEntry("download_from_url", "Download from URL"),
                ToolEntry("delete_file", "Delete file"),
            ),
        ),
        ToolCategory(
            "App management",
            listOf(
                ToolEntry("open_app", "Open app"),
                ToolEntry("list_apps", "List apps"),
                ToolEntry("close_app", "Close app"),
            ),
        ),
        ToolCategory(
            "Camera",
            listOf(
                ToolEntry("list_cameras", "List cameras"),
                ToolEntry("list_camera_photo_resolutions", "List photo resolutions"),
                ToolEntry("list_camera_video_resolutions", "List video resolutions"),
                ToolEntry("take_camera_photo", "Take photo"),
                ToolEntry("save_camera_photo", "Take and save photo"),
                ToolEntry(
                    "save_camera_video",
                    "Record and save video",
                    listOf(ParamEntry("audio", "Record audio too")),
                ),
            ),
        ),
        ToolCategory(
            "Intent",
            listOf(
                ToolEntry("send_intent", "Send intent"),
                ToolEntry("open_uri", "Open link"),
            ),
        ),
        ToolCategory(
            "Notifications",
            listOf(
                ToolEntry("notification_list", "List notifications"),
                ToolEntry("notification_open", "Open notification"),
                ToolEntry("notification_dismiss", "Dismiss notification"),
                ToolEntry("notification_snooze", "Snooze notification"),
                ToolEntry("notification_action", "Tap notification action"),
                ToolEntry("notification_reply", "Reply to notification"),
            ),
        ),
        ToolCategory(
            "Location",
            listOf(
                ToolEntry(
                    "get_location",
                    "Read location",
                    listOf(ParamEntry("fresh_fix", "Allow a fresh GPS fix")),
                ),
            ),
        ),
        ToolCategory(
            "Shadow display",
            listOf(
                ToolEntry("shadow_open_app", "Open app on shadow display"),
                ToolEntry("shadow_status", "Shadow display status"),
                ToolEntry("shadow_resize", "Resize shadow display"),
                ToolEntry("shadow_hand_over", "Hand over to phone display"),
                ToolEntry("shadow_close", "Close shadow display"),
                ToolEntry("set_target_display", "Select target display"),
            ),
        ),
        ToolCategory(
            "Private vault",
            listOf(
                ToolEntry("vault_list_slots", "List vault entries"),
                ToolEntry("vault_fill", "Fill from vault"),
                ToolEntry("system_autofill", "Use system password manager"),
            ),
        ),
        ToolCategory(
            "Skills",
            listOf(
                ToolEntry("skill_list", "List skills"),
                ToolEntry("skill_get", "View skill steps"),
                ToolEntry("skill_run", "Run skill"),
                ToolEntry("skill_save", "Save skill"),
                ToolEntry("skill_delete", "Delete skill"),
                ToolEntry("task_begin", "Begin task (record steps)"),
                ToolEntry("task_end", "End task (save as a skill if successful)"),
                ToolEntry("task_status", "View current task"),
                ToolEntry("task_goto", "Return to a place visited in the task"),
            ),
        ),
        ToolCategory(
            "Sharing",
            listOf(
                ToolEntry("get_shared_content", "Read shared content"),
                ToolEntry("share_file_via_web", "Share file through web"),
            ),
        ),
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McpToolsSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MainViewModel = hiltViewModel(),
) {
    val serverStatus by viewModel.serverStatus.collectAsStateWithLifecycle()
    val perms by viewModel.toolPermissionsConfig.collectAsStateWithLifecycle()
    val isEnabled = serverStatus !is ServerStatus.Running && serverStatus !is ServerStatus.Starting

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings_mcp_tools_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
            },
            windowInsets = WindowInsets(0),
        )
        LazyColumn(modifier = Modifier.weight(1f)) {
            item {
                Text(
                    text = "Changes take effect after the service restarts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            ALL_TOOL_CATEGORIES.forEach { category ->
                item(key = "header_${category.header}") {
                    Text(
                        text = category.header,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(category.tools, key = { it.toolName }) { tool ->
                    val toolEnabled = perms.isToolEnabled(tool.toolName)
                    ListItem(
                        headlineContent = { Text(tool.displayName) },
                        trailingContent = {
                            Switch(
                                checked = toolEnabled,
                                onCheckedChange = { viewModel.updateToolEnabled(tool.toolName, it) },
                                enabled = isEnabled,
                            )
                        },
                    )
                    if (toolEnabled) {
                        tool.params.forEach { param ->
                            ListItem(
                                headlineContent = { Text(param.displayName) },
                                modifier = Modifier.padding(start = 32.dp),
                                trailingContent = {
                                    Switch(
                                        checked = perms.isParamEnabled(tool.toolName, param.paramName),
                                        onCheckedChange = {
                                            viewModel.updateParamEnabled(tool.toolName, param.paramName, it)
                                        },
                                        enabled = isEnabled,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
