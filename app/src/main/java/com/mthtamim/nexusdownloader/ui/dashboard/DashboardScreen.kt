package com.mthtamim.nexusdownloader.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mthtamim.nexusdownloader.core.data.DownloadTask
import com.mthtamim.nexusdownloader.core.model.DownloadEngine
import com.mthtamim.nexusdownloader.core.model.DownloadStatus

/**
 * Dashboard (Phase 2 prototype).
 *
 * Shows only real state: the URL analysis result, the formats yt-dlp
 * actually returned, and Room tasks with real progress. Nothing here
 * is faked — an empty list means no downloads, and progress is blank
 * until an engine reports it.
 */
@Composable
fun DashboardScreen(viewModel: DashboardViewModel = hiltViewModel()) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()

    // Phone test 29 Nov 2026: with targetSdk 36 edge-to-edge is enforced,
    // so without this the title draws under the status bar (clipped).
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(16.dp),
    ) {
        Text(
            text = "NEXUS Downloader",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Phase 2 prototype — yt-dlp • aria2c • native HTTP",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = viewModel.url,
            onValueChange = viewModel::onUrlChange,
            label = { Text("Paste a video or file URL…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (engine in listOf(DownloadEngine.YT_DLP, DownloadEngine.ARIA2, DownloadEngine.NATIVE_HTTP)) {
                FilterChip(
                    selected = viewModel.selectedEngine == engine,
                    onClick = { viewModel.onEngineChange(engine) },
                    label = { Text(engine.name) },
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = viewModel::analyze,
                enabled = viewModel.url.isNotBlank() && !viewModel.isAnalyzing,
            ) {
                Text("Analyze")
            }
            Button(
                onClick = viewModel::download,
                enabled = viewModel.analyzeResult != null && !viewModel.isAnalyzing,
            ) {
                Text("Download")
            }
            if (viewModel.isAnalyzing) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterVertically))
            }
        }

        viewModel.analyzeError?.let { error ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = error, color = MaterialTheme.colorScheme.error)
        }

        viewModel.analyzeResult?.let { info ->
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = info.title, style = MaterialTheme.typography.titleMedium)
            if (info.isPlaylist) {
                Text(
                    text = "Playlist — ${info.playlistEntryUrls.size} entries",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                for (format in info.formats) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        RadioButton(
                            selected = viewModel.selectedFormatId == format.formatId,
                            onClick = { viewModel.onFormatChange(format.formatId) },
                        )
                        Text(text = format.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(text = "Downloads", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        if (tasks.isEmpty()) {
            Text(
                text = "No downloads yet. Paste a URL above to start.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tasks, key = { it.id }) { task ->
                    TaskRow(task = task, onCancel = { viewModel.cancelTask(task.id) })
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = viewModel.diagnostics,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TaskRow(task: DownloadTask, onCancel: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = task.filename,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = task.status.name,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (task.progress / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatProgress(task),
                style = MaterialTheme.typography.bodySmall,
            )
            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.QUEUED) {
                OutlinedButton(onClick = onCancel) { Text("Cancel") }
            }
        }
        task.errorCode?.let { error ->
            Text(text = error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

private fun formatProgress(task: DownloadTask): String {
    val downloaded = formatBytes(task.downloadedBytes)
    val total = if (task.fileSize > 0) formatBytes(task.fileSize) else "?"
    val speed = if (task.speed > 0) " • ${formatBytes(task.speed)}/s" else ""
    return "$downloaded / $total (${task.progress.toInt()}%)$speed"
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KiB".format(bytes / 1024.0)
    bytes < 1024 * 1024 * 1024 -> "%.1f MiB".format(bytes / (1024.0 * 1024.0))
    else -> "%.2f GiB".format(bytes / (1024.0 * 1024.0 * 1024.0))
}
