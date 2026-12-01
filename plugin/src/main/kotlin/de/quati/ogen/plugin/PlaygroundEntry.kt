package de.quati.ogen.plugin

import de.quati.ogen.plugin.intern.InMemoryOutputSink
import de.quati.ogen.plugin.intern.tasks.Generator
import org.slf4j.Logger

/**
 * Experimental: runs the generator on a spec given as text, without Gradle or a file system, for a browser
 * playground (TeaVM). [configure] is the body of `add(packageName) { … }` of the `ogen {}` DSL, without the spec.
 * Returns the generated files by their path.
 */
public object PlaygroundEntry {
    public fun generate(
        spec: String,
        logger: Logger,
        utilPackageName: String,
        packageName: String,
        multiplatform: Boolean,
        configure: SpecsConfigBuilder.SpecConfingBuilder.() -> Unit,
    ): Map<String, String> {
        val configs = SpecsConfigBuilder().apply {
            utilPackageName(utilPackageName)
            add(packageName = packageName) {
                specText(spec)
                configure()
            }
        }.build()
        val sink = InMemoryOutputSink()
        Generator(logger = logger, sink = sink, multiplatform = multiplatform).generate(configs = configs)
        return sink.files
    }
}
