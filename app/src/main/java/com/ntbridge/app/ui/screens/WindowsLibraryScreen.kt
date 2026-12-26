package com.ntbridge.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ntbridge.app.core.AppLanguage
import com.ntbridge.app.core.Strings
import com.ntbridge.app.data.model.CpuArch
import com.ntbridge.app.data.model.WindowsCatalogueItem
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.components.KeyValueRow
import com.ntbridge.app.ui.components.StatusBadge
import com.ntbridge.app.ui.theme.NTColors

@Composable
fun WindowsLibraryScreen(
    language: AppLanguage,
    items: List<WindowsCatalogueItem>,
    onRequestDownload: (WindowsCatalogueItem, String) -> String?,
) {
    var search by remember { mutableStateOf("") }
    var selectedGen by remember { mutableStateOf<String?>(null) }
    var selectedArch by remember { mutableStateOf<CpuArch?>(null) }
    var selectedDetail by remember { mutableStateOf<WindowsCatalogueItem?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val generations = remember(items) { items.map { it.generation }.distinct() }
    val filtered = remember(items, search, selectedGen, selectedArch) {
        items.filter { item ->
            (selectedGen == null || item.generation == selectedGen) &&
                (selectedArch == null || item.architecture == selectedArch) &&
                (search.isBlank() ||
                    item.generation.contains(search, true) ||
                    item.edition.contains(search, true) ||
                    item.release.contains(search, true) ||
                    item.architecture.label.contains(search, true))
        }.sortedWith(compareByDescending<WindowsCatalogueItem> { it.architecture == CpuArch.ARM64 }
            .thenByDescending { it.sourceStatus.downloadableNow })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(Strings.navLibrary(language), style = MaterialTheme.typography.headlineMedium)
        Text(
            Strings.pick(
                language,
                "Keutamaan ARM64 untuk Xiaomi Pad 6. Tiada pautan palsu, tiada cermin tidak rasmi, tiada import ISO manual.",
                "ARM64 prioritized for Xiaomi Pad 6. No fake links, no unofficial mirrors, no manual ISO imports."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text(Strings.pick(language, "Cari versi, edisi atau binaan...", "Search version, edition or build...")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedArch == null,
                onClick = { selectedArch = null },
                label = { Text(Strings.pick(language, "Semua Seni Bina", "All Arch")) }
            )
            CpuArch.entries.forEach { arch ->
                FilterChip(
                    selected = selectedArch == arch,
                    onClick = { selectedArch = if (selectedArch == arch) null else arch },
                    label = { Text(arch.label) }
                )
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedGen == null,
                onClick = { selectedGen = null },
                label = { Text(Strings.pick(language, "Semua Generasi", "All Generations")) }
            )
            generations.forEach { gen ->
                FilterChip(
                    selected = selectedGen == gen,
                    onClick = { selectedGen = if (selectedGen == gen) null else gen },
                    label = { Text(gen) }
                )
            }
        }

        feedbackMessage?.let { msg ->
            GlassCard(accentColor = NTColors.AmberWarn) {
                Text(msg, style = MaterialTheme.typography.bodySmall, color = NTColors.AmberWarn)
            }
        }

        Text(
            "${filtered.size} ${Strings.pick(language, "entri katalog", "catalogue entries")}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it.id }) { item ->
                val archColor = if (item.architecture.nativeOnArm64) NTColors.EmeraldOk else NTColors.AmberWarn
                GlassCard(accentColor = archColor) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.generation} ${item.edition}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${item.release} • Build ${item.buildNumber} • ${item.fileFormat}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(item.architecture.label, archColor)
                    }
                    KeyValueRow(
                        Strings.pick(language, "Status Sumber", "Source Status"),
                        if (language == AppLanguage.BAHASA_MELAYU) item.sourceStatus.labelMs else item.sourceStatus.labelEn,
                        if (item.sourceStatus.downloadableNow) NTColors.EmeraldOk else NTColors.RoseError
                    )
                    KeyValueRow(
                        Strings.pick(language, "Keserasian NTBridge", "NTBridge Compat"),
                        if (language == AppLanguage.BAHASA_MELAYU) item.compatibility.labelMs else item.compatibility.labelEn
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { selectedDetail = item }) {
                            Text(Strings.pick(language, "Butiran", "Details"))
                        }
                        Button(
                            onClick = {
                                feedbackMessage = onRequestDownload(item, item.supportedLanguages.firstOrNull() ?: "en-US")
                            },
                            enabled = item.sourceStatus.downloadableNow
                        ) {
                            Text(
                                if (item.sourceStatus.downloadableNow)
                                    Strings.pick(language, "Muat Turun", "Download")
                                else
                                    Strings.pick(language, "Tidak Tersedia", "Unavailable")
                            )
                        }
                    }
                }
            }
        }
    }

    selectedDetail?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedDetail = null },
            title = { Text("${item.generation} ${item.edition} (${item.architecture.label})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    KeyValueRow(Strings.pick(language, "Keluaran", "Release"), "${item.release} (Build ${item.buildNumber})")
                    KeyValueRow(Strings.pick(language, "Format", "Format"), item.fileFormat)
                    KeyValueRow(Strings.pick(language, "Saiz Disahkan", "Verified Size"), item.verifiedSizeLabel)
                    KeyValueRow(Strings.pick(language, "Kitaran Hayat", "Lifecycle"), item.supportLifecycle)
                    KeyValueRow(Strings.pick(language, "Bahasa", "Languages"), item.supportedLanguages.joinToString(", "))
                    Text(
                        if (language == AppLanguage.BAHASA_MELAYU) item.notesMs else item.notesEn,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedDetail = null }) {
                    Text(Strings.pick(language, "Tutup", "Close"))
                }
            }
        )
    }
}
