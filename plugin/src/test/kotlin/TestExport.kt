import de.quati.ogen.plugin.SpecsConfigBuilder
import de.quati.ogen.plugin.intern.InMemoryOutputSink
import de.quati.ogen.plugin.intern.OgenException
import de.quati.ogen.plugin.intern.model.config.Export
import de.quati.ogen.plugin.intern.tasks.Generator
import org.slf4j.LoggerFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Exported generators write to their own output, which another module compiles (#176). */
class TestExport {
    private val logger = LoggerFactory.getLogger(TestExport::class.java)!!

    private val spec = """
        openapi: 3.1.0
        info: { title: t, version: 1.0.0 }
        tags: [{ name: items, description: Items. }]
        paths:
          /items:
            get:
              tags: [items]
              operationId: getItems
              responses:
                '200':
                  description: The items.
                  content:
                    application/json:
                      schema: { type: array, items: { ${'$'}ref: '#/components/schemas/Item' } }
        components:
          schemas:
            Item: { type: object, properties: { id: { type: string } } }
    """.trimIndent()

    private class Output(val main: InMemoryOutputSink, val exports: Map<Export, InMemoryOutputSink>) {
        fun packages(sink: InMemoryOutputSink) = sink.files.keys.map { it.substringBeforeLast('/') }.toSet()
    }

    private fun generate(
        multiplatform: Boolean = false,
        configure: SpecsConfigBuilder.() -> Unit = {},
        generators: SpecsConfigBuilder.SpecConfingBuilder.() -> Unit,
    ): Output {
        val configs = SpecsConfigBuilder().apply {
            utilPackageName("x.util")
            configure()
            add(packageName = "x") {
                specText(spec)
                generators()
            }
        }.build()
        val output = Output(main = InMemoryOutputSink(), exports = Export.entries.associateWith { InMemoryOutputSink() })
        Generator(logger = logger, sink = output.main, multiplatform = multiplatform, exportSinks = output.exports)
            .generate(configs)
        return output
    }

    @Test
    fun `without exports everything goes to the main output`() {
        val output = generate { model(); serverSpringV4(); clientKtor() }
        assertEquals(
            setOf("x/model", "x/server", "x/client", "x/util/model", "x/util/server/spring"),
            output.packages(output.main),
        )
        output.exports.values.forEach { assertTrue(it.files.isEmpty()) }
    }

    @Test
    fun `the server and its utils go to the server export`() {
        val output = generate(configure = { exportServerSpringV4 = true }) { model(); serverSpringV4(); clientKtor() }
        assertEquals(setOf("x/model", "x/client", "x/util/model"), output.packages(output.main))
        assertEquals(
            setOf("x/server", "x/util/server/spring"),
            output.packages(output.exports.getValue(Export.ServerSpringV4)),
        )
        assertTrue(output.exports.getValue(Export.ClientKtor).files.isEmpty())
    }

    @Test
    fun `the client goes to the client export`() {
        val output = generate(configure = { exportClientKtor = true }) { model(); clientKtor() }
        assertEquals(setOf("x/model", "x/util/model"), output.packages(output.main))
        assertEquals(setOf("x/client"), output.packages(output.exports.getValue(Export.ClientKtor)))
    }

    @Test
    fun `exported code uses only the public API of the models`() {
        val output = generate(configure = { exportServerSpringV4 = true; exportClientKtor = true }) {
            model(); serverSpringV4(); clientKtor()
        }
        // The model utils' Serializer object is internal to the exporting module.
        output.exports.values.flatMap { it.files.values }.forEach { content ->
            assertTrue("x.util.model" !in content, content)
        }
    }

    @Test
    fun `turning an export on or off leaves no stale code behind`() = TestGeneration.withTempDirectory { dir ->
        val main = dir.resolve("main")
        val export = dir.resolve("export")
        fun generate(exportClient: Boolean) {
            val configs = SpecsConfigBuilder().apply {
                utilPackageName("x.util")
                exportClientKtor = exportClient
                add(packageName = "x") { specText(spec); model(); clientKtor() }
            }.build()
            Generator(
                logger = logger,
                rootOutputDir = main,
                exportOutputDirs = mapOf(Export.ClientKtor to export),
            ).generate(configs)
        }
        fun files(root: java.nio.file.Path) = root.toFile().walk().filter { it.isFile }
            .map { it.relativeTo(root.toFile()).invariantSeparatorsPath }.toSet()

        generate(exportClient = false)
        assertEquals(setOf("x/client/ItemsApi.kt"), files(main).filter { "client" in it }.toSet())
        generate(exportClient = true)
        assertEquals(emptySet(), files(main).filter { "client" in it }.toSet())
        assertTrue(!main.resolve("x/client").toFile().exists())
        assertEquals(setOf("x/client/ItemsApi.kt"), files(export))
        generate(exportClient = false)
        assertEquals(emptySet(), files(export))
    }

    @Test
    fun `the server utils' bean is named after their package`() {
        val output = generate(configure = { exportServerSpringV4 = true }) { model(); serverSpringV4() }
        val config = output.exports.getValue(Export.ServerSpringV4).files
            .getValue("x/util/server/spring/OgenWebFluxConversionConfig.kt")
        assertTrue("@Configuration(\"x.util.server.spring.OgenWebFluxConversionConfig\")" in config, config)
    }

    @Test
    fun `the server in a multiplatform module needs the export`() {
        val e = assertFailsWith<OgenException> { generate(multiplatform = true) { model(); serverSpringV4() } }
        assertTrue("exportServerSpringV4 = true" in e.message!!, e.message)
    }

    @Test
    fun `a multiplatform module exports the server`() {
        val output = generate(multiplatform = true, configure = { exportServerSpringV4 = true }) {
            model(); serverSpringV4(); clientKtor()
        }
        assertEquals(setOf("x/model", "x/client", "x/util/model"), output.packages(output.main))
    }

    @Test
    fun `a multiplatform module without the server needs no export`() {
        generate(multiplatform = true) { model(); clientKtor() }
    }
}
