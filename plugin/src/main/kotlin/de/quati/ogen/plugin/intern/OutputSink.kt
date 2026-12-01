package de.quati.ogen.plugin.intern

import java.nio.file.Path
import kotlin.io.path.absolute
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText

/**
 * Where generated files go, one package directory at a time. [directory] is the package's path relative to the
 * output root, e.g. `com/example/gen/model`. Kept free of `java.nio` so that the generator also runs without a file
 * system (e.g. compiled to JavaScript for a browser playground).
 */
internal interface OutputSink {
    fun write(directory: String, fileName: String, content: String): DirectorySyncService.FileSyncType

    /** Deletes the files in [directory] that are not in [keep]; returns the names of the deleted ones. */
    fun deleteAllExcept(directory: String, keep: Set<String>): Set<String>
}

internal class FileSystemOutputSink(private val rootDir: Path) : OutputSink {
    override fun write(directory: String, fileName: String, content: String): DirectorySyncService.FileSyncType {
        val path = rootDir.resolve(directory).resolve(fileName).absolute()
        return if (path.exists()) {
            if (path.readText() == content) {
                DirectorySyncService.FileSyncType.UNCHANGED
            } else {
                path.writeText(content)
                DirectorySyncService.FileSyncType.UPDATED
            }
        } else {
            path.parent.createDirectories()
            path.writeText(content)
            DirectorySyncService.FileSyncType.CREATED
        }
    }

    override fun deleteAllExcept(directory: String, keep: Set<String>): Set<String> {
        val dir = rootDir.resolve(directory)
        // A package that never got a file has no directory, and so no stale files.
        if (!dir.exists()) return emptySet()
        val stale = dir.listDirectoryEntries().filter { it.isRegularFile() && it.name !in keep }
        stale.forEach { it.deleteExisting() }
        return stale.map { it.name }.toSet()
    }
}

/** Keeps the generated files in memory, keyed by their path relative to the output root. */
internal class InMemoryOutputSink : OutputSink {
    val files: MutableMap<String, String> = linkedMapOf()

    override fun write(directory: String, fileName: String, content: String): DirectorySyncService.FileSyncType {
        val previous = files.put("$directory/$fileName", content)
        return when (previous) {
            null -> DirectorySyncService.FileSyncType.CREATED
            content -> DirectorySyncService.FileSyncType.UNCHANGED
            else -> DirectorySyncService.FileSyncType.UPDATED
        }
    }

    override fun deleteAllExcept(directory: String, keep: Set<String>): Set<String> {
        val stale = files.keys.filter { it.substringBeforeLast('/') == directory && it.substringAfterLast('/') !in keep }
        stale.forEach { files.remove(it) }
        return stale.map { it.substringAfterLast('/') }.toSet()
    }
}
