package com.ntbridge.app.data.model

enum class DownloadState {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    VERIFYING_SHA256,
    VALIDATING_IMAGE,
    READY,
    FAILED,
    CANCELLED,
}

data class DownloadTask(
    val id: String,
    val catalogueItemId: String,
    val title: String,
    val architecture: CpuArch,
    val language: String,
    val sourceUrl: String,
    val targetFilePath: String,
    val expectedSha256: String?,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = 0L,
    val state: DownloadState = DownloadState.QUEUED,
    val statusMessage: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)
