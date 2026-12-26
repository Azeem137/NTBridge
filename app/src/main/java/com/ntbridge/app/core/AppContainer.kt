package com.ntbridge.app.core

import android.content.Context
import com.ntbridge.app.data.catalogue.WindowsCatalogueRepository
import com.ntbridge.app.data.download.DownloadEngine
import com.ntbridge.app.data.drive.VirtualDriveManager
import com.ntbridge.app.data.hardware.HardwareBridgeEngine
import com.ntbridge.app.data.memory.VirtualMemoryRepository
import com.ntbridge.app.data.model.LogSeverity
import com.ntbridge.app.data.runtime.RuntimeController
import com.ntbridge.app.data.settings.SettingsRepository

/**
 * Lightweight manual dependency container (zero Hilt/Dagger runtime or APK size overhead).
 */
class AppContainer(context: Context) {
    private val appCtx = context.applicationContext

    val settingsRepository = SettingsRepository(appCtx)
    val catalogueRepository = WindowsCatalogueRepository()
    val runtimeController = RuntimeController()
    val hardwareEngine = HardwareBridgeEngine(appCtx)
    val driveManager = VirtualDriveManager(appCtx.filesDir)
    val memoryRepository = VirtualMemoryRepository(
        appPrivateDir = appCtx.filesDir,
        initialQuotaMb = settingsRepository.settings.value.pagingQuotaMb,
        initialWriteBudgetMb = settingsRepository.settings.value.writeBudgetMb
    )
    val downloadEngine = DownloadEngine(
        appPrivateDir = appCtx.filesDir,
        onImageVerified = { task ->
            runtimeController.onVerifiedImageReady(
                label = "${task.title} [${task.architecture.label}]",
                path = task.targetFilePath,
                format = task.targetFilePath.substringAfterLast('.').uppercase()
            )
        },
        onLog = { sub, msg ->
            runtimeController.log(LogSeverity.INFO, sub, msg)
        }
    )
}
