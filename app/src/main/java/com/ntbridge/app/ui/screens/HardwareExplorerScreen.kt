package com.ntbridge.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ntbridge.app.core.AppLanguage
import com.ntbridge.app.core.Strings
import com.ntbridge.app.data.model.HardwareSnapshot
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.components.KeyValueRow
import com.ntbridge.app.ui.components.StatusBadge
import com.ntbridge.app.ui.components.formatBytes
import com.ntbridge.app.ui.theme.NTColors

@Composable
fun HardwareExplorerScreen(
    language: AppLanguage,
    hw: HardwareSnapshot,
    onRefresh: () -> Unit,
) {
    val yes = Strings.pick(language, "Ya", "Yes")
    val no = Strings.pick(language, "Tidak", "No")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f)) {
                Text(Strings.navHardware(language), style = MaterialTheme.typography.headlineMedium)
                Text(
                    Strings.pick(
                        language,
                        "Peranti maya NTBridge disokong oleh API Android sebenar — tiada perkakasan rekaan.",
                        "NTBridge bridged devices backed by real Android APIs — zero fabricated hardware."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = onRefresh) {
                Text(Strings.pick(language, "Imbas", "Scan"))
            }
        }

        GlassCard(accentColor = NTColors.CyanAccent) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Strings.pick(language, "Pemproses & ARM64", "CPU & ARM64"), style = MaterialTheme.typography.titleMedium)
                if (hw.isXiaomiPad6Profile) StatusBadge("Xiaomi Pad 6", NTColors.EmeraldOk)
            }
            KeyValueRow(Strings.pick(language, "Model Peranti", "Device Model"), "${hw.manufacturer} ${hw.deviceModel}")
            KeyValueRow("SoC", hw.socModel)
            KeyValueRow(Strings.pick(language, "Seni Bina", "Architecture"), hw.cpuArch)
            KeyValueRow(Strings.pick(language, "Teras Logik", "Logical Cores"), "${hw.cpuCores}")
            KeyValueRow("NEON / ASIMD", if (hw.hasNeon) yes else no)
            KeyValueRow("FP16 / AES / LSE", "${if (hw.hasFp16) yes else no} / ${if (hw.hasAes) yes else no} / ${if (hw.hasLse) yes else no}")
            KeyValueRow(Strings.pick(language, "Versi Android", "Android Version"), hw.androidVersion)
        }

        GlassCard(accentColor = NTColors.IndigoAccent) {
            Text(Strings.pick(language, "GPU & Enjin Vulkan", "GPU & Vulkan Engine"), style = MaterialTheme.typography.titleMedium)
            KeyValueRow("GPU", hw.gpuName)
            KeyValueRow("Vulkan Loader", if (hw.vulkanLoaderAvailable) yes else no)
            KeyValueRow("Vulkan API", hw.vulkanVersion)
            KeyValueRow(Strings.pick(language, "Sambungan", "Extensions"), "${hw.vulkanExtensionsCount}")
            Text(hw.graphicsNotes.ifBlank { hw.vulkanStatus }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        GlassCard(accentColor = NTColors.EmeraldOk) {
            Text(Strings.pick(language, "Memori, Paparan & Input", "Memory, Display & Input"), style = MaterialTheme.typography.titleMedium)
            KeyValueRow(Strings.pick(language, "RAM Fizikal", "Physical RAM"), "${formatBytes(hw.totalRamBytes)} (${formatBytes(hw.availableRamBytes)} tersedia)")
            KeyValueRow(Strings.pick(language, "Storan", "Storage"), "${formatBytes(hw.freeStorageBytes)} / ${formatBytes(hw.totalStorageBytes)}")
            KeyValueRow(Strings.pick(language, "Resolusi Paparan", "Display Resolution"), hw.displayResolution)
            KeyValueRow(Strings.pick(language, "Kadar Segar", "Refresh Rate"), "${hw.displayRefreshRateHz.toInt()} Hz • ${hw.displayDensityDpi} dpi")
            KeyValueRow("Stylus", if (hw.stylusSupported) yes else no)
        }

        GlassCard(accentColor = NTColors.AmberWarn) {
            Text(Strings.pick(language, "Audio, Kamera, Sensor & Kesambungan", "Audio, Camera, Sensors & Connectivity"), style = MaterialTheme.typography.titleMedium)
            KeyValueRow(Strings.pick(language, "Output Audio", "Audio Outputs"), hw.audioOutputDevices.joinToString().ifBlank { "—" })
            KeyValueRow(Strings.pick(language, "Kebenaran Mikrofon", "Mic Permission"), if (hw.hasAudioInputPermission) yes else no)
            KeyValueRow(Strings.pick(language, "Kamera (Camera2)", "Cameras (Camera2)"), "${hw.cameraCount} (${if (hw.hasCameraPermission) yes else no})")
            KeyValueRow("Wi-Fi / BT / USB", "${if (hw.wifiConnected) yes else no} / ${if (hw.bluetoothSupported) yes else no} / ${if (hw.usbHostSupported) yes else no}")
            KeyValueRow(Strings.pick(language, "Penderia Dikesan", "Sensors Detected"), "${hw.sensorNames.size}")
            if (hw.sensorNames.isNotEmpty()) {
                Text(hw.sensorNames.take(8).joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
