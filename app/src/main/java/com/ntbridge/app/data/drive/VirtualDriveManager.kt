package com.ntbridge.app.data.drive

import android.os.StatFs
import com.ntbridge.app.data.model.VirtualDrive
import com.ntbridge.app.data.model.VirtualFileEntry
import java.io.File

/**
 * Userspace Virtual Drive Manager operating strictly inside NTBridge app-private storage.
 * Default layout: C: (Windows environment), D: (User data), E: (App storage).
 * Zero root required; never mounts Android system partitions.
 */
class VirtualDriveManager(private val appPrivateDir: File) {

    private val drivesRoot = File(appPrivateDir, "virtual_drives").apply { mkdirs() }
    private val labelsFile = File(drivesRoot, "labels.properties")
    private val labels = mutableMapOf(
        'C' to "Windows Environment",
        'D' to "User Data",
        'E' to "App Storage",
    )

    init {
        loadLabels()
        listOf('C', 'D', 'E').forEach { ensureDriveDir(it) }
    }

    fun listDrives(): List<VirtualDrive> {
        val driveLetters = drivesRoot.listFiles()
            ?.filter { it.isDirectory && it.name.length == 1 && it.name[0].isLetter() }
            ?.map { it.name[0].uppercaseChar() }
            ?.sorted()
            ?: listOf('C', 'D', 'E')

        return driveLetters.map { letter ->
            val dir = ensureDriveDir(letter)
            val statFs = runCatching { StatFs(dir.absolutePath) }.getOrNull()
            VirtualDrive(
                letter = letter,
                label = labels[letter] ?: "Drive $letter",
                hostPath = dir.absolutePath,
                usedBytes = dirSize(dir),
                freeBytes = statFs?.availableBytes ?: dir.usableSpace,
                fileCount = countFiles(dir)
            )
        }
    }

    fun createDrive(letter: Char, label: String): Result<VirtualDrive> {
        val upper = letter.uppercaseChar()
        if (upper !in 'A'..'Z') return Result.failure(IllegalArgumentException("Huruf pemacu tidak sah."))
        val dir = ensureDriveDir(upper)
        labels[upper] = label.ifBlank { "Drive $upper" }
        saveLabels()
        return Result.success(
            VirtualDrive(upper, labels.getValue(upper), dir.absolutePath, dirSize(dir), dir.usableSpace, countFiles(dir))
        )
    }

    fun updateLabel(letter: Char, newLabel: String) {
        val upper = letter.uppercaseChar()
        labels[upper] = newLabel.trim().ifBlank { "Drive $upper" }
        saveLabels()
    }

    fun listFiles(letter: Char, relativePath: String = ""): List<VirtualFileEntry> {
        val root = ensureDriveDir(letter.uppercaseChar()).canonicalFile
        val target = File(root, relativePath).canonicalFile
        if (!target.path.startsWith(root.path)) return emptyList() // Prevent traversal
        return target.listFiles()
            ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            ?.map {
                VirtualFileEntry(
                    name = it.name,
                    path = it.absolutePath.removePrefix(root.absolutePath).trimStart('/'),
                    isDirectory = it.isDirectory,
                    sizeBytes = if (it.isDirectory) 0L else it.length(),
                    lastModifiedMs = it.lastModified()
                )
            }
            .orEmpty()
    }

    fun createFolder(letter: Char, name: String): Boolean {
        val clean = name.replace(Regex("[/\\\\:*?\"<>|]"), "").trim()
        if (clean.isEmpty() || clean == "." || clean == "..") return false
        return File(ensureDriveDir(letter.uppercaseChar()), clean).mkdirs()
    }

    fun deleteEntry(letter: Char, relativePath: String): Boolean {
        val root = ensureDriveDir(letter.uppercaseChar()).canonicalFile
        val target = File(root, relativePath).canonicalFile
        if (target == root || !target.path.startsWith(root.path)) return false
        return target.deleteRecursively()
    }

    private fun ensureDriveDir(letter: Char): File =
        File(drivesRoot, letter.uppercaseChar().toString()).apply { mkdirs() }

    private fun dirSize(dir: File): Long =
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun countFiles(dir: File): Int =
        dir.walkTopDown().filter { it.isFile }.count()

    private fun saveLabels() {
        runCatching {
            labelsFile.writeText(labels.entries.joinToString("\n") { "${it.key}=${it.value}" })
        }
    }

    private fun loadLabels() {
        runCatching {
            if (!labelsFile.exists()) return
            labelsFile.readLines().forEach { line ->
                val idx = line.indexOf('=')
                if (idx == 1) {
                    labels[line[0].uppercaseChar()] = line.substring(idx + 1)
                }
            }
        }
    }
}
