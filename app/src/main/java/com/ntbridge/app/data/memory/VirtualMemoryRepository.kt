package com.ntbridge.app.data.memory

import com.ntbridge.app.core.NativeBridge
import com.ntbridge.app.data.model.MemoryTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/**
 * Coordinates the native C++20 Storage-Backed Virtual Memory Engine.
 * Strictly separates Physical RAM, Runtime memory, Compressed, Storage-backed, and Virtual AS.
 */
class VirtualMemoryRepository(
    appPrivateDir: File,
    initialQuotaMb: Int,
    initialWriteBudgetMb: Int,
) {
    private val backingFile = File(appPrivateDir, "vmem_backing_store.bin")
    private val _telemetry = MutableStateFlow(MemoryTelemetry())
    val telemetry: StateFlow<MemoryTelemetry> = _telemetry.asStateFlow()

    init {
        NativeBridge.initVMem(
            backingPath = backingFile.absolutePath,
            quotaBytes = initialQuotaMb.toLong() * 1024L * 1024L,
            writeBudgetBytes = initialWriteBudgetMb.toLong() * 1024L * 1024L
        )
        refresh()
    }

    fun refresh() {
        val json = NativeBridge.vMemStatsJson()?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return
        _telemetry.value = MemoryTelemetry(
            hostPhysicalRamBytes = json.optLong("hostPhysicalRamBytes", 0L),
            hostAvailableRamBytes = json.optLong("hostAvailableRamBytes", 0L),
            runtimeAllocatedBytes = json.optLong("runtimeAllocatedBytes", 0L),
            compressedBytes = json.optLong("compressedBytes", 0L),
            storageBackedBytes = json.optLong("storageBackedBytes", 0L),
            virtualAddressSpaceBytes = json.optLong("virtualAddressSpaceBytes", 0L),
            storageQuotaBytes = json.optLong("storageQuotaBytes", 512L * 1024 * 1024),
            totalBytesWritten = json.optLong("totalBytesWritten", 0L),
            writeBudgetBytes = json.optLong("writeBudgetBytes", 2L * 1024 * 1024 * 1024),
            residentPages = json.optLong("residentPages", 0L),
            compressedPages = json.optLong("compressedPages", 0L),
            backingPages = json.optLong("backingPages", 0L),
            pageEvictions = json.optLong("evictions", 0L),
            pageRecoveries = json.optLong("recoveries", 0L),
            lowSpaceWarning = json.optBoolean("lowSpaceWarning", false),
            writeBudgetReached = json.optBoolean("writeBudgetReached", false),
        )
    }

    fun allocateTestPageBlock(sizeBytes: Long = 64L * 1024L): Int {
        val st = NativeBridge.vMemAllocateTestRegion(sizeBytes)
        refresh()
        return st
    }

    fun compressInactivePage(): Int {
        val st = NativeBridge.vMemCompressOne()
        refresh()
        return st
    }

    fun evictPageToBackingStore(): Int {
        val st = NativeBridge.vMemEvictOne()
        refresh()
        return st
    }

    fun updateQuotaMb(quotaMb: Int) {
        NativeBridge.vMemUpdateQuota(quotaMb.toLong() * 1024L * 1024L)
        refresh()
    }
}
