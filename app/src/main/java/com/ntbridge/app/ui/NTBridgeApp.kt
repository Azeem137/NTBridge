package com.ntbridge.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ntbridge.app.core.AppContainer
import com.ntbridge.app.core.AppLanguage
import com.ntbridge.app.core.Strings
import com.ntbridge.app.data.model.ThemePreference
import com.ntbridge.app.ui.screens.DashboardScreen
import com.ntbridge.app.ui.screens.DownloadCenterScreen
import com.ntbridge.app.ui.screens.FirstRunWelcomeScreen
import com.ntbridge.app.ui.screens.HardwareExplorerScreen
import com.ntbridge.app.ui.screens.MemoryManagerScreen
import com.ntbridge.app.ui.screens.RuntimeConsoleScreen
import com.ntbridge.app.ui.screens.SettingsScreen
import com.ntbridge.app.ui.screens.VirtualDriveManagerScreen
import com.ntbridge.app.ui.screens.WindowsEnvironmentScreen
import com.ntbridge.app.ui.screens.WindowsLibraryScreen
import com.ntbridge.app.ui.theme.NTBridgeTheme

private enum class NTBridgeRoute(val icon: ImageVector) {
    WELCOME(Icons.Outlined.Window),
    LIBRARY(Icons.Outlined.Layers),
    DOWNLOADS(Icons.Outlined.Download),
    ENVIRONMENT(Icons.Outlined.Window),
    DASHBOARD(Icons.Outlined.Dashboard),
    HARDWARE(Icons.Outlined.Memory),
    MEMORY(Icons.Outlined.Storage),
    DRIVES(Icons.Outlined.Folder),
    CONSOLE(Icons.Outlined.Terminal),
    SETTINGS(Icons.Outlined.Settings),
}

private val PRIMARY_NAV = listOf(
    NTBridgeRoute.LIBRARY,
    NTBridgeRoute.DOWNLOADS,
    NTBridgeRoute.ENVIRONMENT,
    NTBridgeRoute.DASHBOARD,
    NTBridgeRoute.HARDWARE,
    NTBridgeRoute.MEMORY,
    NTBridgeRoute.DRIVES,
    NTBridgeRoute.CONSOLE,
    NTBridgeRoute.SETTINGS,
)

@Composable
fun NTBridgeApp(container: AppContainer) {
    val settings by container.settingsRepository.settings.collectAsState()
    val tasks by container.downloadEngine.tasks.collectAsState()
    val runtime by container.runtimeController.status.collectAsState()
    val logs by container.runtimeController.logs.collectAsState()
    val memory by container.memoryRepository.telemetry.collectAsState()

    val language = if (settings.languageCode == "en") AppLanguage.ENGLISH else AppLanguage.BAHASA_MELAYU
    var route by remember {
        mutableStateOf(if (settings.onboardingCompleted) NTBridgeRoute.DASHBOARD else NTBridgeRoute.WELCOME)
    }
    var hardwareRefreshKey by remember { mutableIntStateOf(0) }
    var driveRefreshKey by remember { mutableIntStateOf(0) }

    val hardware = remember(hardwareRefreshKey) { container.hardwareEngine.collectSnapshot() }
    val drives = remember(driveRefreshKey) { container.driveManager.listDrives() }
    val catalogue = remember { container.catalogueRepository.getAll() }
    val matrix = remember { container.runtimeController.compatibilityMatrix() }

    NTBridgeTheme(darkTheme = settings.theme == ThemePreference.DARK) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            val isTablet = maxWidth >= 600.dp

            val content: @Composable (Modifier) -> Unit = { mod ->
                Box(modifier = mod) {
                    when (route) {
                        NTBridgeRoute.WELCOME -> FirstRunWelcomeScreen(
                            language = language,
                            onExploreLibrary = {
                                container.settingsRepository.update { it.copy(onboardingCompleted = true) }
                                route = NTBridgeRoute.LIBRARY
                            },
                            onOpenDashboard = {
                                container.settingsRepository.update { it.copy(onboardingCompleted = true) }
                                route = NTBridgeRoute.DASHBOARD
                            }
                        )
                        NTBridgeRoute.LIBRARY -> WindowsLibraryScreen(
                            language = language,
                            items = catalogue,
                            onRequestDownload = { item, lang ->
                                val res = container.downloadEngine.enqueueFromCatalogue(item, lang)
                                if (res.isSuccess) {
                                    route = NTBridgeRoute.DOWNLOADS
                                    null
                                } else {
                                    res.exceptionOrNull()?.message
                                }
                            }
                        )
                        NTBridgeRoute.DOWNLOADS -> DownloadCenterScreen(
                            language = language,
                            tasks = tasks,
                            availableStorageBytes = container.downloadEngine.availableStorageBytes,
                            onPause = container.downloadEngine::pauseTask,
                            onResume = container.downloadEngine::startTask,
                            onCancel = container.downloadEngine::cancelTask,
                            onOpenLibrary = { route = NTBridgeRoute.LIBRARY }
                        )
                        NTBridgeRoute.ENVIRONMENT -> WindowsEnvironmentScreen(
                            language = language,
                            runtime = runtime,
                            matrix = matrix,
                            kvmStatus = hardware.kvmStatus,
                            onInitRuntime = { container.runtimeController.initializeRuntime().exceptionOrNull()?.message },
                            onStopRuntime = container.runtimeController::stopRuntime,
                            onRunArm64PeSelfTest = {
                                val synthetic = buildSyntheticArm64PeHeader()
                                container.runtimeController.inspectPeHeader(synthetic)
                            },
                            onOpenLibrary = { route = NTBridgeRoute.LIBRARY }
                        )
                        NTBridgeRoute.DASHBOARD -> DashboardScreen(
                            language = language,
                            hardware = hardware,
                            memory = memory,
                            runtime = runtime,
                            recentLogs = logs,
                            onOpenLibrary = { route = NTBridgeRoute.LIBRARY },
                            onOpenHardware = { route = NTBridgeRoute.HARDWARE },
                            onOpenMemory = { route = NTBridgeRoute.MEMORY },
                            onOpenDrives = { route = NTBridgeRoute.DRIVES },
                            onOpenConsole = { route = NTBridgeRoute.CONSOLE },
                            onRefresh = {
                                hardwareRefreshKey++
                                container.memoryRepository.refresh()
                            }
                        )
                        NTBridgeRoute.HARDWARE -> HardwareExplorerScreen(
                            language = language,
                            hw = hardware,
                            onRefresh = { hardwareRefreshKey++ }
                        )
                        NTBridgeRoute.MEMORY -> MemoryManagerScreen(
                            language = language,
                            telemetry = memory,
                            currentQuotaMb = settings.pagingQuotaMb,
                            onUpdateQuotaMb = { q ->
                                container.settingsRepository.update { it.copy(pagingQuotaMb = q) }
                                container.memoryRepository.updateQuotaMb(q)
                            },
                            onAllocateTestBlock = { container.memoryRepository.allocateTestPageBlock() },
                            onCompressPage = { container.memoryRepository.compressInactivePage() },
                            onEvictPage = { container.memoryRepository.evictPageToBackingStore() },
                            onRefresh = { container.memoryRepository.refresh() }
                        )
                        NTBridgeRoute.DRIVES -> VirtualDriveManagerScreen(
                            language = language,
                            drives = drives,
                            listFiles = { letter -> container.driveManager.listFiles(letter) },
                            onCreateFolder = { letter, name ->
                                container.driveManager.createFolder(letter, name)
                                driveRefreshKey++
                            },
                            onDeleteEntry = { letter, path ->
                                container.driveManager.deleteEntry(letter, path)
                                driveRefreshKey++
                            },
                            onRefresh = { driveRefreshKey++ }
                        )
                        NTBridgeRoute.CONSOLE -> RuntimeConsoleScreen(
                            language = language,
                            logs = logs,
                            onClear = container.runtimeController::clearLogs
                        )
                        NTBridgeRoute.SETTINGS -> SettingsScreen(
                            language = language,
                            settings = settings,
                            onUpdateSettings = container.settingsRepository::update
                        )
                    }
                }
            }

            if (isTablet) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        PRIMARY_NAV.forEach { dest ->
                            NavigationRailItem(
                                selected = route == dest,
                                onClick = { route = dest },
                                icon = { Icon(dest.icon, contentDescription = null) },
                                label = {
                                    Text(
                                        routeLabel(dest, language),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                    content(Modifier.weight(1f).fillMaxSize())
                }
            } else {
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            listOf(
                                NTBridgeRoute.LIBRARY,
                                NTBridgeRoute.DOWNLOADS,
                                NTBridgeRoute.ENVIRONMENT,
                                NTBridgeRoute.DASHBOARD,
                                NTBridgeRoute.SETTINGS
                            ).forEach { dest ->
                                NavigationBarItem(
                                    selected = route == dest,
                                    onClick = { route = dest },
                                    icon = { Icon(dest.icon, contentDescription = null) },
                                    label = {
                                        Text(
                                            routeLabel(dest, language),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    content(Modifier.fillMaxSize().padding(innerPadding))
                }
            }
        }
    }
}

private fun routeLabel(route: NTBridgeRoute, l: AppLanguage): String = when (route) {
    NTBridgeRoute.WELCOME -> "NTBridge"
    NTBridgeRoute.LIBRARY -> Strings.navLibrary(l)
    NTBridgeRoute.DOWNLOADS -> Strings.navDownloads(l)
    NTBridgeRoute.ENVIRONMENT -> Strings.navEnvironment(l)
    NTBridgeRoute.DASHBOARD -> Strings.navDashboard(l)
    NTBridgeRoute.HARDWARE -> Strings.navHardware(l)
    NTBridgeRoute.MEMORY -> Strings.navMemory(l)
    NTBridgeRoute.DRIVES -> Strings.navDrives(l)
    NTBridgeRoute.CONSOLE -> Strings.navConsole(l)
    NTBridgeRoute.SETTINGS -> Strings.navSettings(l)
}

/**
 * Generates a minimal valid ARM64 PE32+ header in memory solely for exercising the C++20 PE validator.
 */
private fun buildSyntheticArm64PeHeader(): ByteArray {
    val b = ByteArray(0x300)
    b[0] = 'M'.code.toByte()
    b[1] = 'Z'.code.toByte()
    val peOff = 0x80
    b[0x3C] = peOff.toByte()
    b[peOff] = 'P'.code.toByte()
    b[peOff + 1] = 'E'.code.toByte()
    // IMAGE_FILE_MACHINE_ARM64 = 0xAA64
    b[peOff + 4] = 0x64.toByte()
    b[peOff + 5] = 0xAA.toByte()
    // 1 section
    b[peOff + 6] = 1
    // SizeOfOptionalHeader = 240
    b[peOff + 20] = 240.toByte()
    val opt = peOff + 24
    // PE32+ magic = 0x020B
    b[opt] = 0x0B
    b[opt + 1] = 0x02
    return b
}
