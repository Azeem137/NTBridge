package com.ntbridge.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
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
import com.ntbridge.app.data.model.ConsoleLogEntry
import com.ntbridge.app.data.model.LogSeverity
import com.ntbridge.app.ui.components.GlassCard
import com.ntbridge.app.ui.theme.NTColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RuntimeConsoleScreen(
    language: AppLanguage,
    logs: List<ConsoleLogEntry>,
    onClear: () -> Unit,
) {
    var filter by remember { mutableStateOf<LogSeverity?>(null) }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val visible = remember(logs, filter) {
        (if (filter == null) logs else logs.filter { it.severity == filter }).reversed()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Strings.navConsole(language), style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onClear) {
                Text(Strings.pick(language, "Kosongkan", "Clear"))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("ALL") })
            LogSeverity.entries.forEach { sev ->
                FilterChip(
                    selected = filter == sev,
                    onClick = { filter = if (filter == sev) null else sev },
                    label = { Text(sev.name) }
                )
            }
        }

        GlassCard(modifier = Modifier.weight(1f), accentColor = NTColors.CyanAccent) {
            if (visible.isEmpty()) {
                Text(
                    Strings.pick(language, "Tiada log direkodkan.", "No logs recorded."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(visible) { entry ->
                        val color = when (entry.severity) {
                            LogSeverity.ERROR -> NTColors.RoseError
                            LogSeverity.WARN -> NTColors.AmberWarn
                            LogSeverity.INFO -> NTColors.CyanAccent
                            LogSeverity.DEBUG -> NTColors.MutedSlate
                        }
                        Text(
                            "${fmt.format(Date(entry.timestampMs))} [${entry.severity.name}/${entry.subsystem}] ${entry.message}",
                            style = MaterialTheme.typography.labelSmall,
                            color = color
                        )
                    }
                }
            }
        }
    }
}
