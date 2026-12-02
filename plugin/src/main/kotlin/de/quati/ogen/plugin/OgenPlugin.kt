package de.quati.ogen.plugin

import de.quati.ogen.plugin.intern.OgenException
import de.quati.ogen.plugin.intern.model.config.Export
import de.quati.ogen.plugin.intern.tasks.Generator
import de.quati.ogen.plugin.intern.tasks.Validator
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.AttributeContainer
import org.gradle.api.attributes.Category
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.dsl.kotlinExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile


public class OgenPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val configBuilder = project.extensions.create("ogen", SpecsConfigBuilder::class.java)
        val multiplatform = when (project.kotlinExtension) {
            is KotlinMultiplatformExtension -> true
            is KotlinProjectExtension -> false
        }
        val mainName = if (multiplatform) "commonMain" else "main"
        val genDir = project.layout.buildDirectory.dir("generated/sources/ogen/src/$mainName/kotlin")
        // Not added to a source set of this module: another module compiles the exported code.
        val exportDirs = Export.entries.associateWith {
            project.layout.buildDirectory.dir("generated/sources/ogen/export/${it.dslName}/kotlin")
        }
        val importSources = mutableMapOf<Export, Configuration>()

        val ogenGenerate = project.tasks.register("ogenGenerate") { task ->
            task.notCompatibleWithConfigurationCache(CONFIGURATION_CACHE_INCOMPATIBILITY_REASON)
            task.outputs.dir(genDir)
            exportDirs.values.forEach { task.outputs.dir(it) }
            task.outputs.upToDateWhen { false }
            task.group = TASK_GROUP
            task.doLast {
                checkImports(configBuilder, importSources)
                // The generator deletes the files it doesn't write, but only runs with specs.
                if (!configBuilder.hasSpecs) {
                    (exportDirs.values + genDir).forEach { dir -> dir.get().asFile.deleteRecursively() }
                    return@doLast
                }
                val configs = configBuilder.build()
                Generator(
                    rootOutputDir = genDir.get().asFile.toPath(),
                    logger = it.logger,
                    multiplatform = multiplatform,
                    exportOutputDirs = exportDirs.mapValues { (_, dir) -> dir.get().asFile.toPath() },
                ).generate(configs = configs)
            }
        }

        // Registered whether the module exports or not, so that an import of a module that doesn't export resolves,
        // to nothing, and `ogenGenerate` of the importing module can report it, instead of Gradle picking another
        // variant or failing with "no matching variant". The artifact is a provider, read when an import resolves,
        // so it doesn't matter whether the exporting or the importing module is evaluated first.
        Export.entries.forEach { export ->
            project.configurations.consumable("ogenExport${export.capitalizedName}Elements") { configuration ->
                configuration.attributes { attributes -> attributes.exportAttributes(project, export) }
                val artifacts = project.provider {
                    if (export in configBuilder.exports) listOf(exportDirs.getValue(export).get()) else emptyList()
                }
                configuration.outgoing.artifacts(artifacts) { it.builtBy(ogenGenerate) }
            }
        }

        project.tasks.register("ogenValidate") { task ->
            task.notCompatibleWithConfigurationCache(CONFIGURATION_CACHE_INCOMPATIBILITY_REASON)
            task.group = TASK_GROUP
            task.doLast {
                if (!configBuilder.hasSpecs) return@doLast
                val configs = configBuilder.build()
                Validator(it.logger).validate(configs)
            }
        }

        project.afterEvaluate {
            val mainSourceSet = project.kotlinExtension.sourceSets.findByName(mainName)
            // Only the module's own code: the task's other outputs are the export directories.
            mainSourceSet?.kotlin?.srcDir(project.files(genDir).builtBy(ogenGenerate))

            configBuilder.imports.forEach { (export, paths) ->
                if (export == Export.ServerSpringV4 && multiplatform) throw OgenException(
                    "importServerSpringV4 compiles Spring code for the JVM, but '${project.path}' is a Kotlin " +
                            "Multiplatform module. Import the server code into a JVM module."
                )
                val scope = project.configurations.dependencyScope("ogenImport${export.capitalizedName}").get()
                paths.forEach { path ->
                    project.dependencies.add(scope.name, project.dependencies.project(mapOf("path" to path)))
                }
                val sources = project.configurations.resolvable("ogenImport${export.capitalizedName}Sources") {
                    it.extendsFrom(scope)
                    it.attributes { attributes -> attributes.exportAttributes(project, export) }
                }.get()
                importSources[export] = sources
                // So that ogenGenerate can check that the exported code exists.
                ogenGenerate.configure { it.dependsOn(sources) }
                // Gradle derives the dependency on the exporting module's `ogenGenerate` from the configuration.
                mainSourceSet?.kotlin?.srcDir(sources)
            }

            // Hibernate Validator reads the constraints of list items and map values, e.g. List<@Size String>,
            // from JVM type annotations, which the compiler only writes with this flag. Imported server code may
            // have such constraints; the flag is harmless without them.
            if (configBuilder.beanValidation || Export.ServerSpringV4 in configBuilder.imports)
                project.tasks.withType(KotlinJvmCompile::class.java).configureEach { task ->
                    task.compilerOptions.freeCompilerArgs.add(EMIT_JVM_TYPE_ANNOTATIONS)
                }
        }
    }

    /**
     * Fails if a module imports from one that doesn't export or has nothing to export, which would otherwise import
     * nothing silently and only show up as unresolved references.
     */
    private fun checkImports(configBuilder: SpecsConfigBuilder, importSources: Map<Export, Configuration>) {
        importSources.forEach { (export, sources) ->
            val exported = sources.incoming.artifacts.artifacts
                .mapNotNull { artifact ->
                    val path = (artifact.id.componentIdentifier as? ProjectComponentIdentifier)?.projectPath
                    path?.let { it to artifact.file }
                }
                .groupBy({ it.first }, { it.second })
            configBuilder.imports[export].orEmpty().forEach { path ->
                val dirs = exported[path] ?: throw OgenException(
                    "'$path' exports no ${export.dslName} code to import with import${export.capitalizedName}: " +
                            "set `export${export.capitalizedName} = true` in its `ogen {}`."
                )
                if (dirs.none { dir -> dir.walk().any { it.isFile } }) throw OgenException(
                    "'$path' exports no ${export.dslName} code to import with import${export.capitalizedName}: " +
                            "none of its specs has `${export.dslName} {}`."
                )
            }
        }
    }

    private companion object {
        private const val TASK_GROUP = "quati tools"
        private const val EMIT_JVM_TYPE_ANNOTATIONS = "-Xemit-jvm-type-annotations"
        private const val CONFIGURATION_CACHE_INCOMPATIBILITY_REASON =
            "ogen tasks capture Swagger model types incompatible with configuration cache serialization"

        /**
         * Which export a configuration carries. Internal to ogen and may change between versions, so the exporting
         * and the importing module need the same ogen version.
         */
        private val EXPORT_ATTRIBUTE = Attribute.of("de.quati.ogen.export", String::class.java)
        private const val EXPORT_CATEGORY = "de.quati.ogen.export"

        private fun AttributeContainer.exportAttributes(project: Project, export: Export) {
            // A category of its own, so that no library variant of the module matches an import.
            attribute(Category.CATEGORY_ATTRIBUTE, project.objects.named(Category::class.java, EXPORT_CATEGORY))
            attribute(EXPORT_ATTRIBUTE, export.dslName)
        }
    }
}
