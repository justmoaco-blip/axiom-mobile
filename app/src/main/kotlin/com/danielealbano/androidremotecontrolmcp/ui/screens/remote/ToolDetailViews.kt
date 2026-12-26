@file:Suppress("FunctionNaming")

package com.danielealbano.androidremotecontrolmcp.ui.screens.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.danielealbano.androidremotecontrolmcp.services.remote.paseo.ToolCallDetail

@Composable
fun ToolDetailView(
    detail: ToolCallDetail,
    modifier: Modifier = Modifier,
) {
    SelectionContainer(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small,
                ).padding(12.dp)
                .verticalScroll(rememberScrollState()),
    ) {
        Column {
            when (detail) {
                is ToolCallDetail.Shell -> ShellDetailContent(detail)
                is ToolCallDetail.Read -> ReadDetailContent(detail)
                is ToolCallDetail.Edit -> EditDetailContent(detail)
                is ToolCallDetail.Write -> WriteDetailContent(detail)
                is ToolCallDetail.Search -> SearchDetailContent(detail)
                is ToolCallDetail.Fetch -> FetchDetailContent(detail)
                is ToolCallDetail.SubAgent -> SubAgentDetailContent(detail)
                else -> GenericDetailContent(detail)
            }
        }
    }
}

@Composable
private fun ShellDetailContent(detail: ToolCallDetail.Shell) {
    DetailRow("Command: ", detail.command)
    if (!detail.cwd.isNullOrEmpty()) DetailRow("Directory: ", detail.cwd)
    if (!detail.output.isNullOrEmpty()) DetailRow("Output: ", detail.output)
    if (detail.exitCode != null) DetailRow("Exit code: ", detail.exitCode.toString())
}

@Composable
private fun ReadDetailContent(detail: ToolCallDetail.Read) {
    DetailRow("Path: ", detail.filePath)
    if (!detail.content.isNullOrEmpty()) DetailRow("Content: ", detail.content)
}

@Composable
private fun EditDetailContent(detail: ToolCallDetail.Edit) {
    DetailRow("Path: ", detail.filePath)
    if (!detail.oldString.isNullOrEmpty()) DetailRow("Original: ", detail.oldString)
    if (!detail.newString.isNullOrEmpty()) DetailRow("Replacement: ", detail.newString)
    if (!detail.unifiedDiff.isNullOrEmpty()) DetailRow("diff：", detail.unifiedDiff)
}

@Composable
private fun WriteDetailContent(detail: ToolCallDetail.Write) {
    DetailRow("Path: ", detail.filePath)
    if (!detail.content.isNullOrEmpty()) DetailRow("Content: ", detail.content)
}

@Composable
private fun SearchDetailContent(detail: ToolCallDetail.Search) {
    DetailRow("Query: ", detail.query)
    if (!detail.content.isNullOrEmpty()) DetailRow("Result: ", detail.content)
    if (detail.numMatches != null) DetailRow("Matches: ", detail.numMatches.toString())
}

@Composable
private fun FetchDetailContent(detail: ToolCallDetail.Fetch) {
    DetailRow("URL：", detail.url)
    if (!detail.result.isNullOrEmpty()) DetailRow("Result: ", detail.result)
    if (detail.code != null) DetailRow("Status code: ", detail.code.toString())
}

@Composable
private fun SubAgentDetailContent(detail: ToolCallDetail.SubAgent) {
    if (!detail.subAgentType.isNullOrEmpty()) DetailRow("Type: ", detail.subAgentType)
    if (!detail.log.isNullOrEmpty()) DetailRow("Log: ", detail.log)
}

@Composable
private fun GenericDetailContent(detail: ToolCallDetail) {
    Text(
        text = detail.summary,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
    )
}

@Composable
fun DetailRow(
    label: String,
    value: String,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}
