package com.ntbridge.app.data.model

enum class CompatLevel(val labelMs: String, val labelEn: String) {
    IMPLEMENTED("Dilaksanakan", "Implemented"),
    PARTIAL("Sebahagian", "Partial"),
    EXPERIMENTAL("Eksperimen", "Experimental"),
    UNSUPPORTED("Tidak disokong", "Unsupported"),
    NOT_DEVELOPED("Belum dibangunkan", "Not yet developed"),
}

data class CompatMatrixEntry(
    val subsystem: String,
    val apiName: String,
    val level: CompatLevel,
    val notes: String,
)

enum class LogSeverity { DEBUG, INFO, WARN, ERROR }

data class ConsoleLogEntry(
    val timestampMs: Long,
    val severity: LogSeverity,
    val subsystem: String,
    val message: String,
)

enum class RuntimePhase {
    LOCKED_NO_IMAGE,
    IMAGE_READY_STOPPED,
    ENVIRONMENT_PREPARED,
    RUNNING_COMPAT_SUBSET,
}

data class RuntimeStatusSnapshot(
    val phase: RuntimePhase = RuntimePhase.LOCKED_NO_IMAGE,
    val verifiedImageLabel: String? = null,
    val verifiedImagePath: String? = null,
    val verifiedImageFormat: String? = null,
    val vmBackendAvailable: Boolean = false,
    val activeProcesses: Int = 0,
    val peInspectionSummary: String? = null,
)

enum class ThemePreference { DARK, LIGHT }
enum class GraphicsPreference { VULKAN_AUTO, VULKAN_LOW_OVERHEAD, SOFTWARE_DIAGNOSTIC }

data class AppSettings(
    val languageCode: String = "ms",
    val theme: ThemePreference = ThemePreference.DARK,
    val graphicsPreference: GraphicsPreference = GraphicsPreference.VULKAN_AUTO,
    val pagingQuotaMb: Int = 512,
    val writeBudgetMb: Int = 2048,
    val adaptiveCompression: Boolean = true,
    val confirmBeforeExec: Boolean = true,
    val onboardingCompleted: Boolean = false,
)
