package de.quati.ogen.plugin.intern

import com.squareup.kotlinpoet.FileSpec
import de.quati.kotlin.util.poet.PackageName
import org.slf4j.Logger
import java.nio.file.Path

internal class DirectorySyncService(
    private val sink: OutputSink,
    private val packageName: PackageName,
    private val logger: Logger,
) {
    constructor(rootDir: Path, packageName: PackageName, logger: Logger) :
            this(sink = FileSystemOutputSink(rootDir), packageName = packageName, logger = logger)

    private val outDir = packageName.parts.joinToString("/")
    private var filesCreated = mutableSetOf<String>()
    private var filesUpdated = mutableSetOf<String>()
    private var filesUnchanged = mutableSetOf<String>()
    private var filesDeleted = mutableSetOf<String>()

    fun sync(relativePath: String, content: String) {
        checkFileName(relativePath)
        when (sink.write(directory = outDir, fileName = relativePath, content = content)) {
            FileSyncType.UNCHANGED -> filesUnchanged.add(relativePath)
            FileSyncType.UPDATED -> filesUpdated.add(relativePath)
            FileSyncType.CREATED -> filesCreated.add(relativePath)
        }
    }

    fun sync(
        relativePath: String,
        content: FileSpec,
    ) = sync(relativePath = relativePath, content = content.toString())

    fun sync(
        fileName: String,
        block: FileSpec.Builder.() -> Unit,
    ) {
        val fileSpec = FileSpec.builder(
            packageName = packageName.name,
            fileName = fileName,
        ).apply(block).build()
        sync(
            relativePath = fileName,
            content = fileSpec,
        )
    }

    private fun cleanup() {
        filesDeleted += sink.deleteAllExcept(directory = outDir, keep = filesCreated + filesUpdated + filesUnchanged)

        fun Set<*>.printSize() = size.toString().padStart(3)
        logger.info("package '$packageName' synced:")
        logger.info("   #files unchanged = ${filesUnchanged.printSize()}")
        logger.info("   #files created   = ${filesCreated.printSize()}")
        logger.info("   #files updated   = ${filesUpdated.printSize()}")
        logger.info("   #files deleted   = ${filesDeleted.printSize()}")
        logger.info("")
    }

    /** Files are written directly into the package directory, never above or below it. */
    private fun checkFileName(fileName: String) {
        if (fileName.isEmpty() || '/' in fileName || '\\' in fileName || fileName == "." || fileName == "..")
            error("path '$fileName' is not in output directory '$outDir'")
    }

    enum class FileSyncType {
        UNCHANGED, UPDATED, CREATED
    }

    fun <T> use(block: (DirectorySyncService) -> T): T {
        val result = block(this)
        cleanup()
        return result
    }
}
