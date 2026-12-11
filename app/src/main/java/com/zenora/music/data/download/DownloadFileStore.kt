/*
 * ZENORA — GPL-3.0
 * The only place that touches the downloads directory. Kept free of Android
 * APIs (it receives a [java.io.File] root) so the atomic rename and cleanup
 * rules run in plain JVM tests.
 */
package com.zenora.music.data.download

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class DownloadFileStore @Inject constructor(
    @Named("downloadsRoot") private val root: File
) {

    fun root(): File = root

    fun finalFile(fileName: String): File = File(root, fileName)

    fun partFile(fileName: String): File = File(root, DownloadNaming.partName(fileName))

    fun ensureRoot(): File = root.apply { mkdirs() }

    fun exists(fileName: String): Boolean = finalFile(fileName).let { it.isFile && it.length() > 0 }

    fun openPart(fileName: String): OutputStream {
        ensureRoot()
        return BufferedOutputStream(FileOutputStream(partFile(fileName), false), BUFFER_BYTES)
    }

    /**
     * Moves the completed `.part` into place. `renameTo` is atomic on the same
     * filesystem; the copy fallback only exists for filesystems that refuse it.
     * Returns false when the part is missing or the move failed, so the caller
     * never records a DONE row for a partial file.
     */
    fun promote(fileName: String): Boolean {
        val part = partFile(fileName)
        if (!part.isFile || part.length() == 0L) return false
        val final = finalFile(fileName)
        if (final.exists() && !final.delete()) return false
        if (part.renameTo(final)) return true
        return runCatching {
            part.copyTo(final, overwrite = true)
            part.delete()
            final.isFile && final.length() > 0
        }.getOrDefault(false)
    }

    fun deleteFile(fileName: String) {
        partFile(fileName).delete()
        finalFile(fileName).delete()
    }

    /** Called on start-up: a `.part` left by a dead process is never resumable. */
    fun deletePartials(): Int {
        val parts = root.listFiles { file -> file.isFile && file.name.endsWith(".part") }
            ?: return 0
        return parts.count { it.delete() }
    }

    /** Removes every file belonging to one track id (final and partial). */
    fun deleteForTrack(trackId: String): Int {
        val prefix = DownloadNaming.baseName(trackId) + "."
        val matches = root.listFiles { file -> file.isFile && file.name.startsWith(prefix) }
            ?: return 0
        return matches.count { it.delete() }
    }

    fun totalBytes(): Long =
        root.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") }
            ?.sumOf { it.length() }
            ?: 0L

    private companion object {
        const val BUFFER_BYTES = 64 * 1024
    }
}
