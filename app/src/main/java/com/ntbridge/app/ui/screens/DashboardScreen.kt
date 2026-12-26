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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ntbridge.app.core.AppLanguage
import com.ntbridge.app.core.Strings
import com.ntbridge.app.data.model.ConsoleLogEntry
import com.ntbridge.app.data.model.HardwareSnapshot
import com.ntbridge.app.data.model.MemoryTelemetry
import com.ntbridge.app.data.model.RuntimePhase
import com.ntbridge.app.data.model.RuntimeStatusSnapshot
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.components.KeyValueRow
import com.ntbridge.app.ui.components.MetricMeter
import com.ntbridge.app.ui.components.StatusBadge
import com.ntbridge.app.ui.components.formatBytes
import com.ntbridge.app.ui.theme.NTColors

@Composable
fun DashboardScreen(
    language: AppLanguage,
    hardware: HardwareSnapshot,
    memory: MemoryTelemetry,
    runtime: RuntimeStatusSnapshot,
    recentLogs: List<ConsoleLogEntry>,
    onOpenLibrary: () -> Unit,
    onOpenHardware: () -> Unit,
    onOpenMemory: () -> Unit = {},
    onOpenDrives: () -> Unit = {},
    onOpenConsole: () -> Unit = {},
    onRefresh: () -> Unit,
) {
    val locked = runtime.phase == RuntimePhase.LOCKED_NO_IMAGE
    val ramUsed = (hardware.totalRamBytes - hardware.availableRamBytes).coerceAtLeast(0L)
    val ramFrac = if (hardware.totalRamBytes > 0) ramUsed.toFloat() / hardware.totalRamBytes else 0f
    val storageUsed = (hardware.totalStorageBytes - hardware.freeStorageBytes).coerceAtLeast(0L)
    val storageFrac = if (hardware.totalStorageBytes > 0) storageUsed.toFloat() / hardware.totalStorageBytes else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(Strings.navDashboard(language), style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${hardware.manufacturer} ${hardware.deviceModel}" +
                        if (hardware.isXiaomiPad6Profile) " • Xiaomi Pad 6 Profile" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = onRefresh) {
                Text(Strings.pick(language, "Segar Semula", "Refresh"))
            }
        }

        GlassCard(accentColor = if (locked) NTColors.AmberWarn else NTColors.EmeraldOk) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(Strings.pick(language, "Status Runtime & Imej Windows", "Runtime & Windows Image Status"), style = MaterialTheme.typography.titleMedium)
                StatusBadge(
                    if (locked) Strings.runtimeLockedBadge(language) else Strings.runtimeReadyBadge(language),
                    if (locked) NTColors.AmberWarn else NTColors.EmeraldOk
                )
            }
            KeyValueRow(
                Strings.pick(language, "Imej Disahkan", "Verified Image"),
                runtime.verifiedImageLabel ?: Strings.pick(language, "Tiada — muat turun diperlukan", "None — download required")
            )
            KeyValueRow(
                Strings.pick(language, "Mod Pelaksanaan", "Execution Mode"),
                Strings.pick(language, "Keserasian ARM64 Natif (Tanpa Root)", "Native ARM64 Compat (No Root)")
            )
            KeyValueRow(
                Strings.pick(language, "Backend VM", "VM Backend"),
                if (hardware.kvmAccessibleWithoutRoot) Strings.pick(language, "Boleh dinilai", "Evaluable")
                else Strings.pick(language, "Tidak tersedia tanpa root", "Unavailable without root")
            )
            Button(onClick = onOpenLibrary) {
                Text(Strings.exploreLibraryCta(language))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard(modifier = Modifier.weight(1f), accentColor = NTColors.CyanAccent) {
                Text(Strings.pick(language, "CPU & Perkakasan", "CPU & Hardware"), style = MaterialTheme.typography.titleMedium)
                KeyValueRow(Strings.pick(language, "Seni Bina", "Architecture"), hardware.cpuArch)
                KeyValueRow(Strings.pick(language, "Teras", "Cores"), "${hardware.cpuCores}")
                KeyValueRow("SoC", hardware.socModel)
                KeyValueRow(
                    Strings.pick(language, "ARM64 Natif", "Native ARM64"),
                    if (hardware.isArm64) Strings.pick(language, "Ya", "Yes") else Strings.pick(language, "Tidak", "No"),
                    if (hardware.isArm64) NTColors.EmeraldOk else NTColors.RoseError
                )
            }

            GlassCard(modifier = Modifier.weight(1f), accentColor = NTColors.IndigoAccent) {
                Text(Strings.pick(language, "Grafik & Vulkan", "Graphics & Vulkan"), style = MaterialTheme.typography.titleMedium)
                KeyValueRow("GPU", hardware.gpuName)
                KeyValueRow("Vulkan", hardware.vulkanVersion)
                KeyValueRow(Strings.pick(language, "Sambungan", "Extensions"), "${hardware.vulkanExtensionsCount}")
                KeyValueRow(
                    Strings.pick(language, "Pecutan", "Acceleration"),
                    if (hardware.vulkanInstanceCreated) "Vulkan HW" else Strings.pick(language, "Tiada / Diagnostik", "Unavailable")
                )
            }
        }

        GlassCard(accentColor = NTColors.CyanAccent) {
            Text(Strings.pick(language, "Telemetri Memori & Storan (Diukur Sebenar)", "Memory & Storage Telemetry (Real Measurements)"), style = MaterialTheme.typography.titleMedium)
            MetricMeter(
                Strings.pick(language, "RAM Fizikal Hos", "Host Physical RAM"),
                "${formatBytes(ramUsed)} / ${formatBytes(hardware.totalRamBytes)}",
                ramFrac,
                NTColors.CyanAccent
            )
            MetricMeter(
                Strings.pick(language, "Storan Aplikasi Tersedia", "Available Storage"),
                "${formatBytes(hardware.freeStorageBytes)} / ${formatBytes(hardware.totalStorageBytes)}",
                storageFrac,
                NTColors.EmeraldOk
            )
            KeyValueRow(Strings.pick(language, "Memori Runtime", "Runtime Allocated"), formatBytes(memory.runtimeAllocatedBytes))
            KeyValueRow(Strings.pick(language, "Memori Termampat", "Compressed Memory"), formatBytes(memory.compressedBytes))
            KeyValueRow(Strings.pick(language, "Disokong Storan (Paging)", "Storage-Backed Pages"), formatBytes(memory.storageBackedBytes))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onOpenHardware, modifier = Modifier.weight(1f)) {
                    Text(Strings.navHardware(language), maxLines = 1)
                }
                OutlinedButton(onClick = onOpenMemory, modifier = Modifier.weight(1f)) {
                    Text(Strings.pick(language, "Memori", "Memory"), maxLines = 1)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onOpenDrives, modifier = Modifier.weight(1f)) {
                    Text(Strings.pick(language, "Pemacu", "Drives"), maxLines = 1)
                }
                OutlinedButton(onClick = onOpenConsole, modifier = Modifier.weight(1f)) {
                    Text(Strings.pick(language, "Konsol", "Console"), maxLines = 1)
                }
            }
        }

        GlassCard(accentColor = NTColors.IndigoAccent) {
            Text(Strings.pick(language, "Aktiviti Terkini", "Recent Activity"), style = MaterialTheme.typography.titleMedium)
            if (recentLogs.isEmpty()) {
                Text(
                    Strings.pick(language, "Tiada aktiviti lagi.", "No activity yet."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                recentLogs.takeLast(5).reversed().forEach { entry ->
                    Text(
                        "[${entry.subsystem}] ${entry.message}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
