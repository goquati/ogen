import de.quati.ogen.plugin.EndpointInfo
import de.quati.ogen.plugin.SpecsConfigBuilder
import de.quati.ogen.plugin.intern.tasks.Generator
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TestGeneration {
    companion object {
        private val logger = LoggerFactory.getLogger(TestGeneration::class.java)!!

        inline fun <T> withTempDirectory(prefix: String = "tmp", block: (Path) -> T): T {
            val dir = createTempDirectory(prefix)
            try {
                return block(dir)
            } finally {
                dir.toFile().deleteRecursively()
            }
        }

        private fun testClientGenSpec(
            spec: String,
            operationGenerationId: ((EndpointInfo) -> String?)? = null,
        ) {
            val group = "de.quati.ogen.test"
            val configs = SpecsConfigBuilder().apply {
                utilPackageName("$group.gen.util")
                add(packageName = "$group.gen") {
                    specFile(TestGeneration::class.java.getResource("$spec.yaml")!!.path)
                    // Tests of generation only; some specs, such as keycloak's, have errors the validator reports.
                    validator { enabled = false }
                    model {}
                    clientKtor {}
                    operationGenerationId?.also { gen ->
                        operationIdGenerator { gen(it) }
                    }
                }
            }.build()

            withTempDirectory(prefix = "test-oas-client-gen-spec") {
                Generator(
                    rootOutputDir = it,
                    logger = logger,
                ).generate(configs = configs)
            }
        }
    }

    @Test
    fun testClientGenSpecCompute() {
        testClientGenSpec("compute")
    }

    @Test
    fun testClientGenSpecIdentity() {
        testClientGenSpec("identity")
    }

    @Test
    fun testClientGenSpecImage() {
        testClientGenSpec("image")
    }

    @Test
    fun testClientGenSpecNetwork() {
        testClientGenSpec("network")
    }

    @Test
    fun testClientGenSpecStorage() {
        testClientGenSpec("storage")
    }

    @Test
    fun testClientKeycloak() {
        testClientGenSpec("keycloak-26.0.8") { info ->
            info.relativePath
                .replace("{", "")
                .replace("}", "")
                .replace("/", "_")
                .replace(":", "_")
                .let {  "${it}_${info.method.name.lowercase()}" }
        }
    }

    @Test
    fun testClientGenSpecWithoutSchemas() {
        testClientGenSpec("no-schemas")
    }

    @Test
    fun testClientGenSpecWithoutComponents() {
        testClientGenSpec("no-components")
    }

    @Test
    fun testClientGenSpecWithoutPaths() {
        testClientGenSpec("no-paths-3.1")
    }

    @Test
    fun testSchemaNameCollision() {
        val e = assertFailsWith<IllegalStateException> { testClientGenSpec("schema-name-collision") }
        assertEquals(
            "Schemas 'collision_name', 'CollisionName' share the Kotlin name 'CollisionName'; rename all but one of them",
            e.message,
        )
    }

    @Test
    fun testAllOfCycleDirect() {
        val e = assertFailsWith<IllegalArgumentException> { testClientGenSpec("allof-cycle-direct") }
        assertEquals("Schema 'SelfExtending' includes itself via allOf: SelfExtending -> SelfExtending", e.message)
    }

    @Test
    fun testAllOfCycleIndirect() {
        val e = assertFailsWith<IllegalArgumentException> { testClientGenSpec("allof-cycle-indirect") }
        assertEquals("Schema 'First' includes itself via allOf and anyOf: First -> Second -> First", e.message)
    }

    // The message names the alias the member refers to.
    @Test
    fun testAllOfCycleThroughAlias() {
        val e = assertFailsWith<IllegalArgumentException> { testClientGenSpec("allof-cycle-alias") }
        assertEquals("Schema 'Aliased' includes itself via allOf: Aliased -> Alias -> Aliased", e.message)
    }

    // A parent that lists its subtypes, which extend it, is polymorphism, not a cycle.
    @Test
    fun testPolymorphismIsNoCycle() {
        testClientGenSpec("schema-cycles-polymorphism")
    }
}
