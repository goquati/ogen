package de.quati.ogen.plugin.intern.tasks

import de.quati.kotlin.util.poet.PackageName
import de.quati.ogen.plugin.intern.DirectorySyncService
import de.quati.ogen.plugin.intern.FileSystemOutputSink
import de.quati.ogen.plugin.intern.OgenException
import de.quati.ogen.plugin.intern.OutputSink
import de.quati.ogen.plugin.intern.codegen.CodeGenContext
import de.quati.ogen.plugin.intern.codegen.GlobalGenContext
import de.quati.ogen.plugin.intern.codegen.generator.sync
import de.quati.ogen.plugin.intern.codegen.util.syncModelUtils
import de.quati.ogen.plugin.intern.codegen.util.syncServerSpringV4Utils
import de.quati.ogen.plugin.intern.model.config.Export
import de.quati.ogen.plugin.intern.model.config.GeneratorConfig
import de.quati.ogen.plugin.intern.model.config.SpecConfigs
import org.slf4j.Logger
import java.nio.file.Path


internal class Generator(
    private val logger: Logger,
    private val sink: OutputSink,
    /** Whether the output is multiplatform common code rather than JVM code. */
    private val multiplatform: Boolean = false,
    /** Where the code of each exported generator goes, see [SpecConfigs.exports]. */
    private val exportSinks: Map<Export, OutputSink> = emptyMap(),
) {
    constructor(
        logger: Logger,
        rootOutputDir: Path,
        multiplatform: Boolean = false,
        exportOutputDirs: Map<Export, Path> = emptyMap(),
    ) : this(
        logger = logger,
        sink = FileSystemOutputSink(rootOutputDir),
        multiplatform = multiplatform,
        exportSinks = exportOutputDirs.mapValues { FileSystemOutputSink(it.value) },
    )

    fun generate(
        configs: SpecConfigs
    ) {
        checkServerSpringV4(configs)
        with(GlobalGenContext(specConfigs = configs, multiplatform = multiplatform)) {
            configs.specs.forEach { config ->
                Validator.validate(config = config, logger = logger)
                with(config.toCodeGenContext()) {
                    config.generatorConfigs.forEach { generatorConfig ->
                        generate(config = generatorConfig, configs = configs)
                    }
                }
            }

            syncModelUtils()
            // The server utils belong to the server code, and go where it goes.
            syncServerSpringV4Utils(sink = sinkFor(Export.ServerSpringV4, configs))
        }
        // E.g. the code of a generator that was exported in the previous run and isn't any more, or vice versa.
        (listOf(sink) + exportSinks.values).forEach { sink ->
            sink.deleteUnwritten().forEach { logger.info("deleted stale file '$it'") }
        }
    }

    /**
     * The Spring server is JVM code. In a multiplatform module everything goes to `commonMain`, where it doesn't
     * compile, so it can only be exported to a JVM module there (#165).
     */
    private fun checkServerSpringV4(configs: SpecConfigs) {
        if (!multiplatform || Export.ServerSpringV4 in configs.exports) return
        if (!configs.hasGeneratorConfig<GeneratorConfig.ServerSpringV4>()) return
        throw OgenException(
            "serverSpringV4 generates Spring code for the JVM, but this is a Kotlin Multiplatform module, where " +
                    "ogen generates into commonMain. Set `exportServerSpringV4 = true` in `ogen {}` and compile the " +
                    "server code in a JVM module with `ogen { importServerSpringV4(project(\"…\")) }`."
        )
    }

    private fun sinkFor(export: Export, configs: SpecConfigs): OutputSink =
        if (export !in configs.exports) sink
        else exportSinks[export] ?: error("no output for the exported ${export.dslName} code")

    context(_: CodeGenContext)
    private fun generate(config: GeneratorConfig, configs: SpecConfigs) {
        if (config.skipGeneration) return
        val sink = when (config) {
            is GeneratorConfig.Model -> sink
            is GeneratorConfig.ServerSpringV4 -> sinkFor(Export.ServerSpringV4, configs)
            is GeneratorConfig.ClientKtor -> sinkFor(Export.ClientKtor, configs)
        }
        directorySync(packageName = config.packageName, sink = sink) {
            when (config) {
                is GeneratorConfig.Model -> config.sync()
                is GeneratorConfig.ServerSpringV4 -> config.sync()
                is GeneratorConfig.ClientKtor -> config.sync()
            }
        }
    }

    fun directorySync(
        packageName: PackageName,
        sink: OutputSink = this.sink,
        block: DirectorySyncService.() -> Unit
    ) = DirectorySyncService(
        sink = sink,
        packageName = packageName,
        logger = logger,
    ).use(block)
}
