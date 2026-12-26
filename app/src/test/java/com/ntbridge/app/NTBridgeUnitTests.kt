package com.ntbridge.app

import com.ntbridge.app.data.catalogue.WindowsCatalogueRepository
import com.ntbridge.app.data.download.DownloadEngine
import com.ntbridge.app.data.drive.VirtualDriveManager
import com.ntbridge.app.data.model.CpuArch
import com.ntbridge.app.data.model.RuntimePhase
import com.ntbridge.app.data.runtime.RuntimeController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class NTBridgeUnitTests {

    @Test
    fun catalogueContainsAllRequestedGenerationsAndNoFakeUrls() {
        val repo = WindowsCatalogueRepository()
        val items = repo.getAll()
        val gens = repo.getGenerations()

        assertTrue(gens.contains("Windows 11"))
        assertTrue(gens.contains("Windows 10"))
        assertTrue(gens.contains("Windows 8.1"))
        assertTrue(gens.contains("Windows 8"))
        assertTrue(gens.contains("Windows 7"))
        assertTrue(gens.contains("Windows Vista"))
        assertTrue(gens.contains("Windows XP"))
        assertTrue(gens.contains("Windows Server"))

        // Strict honesty policy: never invent URLs or mark x86/x64 as native ARM64
        items.forEach { item ->
            if (!item.sourceStatus.downloadableNow) {
                assertTrue("Unavailable item must not carry a URL: ${item.id}", item.officialHttpsUrl == null)
            }
            if (item.architecture == CpuArch.X64 || item.architecture == CpuArch.X86) {
                assertFalse("${item.id} must not be marked native ARM64", item.architecture.nativeOnArm64)
            }
        }
    }

    @Test
    fun downloadEngineRejectsCleartextAndUnofficialHosts() {
        assertFalse(DownloadEngine.isOfficialHttpsUrl("http://download.microsoft.com/file.iso"))
        assertFalse(DownloadEngine.isOfficialHttpsUrl("https://evil-mirror.example.com/win11.iso"))
        assertTrue(DownloadEngine.isOfficialHttpsUrl("https://software.download.prss.microsoft.com/example.iso"))
    }

    @Test
    fun downloadEngineBlocksUnavailableCatalogueItems() {
        val tmp = createTempDirectory("ntbridge_dl").toFile()
        try {
            val engine = DownloadEngine(tmp, {}, { _, _ -> })
            val item = WindowsCatalogueRepository().getAll().first()
            val result = engine.enqueueFromCatalogue(item, "en-US")
            assertTrue(result.isFailure)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun runtimeGateRefusesInitializationBeforeVerifiedImage() {
        val controller = RuntimeController()
        assertEquals(RuntimePhase.LOCKED_NO_IMAGE, controller.status.value.phase)
        assertTrue(controller.initializeRuntime().isFailure)

        controller.onVerifiedImageReady("Windows 11 ARM64 (Test)", "/tmp/test.iso", "ISO 9660")
        assertEquals(RuntimePhase.IMAGE_READY_STOPPED, controller.status.value.phase)
        assertTrue(controller.initializeRuntime().isSuccess)
        assertEquals(RuntimePhase.RUNNING_COMPAT_SUBSET, controller.status.value.phase)

        controller.stopRuntime()
        assertEquals(RuntimePhase.IMAGE_READY_STOPPED, controller.status.value.phase)
    }

    @Test
    fun virtualDriveManagerCreatesDefaultsAndPreventsTraversal() {
        val tmp = createTempDirectory("ntbridge_drives").toFile()
        try {
            val mgr = VirtualDriveManager(tmp)
            val drives = mgr.listDrives().map { it.letter }
            assertEquals(listOf('C', 'D', 'E'), drives)
            assertTrue(mgr.createFolder('D', "Projects"))
            assertTrue(mgr.listFiles('D').any { it.name == "Projects" && it.isDirectory })
            assertTrue(mgr.listFiles('C', "../../etc").isEmpty())
            assertFalse(mgr.deleteEntry('C', "../../etc"))
        } finally {
            tmp.deleteRecursively()
        }
    }
}
