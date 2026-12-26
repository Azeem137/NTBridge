package com.ntbridge.app.data.model

enum class CpuArch(val label: String, val nativeOnArm64: Boolean) {
    ARM64("ARM64", true),
    ARM32("ARM32", false),
    X64("x64", false),
    X86("x86", false),
}

enum class DownloadSourceStatus(val labelMs: String, val labelEn: String, val downloadableNow: Boolean) {
    AVAILABLE_OFFICIAL(
        "Sumber rasmi disahkan",
        "Official source verified",
        true
    ),
    REQUIRES_OFFICIAL_ENDPOINT(
        "Tidak tersedia — perlukan saluran pengedaran rasmi Microsoft",
        "Unavailable — requires authorized Microsoft endpoint",
        false
    ),
    RETIRED_UNAVAILABLE(
        "Tamat sokongan — tiada muat turun rasmi dalam aplikasi",
        "End of support — no official in-app download",
        false
    ),
}

enum class NTBridgeCompatStatus(val labelMs: String, val labelEn: String) {
    PRIMARY_ARM64_TARGET("Sasaran utama ARM64 natif", "Primary native ARM64 target"),
    COMPAT_RUNTIME_EXPERIMENTAL("Keserasian runtime eksperimen", "Experimental compatibility runtime"),
    TRANSLATION_REQUIRED("Perlukan terjemahan x86/x64 (belum aktif)", "Requires x86/x64 translation (not active)"),
    UNSUPPORTED("Tidak disokong tanpa emulasi", "Unsupported without emulation"),
}

data class WindowsCatalogueItem(
    val id: String,
    val generation: String,
    val edition: String,
    val release: String,
    val buildNumber: String,
    val architecture: CpuArch,
    val supportedLanguages: List<String>,
    val fileFormat: String,
    val verifiedSizeLabel: String,
    val expectedSha256: String?,
    val officialHttpsUrl: String?, // Always null unless verified official direct HTTPS source exists
    val sourceStatus: DownloadSourceStatus,
    val supportLifecycle: String,
    val compatibility: NTBridgeCompatStatus,
    val notesMs: String,
    val notesEn: String,
)
