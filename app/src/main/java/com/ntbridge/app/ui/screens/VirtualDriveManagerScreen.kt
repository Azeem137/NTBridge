package com.ntbridge.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ntbridge.app.core.AppLanguage
import com.ntbridge.app.core.Strings
import com.ntbridge.app.data.model.VirtualDrive
import com.ntbridge.app.data.model.VirtualFileEntry
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.components.KeyValueRow
import com.ntbridge.app.ui.components.formatBytes
import com.ntbridge.app.ui.theme.NTColors

@Composable
fun VirtualDriveManagerScreen(
    language: AppLanguage,
    drives: List<VirtualDrive>,
    listFiles: (Char) -> List<VirtualFileEntry>,
    onCreateFolder: (Char, String) -> Unit,
    onDeleteEntry: (Char, String) -> Unit,
    onRefresh: () -> Unit,
) {
    var selectedLetter by remember { mutableStateOf(drives.firstOrNull()?.letter ?: 'C') }
    var newFolderName by remember { mutableStateOf("") }
    val activeDrive = drives.firstOrNull { it.letter == selectedLetter } ?: drives.firstOrNull()
    val files = remember(selectedLetter, drives) { listFiles(selectedLetter) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Strings.navDrives(language), style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onRefresh) {
                Text(Strings.pick(language, "Segar Semula", "Refresh"))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            drives.forEach { d ->
                FilterChip(
                    selected = d.letter == selectedLetter,
                    onClick = { selectedLetter = d.letter },
                    label = { Text("${d.letter}: ${d.label}") }
                )
            }
        }

        activeDrive?.let { d ->
            GlassCard(accentColor = NTColors.CyanAccent) {
                Text("${d.letter}: — ${d.label}", style = MaterialTheme.typography.titleMedium)
                KeyValueRow(Strings.pick(language, "Ruang Digunakan", "Used"), formatBytes(d.usedBytes))
                KeyValueRow(Strings.pick(language, "Ruang Tersedia", "Free"), formatBytes(d.freeBytes))
                KeyValueRow(Strings.pick(language, "Bilangan Fail", "Files"), "${d.fileCount}")
                Text(
                    Strings.pick(language, "Storan peribadi aplikasi (tanpa root, tiada partition sistem).", "App-private storage (no root, no system partitions mounted)."),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        GlassCard(accentColor = NTColors.IndigoAccent) {
            Text(Strings.pick(language, "Cipta Folder dalam ${selectedLetter}:", "Create Folder in ${selectedLetter}:"), style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text(Strings.pick(language, "Nama folder", "Folder name")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            onCreateFolder(selectedLetter, newFolderName)
                            newFolderName = ""
                        }
                    }
                ) {
                    Text(Strings.pick(language, "Cipta", "Create"))
                }
            }
        }

        GlassCard(accentColor = NTColors.EmeraldOk) {
            Text(Strings.pick(language, "Kandungan Pemacu ${selectedLetter}:", "Drive ${selectedLetter}: Contents"), style = MaterialTheme.typography.titleMedium)
            if (files.isEmpty()) {
                Text(
                    Strings.pick(language, "Pemacu kosong.", "Drive is empty."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                files.forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                (if (entry.isDirectory) "📁 " else "📄 ") + entry.name,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (!entry.isDirectory) {
                                Text(
                                    formatBytes(entry.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(onClick = { onDeleteEntry(selectedLetter, entry.path) }) {
                            Text(Strings.pick(language, "Padam", "Delete"))
                        }
                    }
                }
            }
        }
    }
}
