package de.quati.ogen.plugin.intern.tasks

import de.quati.kotlin.util.poet.PackageName
import de.quati.ogen.plugin.intern.DirectorySyncService
import de.quati.ogen.plugin.intern.FileSystemOutputSink
import de.quati.ogen.plugin.intern.OutputSink
import de.quati.ogen.plugin.intern.codegen.CodeGenContext
import de.quati.ogen.plugin.intern.codegen.GlobalGenContext
import de.quati.ogen.plugin.intern.codegen.generator.sync
import de.quati.ogen.plugin.intern.codegen.util.syncModelUtils
import de.quati.ogen.plugin.intern.codegen.util.syncServerSpringV4Utils
import de.quati.ogen.plugin.intern.model.config.GeneratorConfig
import de.quati.ogen.plugin.intern.model.config.SpecConfigs
import org.slf4j.Logger
import java.nio.file.Path


internal class Generator(
    private val logger: Logger,
    private val sink: OutputSink,
    /** Whether the output is multiplatform common code rather than JVM code. */
    private val multiplatform: Boolean = false,
) {
    constructor(logger: Logger, rootOutputDir: Path, multiplatform: Boolean = false) :
            this(logger = logger, sink = FileSystemOutputSink(rootOutputDir), multiplatform = multiplatform)

    fun generate(
        configs: SpecConfigs
    ) {
        with(GlobalGenContext(specConfigs = configs, multiplatform = multiplatform)) {
            configs.specs.forEach { config ->
                Validator.validate(config = config, logger = logger)
                with(config.toCodeGenContext()) {
                    config.generatorConfigs.forEach { generatorConfig ->
                        generate(config = generatorConfig)
                    }
                }
            }

            syncModelUtils()
            syncServerSpringV4Utils()
        }
    }

    context(_: CodeGenContext)
    private fun generate(config: GeneratorConfig) {
        if (config.skipGeneration) return
        directorySync(packageName = config.packageName) {
            when (config) {
                is GeneratorConfig.Model -> config.sync()
                is GeneratorConfig.ServerSpringV4 -> config.sync()
                is GeneratorConfig.ClientKtor -> config.sync()
            }
        }
    }

    fun directorySync(
        packageName: PackageName,
        block: DirectorySyncService.() -> Unit
    ) = DirectorySyncService(
        sink = sink,
        packageName = packageName,
        logger = logger,
    ).use(block)
}