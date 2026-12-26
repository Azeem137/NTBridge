package com.ntbridge.app.core

enum class AppLanguage(val code: String, val displayName: String) {
    BAHASA_MELAYU("ms", "Bahasa Melayu"),
    ENGLISH("en", "English"),
}

/**
 * Lightweight bilingual UI copy provider (Bahasa Melayu default, English secondary).
 * Zero external localization library overhead.
 */
object Strings {
    fun pick(lang: AppLanguage, ms: String, en: String): String =
        if (lang == AppLanguage.BAHASA_MELAYU) ms else en

    // Navigation titles
    fun navDashboard(l: AppLanguage) = pick(l, "Papan Pemuka", "Dashboard")
    fun navLibrary(l: AppLanguage) = pick(l, "Pustaka Windows", "Windows Library")
    fun navDownloads(l: AppLanguage) = pick(l, "Pusat Muat Turun", "Download Center")
    fun navEnvironment(l: AppLanguage) = pick(l, "Persekitaran", "Environment")
    fun navHardware(l: AppLanguage) = pick(l, "Perkakasan", "Hardware")
    fun navMemory(l: AppLanguage) = pick(l, "Pengurus Memori", "Memory Manager")
    fun navDrives(l: AppLanguage) = pick(l, "Pemacu Maya", "Virtual Drives")
    fun navConsole(l: AppLanguage) = pick(l, "Konsol Runtime", "Runtime Console")
    fun navSettings(l: AppLanguage) = pick(l, "Tetapan", "Settings")

    // First run
    fun welcomeTitle(l: AppLanguage) = pick(l, "Selamat datang ke NTBridge", "Welcome to NTBridge")
    fun welcomeSubtitle(l: AppLanguage) = pick(
        l,
        "Persekitaran Windows anda bermula di sini. Pilih versi Windows pilihan anda dan muat turun terus di dalam NTBridge.",
        "Your Windows environment starts here. Select your preferred Windows version and download it directly within NTBridge."
    )
    fun exploreLibraryCta(l: AppLanguage) = pick(l, "TEROKAI PUSTAKA WINDOWS", "EXPLORE WINDOWS LIBRARY")
    fun runtimeLockedBadge(l: AppLanguage) = pick(l, "RUNTIME DIKUNCI", "RUNTIME LOCKED")
    fun runtimeReadyBadge(l: AppLanguage) = pick(l, "RUNTIME SEDIA", "RUNTIME READY")
}
