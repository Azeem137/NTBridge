package com.ntbridge.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ntbridge.app.BuildConfig
import com.ntbridge.app.core.AppLanguage
import com.ntbridge.app.core.Strings
import com.ntbridge.app.data.model.AppSettings
import com.ntbridge.app.data.model.GraphicsPreference
import com.ntbridge.app.data.model.ThemePreference
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.components.KeyValueRow
import com.ntbridge.app.ui.theme.NTColors

@Composable
fun SettingsScreen(
    language: AppLanguage,
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(Strings.navSettings(language), style = MaterialTheme.typography.headlineMedium)

        GlassCard(accentColor = NTColors.CyanAccent) {
            Text(Strings.pick(language, "Bahasa Antara Muka", "Interface Language"), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.languageCode == lang.code,
                        onClick = { onUpdateSettings { it.copy(languageCode = lang.code) } },
                        label = { Text(lang.displayName) }
                    )
                }
            }
        }

        GlassCard(accentColor = NTColors.IndigoAccent) {
            Text(Strings.pick(language, "Tema Paparan", "Display Theme"), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.theme == ThemePreference.DARK,
                    onClick = { onUpdateSettings { it.copy(theme = ThemePreference.DARK) } },
                    label = { Text(Strings.pick(language, "Gelap (Liquid Glass)", "Dark (Liquid Glass)")) }
                )
                FilterChip(
                    selected = settings.theme == ThemePreference.LIGHT,
                    onClick = { onUpdateSettings { it.copy(theme = ThemePreference.LIGHT) } },
                    label = { Text(Strings.pick(language, "Cerah", "Light")) }
                )
            }
        }

        GlassCard(accentColor = NTColors.EmeraldOk) {
            Text(Strings.pick(language, "Grafik & Prestasi", "Graphics & Performance"), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GraphicsPreference.entries.forEach { pref ->
                    FilterChip(
                        selected = settings.graphicsPreference == pref,
                        onClick = { onUpdateSettings { it.copy(graphicsPreference = pref) } },
                        label = { Text(pref.name.replace("_", " ")) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Strings.pick(language, "Pemampatan Adaptif", "Adaptive Compression"), style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = settings.adaptiveCompression,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(adaptiveCompression = v) } }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Strings.pick(language, "Sahkan Sebelum Jalankan Fail", "Confirm Before Executing Binaries"), style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = settings.confirmBeforeExec,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(confirmBeforeExec = v) } }
                )
            }
        }

        GlassCard(accentColor = NTColors.AmberWarn) {
            Text(Strings.pick(language, "Keselamatan & Seni Bina", "Security & Architecture"), style = MaterialTheme.typography.titleMedium)
            KeyValueRow(Strings.pick(language, "Versi", "Version"), BuildConfig.VERSION_NAME)
            KeyValueRow(Strings.pick(language, "Keperluan Root", "Root Requirement"), Strings.pick(language, "Tiada (Kotak Pasir Android)", "None (Android Sandbox)"), NTColors.EmeraldOk)
            KeyValueRow("ABI Sasaran", "arm64-v8a (saiz APK minimum)")
            KeyValueRow("TLS", Strings.pick(language, "Wajib (cleartext disekat)", "Enforced (cleartext blocked)"))
        }
    }
}
