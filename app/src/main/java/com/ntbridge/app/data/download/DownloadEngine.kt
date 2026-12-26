package com.ntbridge.app.data.download

import com.ntbridge.app.data.model.CpuArch
import com.ntbridge.app.data.model.DownloadState
import com.ntbridge.app.data.model.DownloadTask
import com.ntbridge.app.data.model.WindowsCatalogueItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * In-app HTTPS-only Download Engine using built-in HttpsURLConnection (zero extra APK bloat).
 * - TLS-only validation (rejects cleartext HTTP).
 * - HTTP Range pause/resume & interrupted recovery.
 * - Real-time speed, progress & ETA calculation.
 * - SHA-256 verification before marking READY.
 * - Saves strictly inside NTBridge app-private storage.
 * - Never opens external browsers, download managers, or manual ISO imports.
 */
class DownloadEngine(
    private val appPrivateDir: File,
    private val onImageVerified: (DownloadTask) -> Unit,
    private val onLog: (String, String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val imagesDir = File(appPrivateDir, "windows_images").apply { mkdirs() }
    private val stateFile = File(appPrivateDir, "downloads_state.json")
    private val activeJobs = mutableMapOf<String, Job>()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(loadState())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    val availableStorageBytes: Long
        get() = runCatching { imagesDir.usableSpace }.getOrDefault(0L)

    /**
     * Enqueue a download ONLY for catalogue items with a verified official HTTPS URL.
     * Never accepts arbitrary user URLs, external imports, or non-HTTPS links.
     */
    fun enqueueFromCatalogue(item: WindowsCatalogueItem, language: String): Result<DownloadTask> {
        val url = item.officialHttpsUrl
        if (!item.sourceStatus.downloadableNow || url.isNullOrBlank()) {
            val msg = "Muat turun disekat: sumber rasmi Microsoft yang disahkan tidak tersedia untuk ${item.generation} ${item.edition} (${item.architecture.label})."
            onLog("DownloadEngine", msg)
            return Result.failure(IllegalStateException(msg))
        }
        if (!isOfficialHttpsUrl(url)) {
            val msg = "Sumber ditolak: hanya pautan HTTPS rasmi Microsoft dibenarkan."
            onLog("DownloadEngine", msg)
            return Result.failure(SecurityException(msg))
        }

        val ext = when {
            item.fileFormat.contains("ESD", true) -> "esd"
            item.fileFormat.contains("WIM", true) -> "wim"
            item.fileFormat.contains("VHDX", true) -> "vhdx"
            else -> "iso"
        }
        val taskId = "${item.id}-$language"
        val target = File(imagesDir, "$taskId.$ext")
        val existing = _tasks.value.firstOrNull { it.id == taskId }
        if (existing != null && existing.state == DownloadState.DOWNLOADING) {
            return Result.success(existing)
        }

        val task = DownloadTask(
            id = taskId,
            catalogueItemId = item.id,
            title = "${item.generation} ${item.edition} (${item.release})",
            architecture = item.architecture,
            language = language,
            sourceUrl = url,
            targetFilePath = target.absolutePath,
            expectedSha256 = item.expectedSha256,
            state = DownloadState.QUEUED,
            statusMessage = "Menunggu giliran muat turun"
        )
        upsert(task)
        startTask(task.id)
        return Result.success(task)
    }

    fun startTask(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (activeJobs[taskId]?.isActive == true) return
        if (!isOfficialHttpsUrl(task.sourceUrl)) {
            updateTask(taskId) { it.copy(state = DownloadState.FAILED, statusMessage = "URL tidak sah / bukan HTTPS rasmi") }
            return
        }

        activeJobs[taskId] = scope.launch {
            runCatching { executeDownload(task) }
                .onFailure { ex ->
                    if (isActive) {
                        onLog("DownloadEngine", "Ralat muat turun ${task.id}: ${ex.message}")
                        updateTask(taskId) {
                            it.copy(
                                state = DownloadState.FAILED,
                                speedBytesPerSec = 0L,
                                etaSeconds = 0L,
                                statusMessage = ex.message ?: "Ralat rangkaian"
                            )
                        }
                    }
                }
        }
    }

    fun pauseTask(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            if (it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED) {
                it.copy(state = DownloadState.PAUSED, speedBytesPerSec = 0L, etaSeconds = 0L, statusMessage = "Dijeda")
            } else it
        }
    }

    fun cancelTask(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        runCatching { File(task.targetFilePath + ".part").delete() }
        updateTask(taskId) {
            it.copy(
                state = DownloadState.CANCELLED,
                speedBytesPerSec = 0L,
                etaSeconds = 0L,
                statusMessage = "Dibatalkan"
            )
        }
    }

    fun removeTask(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        _tasks.update { list -> list.filterNot { it.id == taskId } }
        persistState()
    }

    private suspend fun executeDownload(initial: DownloadTask) {
        val partFile = File(initial.targetFilePath + ".part")
        val finalFile = File(initial.targetFilePath)
        var existingBytes = if (partFile.exists()) partFile.length() else 0L

        val conn = (URL(initial.sourceUrl).openConnection() as? HttpsURLConnection)
            ?: throw SecurityException("Sambungan TLS HTTPS diperlukan.")
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.instanceFollowRedirects = true
        if (existingBytes > 0L) {
            conn.setRequestProperty("Range", "bytes=$existingBytes-")
        }

        val code = conn.responseCode
        val resumed = (code == HttpURLConnection.HTTP_PARTIAL)
        if (!resumed && code != HttpURLConnection.HTTP_OK) {
            conn.disconnect()
            throw IllegalStateException("Pelayan mengembalikan HTTP $code")
        }
        if (!resumed) existingBytes = 0L

        val contentLen = conn.contentLengthLong
        val totalBytes = if (contentLen > 0) existingBytes + contentLen else 0L

        if (totalBytes > 0L && availableStorageBytes < (totalBytes - existingBytes + 64L * 1024 * 1024)) {
            conn.disconnect()
            throw IllegalStateException("Ruang storan tidak mencukupi.")
        }

        updateTask(initial.id) {
            it.copy(
                state = DownloadState.DOWNLOADING,
                bytesDownloaded = existingBytes,
                totalBytes = totalBytes,
                statusMessage = if (resumed) "Menyambung semula muat turun..." else "Memuat turun..."
            )
        }

        val buffer = ByteArray(32 * 1024)
        var downloaded = existingBytes
        var lastTick = System.currentTimeMillis()
        var bytesSinceTick = 0L

        conn.inputStream.use { input ->
            RandomAccessFile(partFile, "rw").use { raf ->
                if (resumed) raf.seek(existingBytes) else raf.setLength(0L)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    raf.write(buffer, 0, read)
                    downloaded += read
                    bytesSinceTick += read

                    val now = System.currentTimeMillis()
                    if (now - lastTick >= 400L) {
                        val speed = (bytesSinceTick * 1000L) / (now - lastTick).coerceAtLeast(1L)
                        val eta = if (speed > 0 && totalBytes > downloaded) (totalBytes - downloaded) / speed else 0L
                        updateTask(initial.id) {
                            it.copy(
                                bytesDownloaded = downloaded,
                                totalBytes = totalBytes,
                                speedBytesPerSec = speed,
                                etaSeconds = eta
                            )
                        }
                        lastTick = now
                        bytesSinceTick = 0L
                    }
                }
            }
        }
        conn.disconnect()

        // SHA-256 verification
        updateTask(initial.id) {
            it.copy(state = DownloadState.VERIFYING_SHA256, speedBytesPerSec = 0L, etaSeconds = 0L, statusMessage = "Mengesahkan SHA-256...")
        }
        val sha256 = computeSha256(partFile)
        val expected = initial.expectedSha256
        if (expected != null && !sha256.equals(expected, ignoreCase = true)) {
            partFile.delete()
            throw SecurityException("Pengesahan SHA-256 gagal. Fail dipadam untuk keselamatan.")
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            throw IllegalStateException("Gagal memuktamadkan imej dalam storan peribadi.")
        }

        val ready = _tasks.value.first { it.id == initial.id }.copy(
            bytesDownloaded = downloaded,
            totalBytes = downloaded,
            state = DownloadState.READY,
            statusMessage = "Disahkan (SHA-256: ${sha256.take(12)}…)"
        )
        upsert(ready)
        onLog("DownloadEngine", "Imej disahkan dan sedia: ${ready.title}")
        onImageVerified(ready)
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { fis ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun upsert(task: DownloadTask) {
        _tasks.update { list ->
            val idx = list.indexOfFirst { it.id == task.id }
            if (idx >= 0) list.toMutableList().apply { this[idx] = task } else listOf(task) + list
        }
        persistState()
    }

    private fun updateTask(id: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list -> list.map { if (it.id == id) transform(it) else it } }
        persistState()
    }

    private fun persistState() {
        runCatching {
            val arr = JSONArray()
            _tasks.value.forEach { t ->
                arr.put(JSONObject().apply {
                    put("id", t.id)
                    put("catalogueItemId", t.catalogueItemId)
                    put("title", t.title)
                    put("arch", t.architecture.name)
                    put("language", t.language)
                    put("sourceUrl", t.sourceUrl)
                    put("targetFilePath", t.targetFilePath)
                    put("expectedSha256", t.expectedSha256 ?: JSONObject.NULL)
                    put("bytesDownloaded", t.bytesDownloaded)
                    put("totalBytes", t.totalBytes)
                    put("state", t.state.name)
                    put("statusMessage", t.statusMessage)
                })
            }
            stateFile.writeText(arr.toString())
        }
    }

    private fun loadState(): List<DownloadTask> = runCatching {
        if (!stateFile.exists()) return emptyList()
        val arr = JSONArray(stateFile.readText())
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    DownloadTask(
                        id = o.getString("id"),
                        catalogueItemId = o.getString("catalogueItemId"),
                        title = o.getString("title"),
                        architecture = CpuArch.valueOf(o.getString("arch")),
                        language = o.getString("language"),
                        sourceUrl = o.getString("sourceUrl"),
                        targetFilePath = o.getString("targetFilePath"),
                        expectedSha256 = if (o.isNull("expectedSha256")) null else o.getString("expectedSha256"),
                        bytesDownloaded = o.optLong("bytesDownloaded", 0L),
                        totalBytes = o.optLong("totalBytes", 0L),
                        state = DownloadState.valueOf(o.getString("state")),
                        statusMessage = o.optString("statusMessage", "")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    companion object {
        private val ALLOWED_HOSTS = setOf(
            "microsoft.com",
            "download.microsoft.com",
            "software.download.prss.microsoft.com",
            "software-static.download.prss.microsoft.com",
        )

        fun isOfficialHttpsUrl(rawUrl: String): Boolean {
            return runCatching {
                val u = URL(rawUrl)
                if (!u.protocol.equals("https", ignoreCase = true)) return false
                val host = u.host.lowercase()
                ALLOWED_HOSTS.any { host == it || host.endsWith(".$it") }
            }.getOrDefault(false)
        }
    }
}
