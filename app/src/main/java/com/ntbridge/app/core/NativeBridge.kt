package com.ntbridge.app.core

/**
 * JNI bridge to the modular C++20 native core (`libntbridge_core.so`).
 * Safely degrades if loaded on a non-Android host JVM during unit tests.
 */
object NativeBridge {
    val isLoaded: Boolean = try {
        System.loadLibrary("ntbridge_core")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    fun probeHardwareJson(): String? = if (isLoaded) nativeProbeHardwareJson() else null
    fun initVMem(backingPath: String, quotaBytes: Long, writeBudgetBytes: Long): Int =
        if (isLoaded) nativeInitVMem(backingPath, quotaBytes, writeBudgetBytes) else -1
    fun vMemStatsJson(): String? = if (isLoaded) nativeVMemStatsJson() else null
    fun vMemAllocateTestRegion(sizeBytes: Long): Int =
        if (isLoaded) nativeVMemAllocateTestRegion(sizeBytes) else -1
    fun vMemCompressOne(): Int = if (isLoaded) nativeVMemCompressOne() else -1
    fun vMemEvictOne(): Int = if (isLoaded) nativeVMemEvictOne() else -1
    fun vMemUpdateQuota(quotaBytes: Long): Int =
        if (isLoaded) nativeVMemUpdateQuota(quotaBytes) else -1
    fun setImageVerified(verified: Boolean, label: String) {
        if (isLoaded) nativeSetImageVerified(verified, label)
    }
    fun initKernel(): Int = if (isLoaded) nativeInitKernel() else -1
    fun shutdownKernel() {
        if (isLoaded) nativeShutdownKernel()
    }
    fun inspectImageJson(path: String): String? = if (isLoaded) nativeInspectImageJson(path) else null
    fun inspectPeJson(bytes: ByteArray): String? = if (isLoaded) nativeInspectPeJson(bytes) else null

    private external fun nativeProbeHardwareJson(): String
    private external fun nativeInitVMem(backingPath: String, quotaBytes: Long, writeBudgetBytes: Long): Int
    private external fun nativeVMemStatsJson(): String
    private external fun nativeVMemAllocateTestRegion(sizeBytes: Long): Int
    private external fun nativeVMemCompressOne(): Int
    private external fun nativeVMemEvictOne(): Int
    private external fun nativeVMemUpdateQuota(quotaBytes: Long): Int
    private external fun nativeSetImageVerified(verified: Boolean, label: String)
    private external fun nativeInitKernel(): Int
    private external fun nativeShutdownKernel()
    private external fun nativeInspectImageJson(path: String): String
    private external fun nativeInspectPeJson(bytes: ByteArray): String
}
