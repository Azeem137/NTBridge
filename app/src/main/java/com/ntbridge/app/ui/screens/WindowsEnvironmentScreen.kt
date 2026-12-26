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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ntbridge.app.core.AppLanguage
import com.ntbridge.app.core.Strings
import com.ntbridge.app.data.model.CompatLevel
import com.ntbridge.app.data.model.CompatMatrixEntry
import com.ntbridge.app.data.model.RuntimePhase
import com.ntbridge.app.data.model.RuntimeStatusSnapshot
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.components.KeyValueRow
import com.ntbridge.app.ui.components.StatusBadge
import com.ntbridge.app.ui.theme.NTColors

@Composable
fun WindowsEnvironmentScreen(
    language: AppLanguage,
    runtime: RuntimeStatusSnapshot,
    matrix: List<CompatMatrixEntry>,
    kvmStatus: String,
    onInitRuntime: () -> String?,
    onStopRuntime: () -> Unit,
    onRunArm64PeSelfTest: () -> String,
    onOpenLibrary: () -> Unit,
) {
    var message by remember { mutableStateOf<String?>(null) }
    val locked = runtime.phase == RuntimePhase.LOCKED_NO_IMAGE
    val running = runtime.phase == RuntimePhase.RUNNING_COMPAT_SUBSET

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(Strings.navEnvironment(language), style = MaterialTheme.typography.headlineMedium)

        GlassCard(accentColor = if (locked) NTColors.AmberWarn else NTColors.EmeraldOk) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Strings.pick(language, "Kawalan Persekitaran NTBridge", "NTBridge Environment Controls"), style = MaterialTheme.typography.titleMedium)
                StatusBadge(
                    when (runtime.phase) {
                        RuntimePhase.LOCKED_NO_IMAGE -> Strings.runtimeLockedBadge(language)
                        RuntimePhase.RUNNING_COMPAT_SUBSET -> Strings.pick(language, "AKTIF", "RUNNING")
                        else -> Strings.runtimeReadyBadge(language)
                    },
                    when (runtime.phase) {
                        RuntimePhase.LOCKED_NO_IMAGE -> NTColors.AmberWarn
                        RuntimePhase.RUNNING_COMPAT_SUBSET -> NTColors.EmeraldOk
                        else -> NTColors.CyanAccent
                    }
                )
            }
            KeyValueRow(
                Strings.pick(language, "Imej Windows", "Windows Image"),
                runtime.verifiedImageLabel ?: Strings.pick(language, "Belum dimuat turun / disahkan", "Not yet downloaded / verified")
            )
            KeyValueRow(
                Strings.pick(language, "Backend VM Pilihan", "Optional VM Backend"),
                kvmStatus
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (locked) {
                    Button(onClick = onOpenLibrary) {
                        Text(Strings.exploreLibraryCta(language))
                    }
                } else if (!running) {
                    Button(onClick = { message = onInitRuntime() }) {
                        Text(Strings.pick(language, "Mulakan Runtime", "Initialize Runtime"))
                    }
                } else {
                    OutlinedButton(onClick = onStopRuntime) {
                        Text(Strings.pick(language, "Hentikan Runtime", "Stop Runtime"))
                    }
                }
                OutlinedButton(onClick = { message = onRunArm64PeSelfTest() }) {
                    Text(Strings.pick(language, "Uji Pengesah PE ARM64", "Test ARM64 PE Validator"))
                }
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = NTColors.CyanAccent)
            }
        }

        GlassCard(accentColor = NTColors.IndigoAccent) {
            Text(Strings.pick(language, "Matriks Keserasian Langsung", "Live Compatibility Matrix"), style = MaterialTheme.typography.titleMedium)
            matrix.forEach { entry ->
                val color = when (entry.level) {
                    CompatLevel.IMPLEMENTED -> NTColors.EmeraldOk
                    CompatLevel.PARTIAL -> NTColors.CyanAccent
                    CompatLevel.EXPERIMENTAL -> NTColors.AmberWarn
                    CompatLevel.UNSUPPORTED -> NTColors.RoseError
                    CompatLevel.NOT_DEVELOPED -> NTColors.MutedSlate
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${entry.subsystem} • ${entry.apiName}", style = MaterialTheme.typography.bodySmall)
                        Text(entry.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusBadge(
                        if (language == AppLanguage.BAHASA_MELAYU) entry.level.labelMs else entry.level.labelEn,
                        color
                    )
                }
            }
        }
    }
}
