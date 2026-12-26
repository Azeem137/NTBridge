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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ntbridge.app.core.AppLanguage
import com.ntbridge.app.core.Strings
import com.ntbridge.app.data.model.MemoryTelemetry
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.components.KeyValueRow
import com.ntbridge.app.ui.components.MetricMeter
import com.ntbridge.app.ui.components.StatusBadge
import com.ntbridge.app.ui.components.formatBytes
import com.ntbridge.app.ui.theme.NTColors

@Composable
fun MemoryManagerScreen(
    language: AppLanguage,
    telemetry: MemoryTelemetry,
    currentQuotaMb: Int,
    onUpdateQuotaMb: (Int) -> Unit,
    onAllocateTestBlock: () -> Unit,
    onCompressPage: () -> Unit,
    onEvictPage: () -> Unit,
    onRefresh: () -> Unit,
) {
    var sliderMb by remember(currentQuotaMb) { mutableFloatStateOf(currentQuotaMb.toFloat()) }
    val backingFrac = if (telemetry.storageQuotaBytes > 0)
        telemetry.storageBackedBytes.toFloat() / telemetry.storageQuotaBytes else 0f
    val writeFrac = if (telemetry.writeBudgetBytes > 0)
        telemetry.totalBytesWritten.toFloat() / telemetry.writeBudgetBytes else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Strings.navMemory(language), style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onRefresh) {
                Text(Strings.pick(language, "Segar Semula", "Refresh"))
            }
        }

        GlassCard(accentColor = NTColors.AmberWarn) {
            StatusBadge(
                Strings.pick(language, "STORA BUKAN RAM FIZIKAL", "STORAGE IS NOT PHYSICAL RAM"),
                NTColors.AmberWarn
            )
            Text(
                Strings.pick(
                    language,
                    "Semua kategori dipaparkan secara berasingan dan tidak pernah dijumlahkan sebagai RAM fizikal. Tidak mengubah /proc/swaps atau swap Android.",
                    "All categories are reported separately and never summed as physical RAM. Never touches /proc/swaps or global Android swap."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        GlassCard(accentColor = NTColors.CyanAccent) {
            Text(Strings.pick(language, "Kategori Memori Berasingan", "Separated Memory Categories"), style = MaterialTheme.typography.titleMedium)
            KeyValueRow(Strings.pick(language, "1. RAM Fizikal Hos", "1. Host Physical RAM"), formatBytes(telemetry.hostPhysicalRamBytes), NTColors.CyanAccent)
            KeyValueRow(Strings.pick(language, "   RAM Tersedia Hos", "   Host Available RAM"), formatBytes(telemetry.hostAvailableRamBytes))
            KeyValueRow(Strings.pick(language, "2. Memori Diperuntuk Runtime", "2. Runtime Allocated Memory"), formatBytes(telemetry.runtimeAllocatedBytes), NTColors.EmeraldOk)
            KeyValueRow(Strings.pick(language, "3. Memori Termampat", "3. Compressed Memory"), formatBytes(telemetry.compressedBytes), NTColors.IndigoAccent)
            KeyValueRow(Strings.pick(language, "4. Memori Disokong Storan (Paging)", "4. Storage-Backed Memory"), formatBytes(telemetry.storageBackedBytes), NTColors.AmberWarn)
            KeyValueRow(Strings.pick(language, "5. Ruang Alamat Maya", "5. Virtual Address Space"), formatBytes(telemetry.virtualAddressSpaceBytes))
            KeyValueRow(
                Strings.pick(language, "Halaman (Residen / Mampat / Storan)", "Pages (Resident / Compressed / Backing)"),
                "${telemetry.residentPages} / ${telemetry.compressedPages} / ${telemetry.backingPages}"
            )
            KeyValueRow(
                Strings.pick(language, "Pengusiran / Pemulihan", "Evictions / Recoveries"),
                "${telemetry.pageEvictions} / ${telemetry.pageRecoveries}"
            )
        }

        GlassCard(accentColor = NTColors.IndigoAccent) {
            Text(Strings.pick(language, "Kuota & Kesihatan Storan Paging", "Backing Store Quota & Write Guard"), style = MaterialTheme.typography.titleMedium)
            MetricMeter(
                Strings.pick(language, "Penggunaan Kuota Backing", "Backing Quota Usage"),
                "${formatBytes(telemetry.storageBackedBytes)} / ${formatBytes(telemetry.storageQuotaBytes)}",
                backingFrac,
                if (telemetry.lowSpaceWarning) NTColors.RoseError else NTColors.CyanAccent
            )
            MetricMeter(
                Strings.pick(language, "Had Penulisan Storan", "Storage Write Budget"),
                "${formatBytes(telemetry.totalBytesWritten)} / ${formatBytes(telemetry.writeBudgetBytes)}",
                writeFrac,
                if (telemetry.writeBudgetReached) NTColors.RoseError else NTColors.EmeraldOk
            )
            Text(
                "${Strings.pick(language, "Had Kuota Backing", "Backing Quota Limit")}: ${sliderMb.toInt()} MB",
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = sliderMb,
                onValueChange = { sliderMb = it },
                valueRange = 64f..4096f,
                onValueChangeFinished = { onUpdateQuotaMb(sliderMb.toInt()) }
            )
        }

        GlassCard(accentColor = NTColors.EmeraldOk) {
            Text(Strings.pick(language, "Ujian Enjin Paging C++20", "Live C++20 Paging Engine Controls"), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAllocateTestBlock) {
                    Text(Strings.pick(language, "Peruntuk 64KB", "Alloc 64KB"))
                }
                OutlinedButton(onClick = onCompressPage) {
                    Text(Strings.pick(language, "Mampat LRU", "Compress LRU"))
                }
                OutlinedButton(onClick = onEvictPage) {
                    Text(Strings.pick(language, "Tulis ke Storan", "Page Out"))
                }
            }
        }
    }
}
