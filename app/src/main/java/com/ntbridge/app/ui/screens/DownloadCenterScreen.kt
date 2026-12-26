package com.ntbridge.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ntbridge.app.core.AppLanguage
import com.ntbridge.app.core.Strings
import com.ntbridge.app.data.model.DownloadState
import com.ntbridge.app.data.model.DownloadTask
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.components.KeyValueRow
import com.ntbridge.app.ui.components.MetricMeter
import com.ntbridge.app.ui.components.StatusBadge
import com.ntbridge.app.ui.components.formatBytes
import com.ntbridge.app.ui.theme.NTColors

@Composable
fun DownloadCenterScreen(
    language: AppLanguage,
    tasks: List<DownloadTask>,
    availableStorageBytes: Long,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onOpenLibrary: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(Strings.navDownloads(language), style = MaterialTheme.typography.headlineMedium)
        GlassCard(accentColor = NTColors.CyanAccent) {
            KeyValueRow(
                Strings.pick(language, "Storan Peribadi Tersedia", "Available App-Private Storage"),
                formatBytes(availableStorageBytes),
                NTColors.EmeraldOk
            )
            KeyValueRow(
                Strings.pick(language, "Dasar Rangkaian", "Network Policy"),
                Strings.pick(language, "HTTPS / TLS Rasmi Sahaja (Tiada Pelayar Luaran)", "Official HTTPS / TLS Only (No External Browser)")
            )
        }

        if (tasks.isEmpty()) {
            GlassCard(accentColor = NTColors.IndigoAccent) {
                Text(
                    Strings.pick(language, "Tiada muat turun aktif", "No active downloads"),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    Strings.pick(
                        language,
                        "Semua imej Windows mesti dimuat turun terus di dalam NTBridge melalui sumber rasmi Microsoft yang disahkan. Ciri import manual telah dibuang sepenuhnya.",
                        "All Windows images must be downloaded directly inside NTBridge from authorized Microsoft sources. Manual import has been removed."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onOpenLibrary) {
                    Text(Strings.exploreLibraryCta(language))
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(tasks, key = { it.id }) { task ->
                    val frac = if (task.totalBytes > 0) task.bytesDownloaded.toFloat() / task.totalBytes else 0f
                    GlassCard(
                        accentColor = when (task.state) {
                            DownloadState.READY -> NTColors.EmeraldOk
                            DownloadState.FAILED -> NTColors.RoseError
                            else -> NTColors.CyanAccent
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(task.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            StatusBadge(task.state.name, NTColors.CyanAccent)
                        }
                        MetricMeter(
                            "${task.architecture.label} • ${task.language}",
                            "${formatBytes(task.bytesDownloaded)} / ${if (task.totalBytes > 0) formatBytes(task.totalBytes) else "—"}",
                            frac,
                            NTColors.CyanAccent
                        )
                        if (task.speedBytesPerSec > 0) {
                            KeyValueRow(
                                Strings.pick(language, "Kelajuan / Baki Masa", "Speed / ETA"),
                                "${formatBytes(task.speedBytesPerSec)}/s • ${task.etaSeconds}s"
                            )
                        }
                        Text(task.statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (task.state == DownloadState.DOWNLOADING) {
                                OutlinedButton(onClick = { onPause(task.id) }) {
                                    Text(Strings.pick(language, "Jeda", "Pause"))
                                }
                            } else if (task.state == DownloadState.PAUSED || task.state == DownloadState.FAILED) {
                                Button(onClick = { onResume(task.id) }) {
                                    Text(Strings.pick(language, "Sambung", "Resume"))
                                }
                            }
                            if (task.state != DownloadState.READY) {
                                OutlinedButton(onClick = { onCancel(task.id) }) {
                                    Text(Strings.pick(language, "Batal", "Cancel"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
