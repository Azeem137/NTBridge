package com.ntbridge.app.data.model

/**
 * Strictly separated memory categories.
 * Physical RAM, Runtime allocated, Compressed, Storage-backed, and Virtual AS
 * are NEVER summed together and labeled as Physical RAM.
 */
data class MemoryTelemetry(
    val hostPhysicalRamBytes: Long = 0L,
    val hostAvailableRamBytes: Long = 0L,
    val runtimeAllocatedBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val storageBackedBytes: Long = 0L,
    val virtualAddressSpaceBytes: Long = 0L,
    val storageQuotaBytes: Long = 512L * 1024 * 1024,
    val totalBytesWritten: Long = 0L,
    val writeBudgetBytes: Long = 2L * 1024 * 1024 * 1024,
    val residentPages: Long = 0L,
    val compressedPages: Long = 0L,
    val backingPages: Long = 0L,
    val pageEvictions: Long = 0L,
    val pageRecoveries: Long = 0L,
    val lowSpaceWarning: Boolean = false,
    val writeBudgetReached: Boolean = false,
)

data class VirtualDrive(
    val letter: Char,
    val label: String,
    val hostPath: String,
    val usedBytes: Long,
    val freeBytes: Long,
    val fileCount: Int,
    val isMountedImage: Boolean = false,
    val mountedImageName: String? = null,
)

data class VirtualFileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)
