package com.ntbridge.app.data.settings

import android.content.Context
import com.ntbridge.app.data.model.AppSettings
import com.ntbridge.app.data.model.GraphicsPreference
import com.ntbridge.app.data.model.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("ntbridge_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        save(next)
    }

    private fun load(): AppSettings = AppSettings(
        languageCode = prefs.getString("lang", "ms") ?: "ms",
        theme = runCatching { ThemePreference.valueOf(prefs.getString("theme", "DARK") ?: "DARK") }
            .getOrDefault(ThemePreference.DARK),
        graphicsPreference = runCatching {
            GraphicsPreference.valueOf(prefs.getString("gfx", "VULKAN_AUTO") ?: "VULKAN_AUTO")
        }.getOrDefault(GraphicsPreference.VULKAN_AUTO),
        pagingQuotaMb = prefs.getInt("quota_mb", 512).coerceIn(64, 8192),
        writeBudgetMb = prefs.getInt("write_budget_mb", 2048).coerceIn(256, 32768),
        adaptiveCompression = prefs.getBoolean("adaptive_comp", true),
        confirmBeforeExec = prefs.getBoolean("confirm_exec", true),
        onboardingCompleted = prefs.getBoolean("onboarded", false),
    )

    private fun save(s: AppSettings) {
        prefs.edit()
            .putString("lang", s.languageCode)
            .putString("theme", s.theme.name)
            .putString("gfx", s.graphicsPreference.name)
            .putInt("quota_mb", s.pagingQuotaMb)
            .putInt("write_budget_mb", s.writeBudgetMb)
            .putBoolean("adaptive_comp", s.adaptiveCompression)
            .putBoolean("confirm_exec", s.confirmBeforeExec)
            .putBoolean("onboarded", s.onboardingCompleted)
            .apply()
    }
}
