package com.ntbridge.app.data.runtime

import com.ntbridge.app.core.NativeBridge
import com.ntbridge.app.data.model.CompatLevel
import com.ntbridge.app.data.model.CompatMatrixEntry
import com.ntbridge.app.data.model.ConsoleLogEntry
import com.ntbridge.app.data.model.LogSeverity
import com.ntbridge.app.data.model.RuntimePhase
import com.ntbridge.app.data.model.RuntimeStatusSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

/**
 * Controls the NTBridge runtime lifecycle and enforces the mandatory Windows-first lock gate:
 * the runtime CANNOT initialize until a verified image has been acquired inside NTBridge.
 */
class RuntimeController {

    private val _status = MutableStateFlow(RuntimeStatusSnapshot())
    val status: StateFlow<RuntimeStatusSnapshot> = _status.asStateFlow()

    private val _logs = MutableStateFlow<List<ConsoleLogEntry>>(emptyList())
    val logs: StateFlow<List<ConsoleLogEntry>> = _logs.asStateFlow()

    init {
        log(LogSeverity.INFO, "System", "NTBridge dimulakan dalam mod kotak pasir tanpa root.")
        log(LogSeverity.INFO, "Gate", "Runtime dikunci sehingga imej Windows rasmi dimuat turun & disahkan dalam aplikasi.")
    }

    fun log(severity: LogSeverity, subsystem: String, message: String) {
        val entry = ConsoleLogEntry(System.currentTimeMillis(), severity, subsystem, message)
        _logs.update { current -> (current + entry).takeLast(300) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun onVerifiedImageReady(label: String, path: String, format: String) {
        NativeBridge.setImageVerified(true, label)
        _status.update {
            it.copy(
                phase = RuntimePhase.IMAGE_READY_STOPPED,
                verifiedImageLabel = label,
                verifiedImagePath = path,
                verifiedImageFormat = format
            )
        }
        log(LogSeverity.INFO, "Image", "Imej disahkan dan didaftarkan: $label ($format).")
    }

    fun initializeRuntime(): Result<Unit> {
        val snap = _status.value
        if (snap.phase == RuntimePhase.LOCKED_NO_IMAGE || snap.verifiedImageLabel.isNullOrBlank()) {
            val msg = "Ditolak: Runtime kekal dikunci sebelum imej Windows dimuat turun & disahkan dalam NTBridge."
            log(LogSeverity.WARN, "KernelEngine", msg)
            return Result.failure(IllegalStateException(msg))
        }
        val st = NativeBridge.initKernel()
        if (st != 0 && NativeBridge.isLoaded) {
            val msg = "Kegagalan permulaan kernel NTBridge (NTSTATUS=0x${st.toUInt().toString(16)})."
            log(LogSeverity.ERROR, "KernelEngine", msg)
            return Result.failure(IllegalStateException(msg))
        }
        _status.update { it.copy(phase = RuntimePhase.RUNNING_COMPAT_SUBSET) }
        log(LogSeverity.INFO, "KernelEngine", "Enjin keserasian NT userspace diaktifkan (subset yang disokong).")
        return Result.success(Unit)
    }

    fun stopRuntime() {
        NativeBridge.shutdownKernel()
        _status.update {
            it.copy(
                phase = if (it.verifiedImageLabel != null) RuntimePhase.IMAGE_READY_STOPPED else RuntimePhase.LOCKED_NO_IMAGE
            )
        }
        log(LogSeverity.INFO, "KernelEngine", "Runtime dihentikan dengan selamat.")
    }

    fun inspectPeHeader(bytes: ByteArray): String {
        val jsonStr = NativeBridge.inspectPeJson(bytes)
        if (jsonStr != null) {
            val o = runCatching { JSONObject(jsonStr) }.getOrNull()
            if (o != null) {
                val summary = "${o.optString("arch")} | Seksyen: ${o.optInt("sections")} | Import: ${o.optInt("imports")} | ${o.optString("diagnostic")}"
                _status.update { it.copy(peInspectionSummary = summary) }
                log(LogSeverity.INFO, "PELoader", summary)
                return summary
            }
        }
        return "Native PE loader tidak tersedia pada JVM hos."
    }

    fun compatibilityMatrix(): List<CompatMatrixEntry> = listOf(
        CompatMatrixEntry("NTDLL", "NTSTATUS / Handle / Named Namespace", CompatLevel.IMPLEMENTED, "Refcounted userspace object table"),
        CompatMatrixEntry("NTDLL", "Event / Mutex / Semaphore / Timer", CompatLevel.IMPLEMENTED, "C++20 synchronization primitives"),
        CompatMatrixEntry("NTDLL", "Virtual Memory Pager (Runtime)", CompatLevel.PARTIAL, "Storage-backed paging + compression"),
        CompatMatrixEntry("Kernel32", "Process / Thread / TLS", CompatLevel.PARTIAL, "Logical lifecycle; POSIX exec planned"),
        CompatMatrixEntry("Kernel32", "Virtual Filesystem (C:, D:, E:)", CompatLevel.IMPLEMENTED, "App-private storage with traversal guard"),
        CompatMatrixEntry("Advapi32", "Virtual Registry (HKLM / HKCU)", CompatLevel.PARTIAL, "In-memory subset"),
        CompatMatrixEntry("PE Loader", "ARM64 PE32+ Header / Import / Reloc", CompatLevel.IMPLEMENTED, "Validator ready; W^X exec restricted"),
        CompatMatrixEntry("PE Loader", "x86 / x64 Translation", CompatLevel.UNSUPPORTED, "Zero CPU emulation policy"),
        CompatMatrixEntry("Graphics", "Vulkan Hardware Capability Probe", CompatLevel.IMPLEMENTED, "Real libvulkan.so detection"),
        CompatMatrixEntry("Graphics", "Direct3D (DXVK / vkd3d-proton)", CompatLevel.NOT_DEVELOPED, "Modular add-on planned (size limit)"),
        CompatMatrixEntry("GUI", "User32 / GDI Windowing", CompatLevel.NOT_DEVELOPED, "Requires compositor surface bridge"),
        CompatMatrixEntry("Audio", "WASAPI → AAudio / AudioTrack", CompatLevel.EXPERIMENTAL, "Android AudioManager probe active"),
        CompatMatrixEntry("VM", "Hardware Hypervisor (KVM / AVF)", CompatLevel.UNSUPPORTED, "Unavailable without root on retail SD870"),
    )
}
