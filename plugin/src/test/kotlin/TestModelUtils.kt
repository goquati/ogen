import de.quati.ogen.plugin.SpecsConfigBuilder
import de.quati.ogen.plugin.intern.FileSystemOutputSink
import de.quati.ogen.plugin.intern.InMemoryOutputSink
import de.quati.ogen.plugin.intern.OutputSink
import de.quati.ogen.plugin.intern.tasks.Generator
import org.slf4j.LoggerFactory
import kotlin.io.path.exists
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `util/model/Serializer.kt` is only generated when a model needs a helper serializer (#155, #164). */
class TestModelUtils {
    private val logger = LoggerFactory.getLogger(TestModelUtils::class.java)!!
    private val serializerFile = "x/util/model/Serializer.kt"

    private fun spec(itemProperties: String) = """
        openapi: 3.1.0
        info: { title: t, version: 1.0.0 }
        paths: {}
        components:
          schemas:
            Item: { type: object, $itemProperties }
    """.trimIndent()

    /** All properties required: serialized by default, no helper needed. */
    private val plainSpec = spec("required: [id], properties: { id: { type: string } }")

    /** An optional property needs the `Option` helper serializer. */
    private val optionSpec = spec("properties: { id: { type: string } }")

    private fun generate(
        spec: String,
        sink: OutputSink = InMemoryOutputSink(),
        generators: SpecsConfigBuilder.SpecConfingBuilder.() -> Unit = { model() },
    ) = sink.also {
        val configs = SpecsConfigBuilder().apply {
            utilPackageName("x.util")
            add(packageName = "x") {
                specText(spec)
                generators()
            }
        }.build()
        Generator(logger = logger, sink = it).generate(configs)
    }

    @Test
    fun `a spec that needs a helper serializer gets Serializer kt`() {
        val files = (generate(optionSpec) as InMemoryOutputSink).files
        assertTrue(serializerFile in files)
        assertTrue("object Serializer {" in files.getValue(serializerFile))
    }

    @Test
    fun `a spec that needs no helper serializer gets no Serializer kt`() {
        val files = (generate(plainSpec) as InMemoryOutputSink).files
        assertTrue(files.keys.any { it.startsWith("x/model/") })
        assertFalse(serializerFile in files)
    }

    @Test
    fun `skipped models generate no Serializer kt`() {
        val files = (generate(optionSpec) { model { skipGeneration = true }; clientKtor() } as InMemoryOutputSink).files
        assertFalse(files.keys.any { it.startsWith("x/model/") || it.startsWith("x/util/model/") })
    }

    @Test
    fun `a Serializer kt that is no longer needed is deleted`() = TestGeneration.withTempDirectory { dir ->
        generate(optionSpec, sink = FileSystemOutputSink(dir))
        assertTrue(dir.resolve(serializerFile).exists())
        generate(plainSpec, sink = FileSystemOutputSink(dir))
        assertFalse(dir.resolve(serializerFile).exists())
        assertFalse(dir.resolve("x/util/model").exists())
    }
}
