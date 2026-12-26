package com.ntbridge.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.components.StatusBadge
import com.ntbridge.app.ui.theme.NTColors

@Composable
fun FirstRunWelcomeScreen(
    language: AppLanguage,
    onExploreLibrary: () -> Unit,
    onOpenDashboard: () -> Unit,
) {
    val steps = if (language == AppLanguage.BAHASA_MELAYU) listOf(
        "1. Pilih generasi Windows",
        "2. Pilih edisi",
        "3. Pilih seni bina (keutamaan ARM64)",
        "4. Pilih bahasa",
        "5. Semak butiran imej",
        "6. Mulakan muat turun dalam aplikasi",
        "7. Sahkan integriti (SHA-256)",
        "8. Sahkan keserasian imej",
        "9. Sediakan persekitaran Windows",
        "10. Mulakan backend runtime yang disokong",
        "11. Lancarkan aplikasi Windows ARM64 yang disokong",
    ) else listOf(
        "1. Select Windows generation",
        "2. Select edition",
        "3. Select architecture (ARM64 prioritized)",
        "4. Select language",
        "5. Review image details",
        "6. Start in-app download",
        "7. Verify integrity (SHA-256)",
        "8. Validate image compatibility",
        "9. Prepare Windows environment",
        "10. Initialize supported runtime backend",
        "11. Launch supported ARM64 Windows applications",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        StatusBadge(Strings.runtimeLockedBadge(language), NTColors.AmberWarn)
        Text(
            text = Strings.welcomeTitle(language),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = Strings.welcomeSubtitle(language),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onExploreLibrary) {
                Text(Strings.exploreLibraryCta(language))
            }
            OutlinedButton(onClick = onOpenDashboard) {
                Text(Strings.pick(language, "Papan Pemuka", "Dashboard"))
            }
        }

        GlassCard(accentColor = NTColors.CyanAccent) {
            Text(
                Strings.pick(language, "Aliran Persediaan Windows-Pertama", "Windows-First Setup Workflow"),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                Strings.pick(
                    language,
                    "Tiada muat turun pelayar luaran, tiada import ISO manual, dan tiada akses root diperlukan. Runtime kekal dikunci sehingga imej yang sah disahkan.",
                    "No external browser downloads, no manual ISO imports, and no root required. Runtime stays locked until a verified image is acquired."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            steps.forEach { step ->
                Text(step, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        GlassCard(accentColor = NTColors.EmeraldOk) {
            Text(
                Strings.pick(language, "Seni Bina NTBridge (Bukan Emulasi CPU)", "NTBridge Architecture (Zero CPU Emulation for ARM64)"),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                Strings.pick(
                    language,
                    "Aplikasi Windows ARM64 → Lapisan Keserasian Win32/NTDLL → Enjin NTBridge → Jambatan Hos Android/Vulkan → Perkakasan Snapdragon sebenar.",
                    "Windows ARM64 Apps → Win32/NTDLL Compatibility Layer → NTBridge Engine → Android/Vulkan Host Bridge → Real Snapdragon Hardware."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
