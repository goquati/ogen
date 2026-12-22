import de.quati.ogen.plugin.RuleSet
import de.quati.ogen.plugin.Severity
import de.quati.ogen.plugin.SpecsConfigBuilder
import de.quati.ogen.plugin.intern.OgenException
import de.quati.ogen.plugin.intern.tasks.Generator
import de.quati.ogen.plugin.intern.tasks.Validator
import de.quati.ogen.plugin.intern.validation.ValidatedSpec
import de.quati.ogen.plugin.intern.validation.unsupportedParameterStyleWarnings
import org.slf4j.LoggerFactory
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readText
import kotlin.io.path.walk
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The `style` and `explode` of parameters (#193). */
class TestParameterStyles {
    private val logger = LoggerFactory.getLogger(TestParameterStyles::class.java)

    private fun configs(server: Boolean) = SpecsConfigBuilder().apply {
        utilPackageName("de.quati.ogen.test.gen.util")
        add(packageName = "de.quati.ogen.test.gen") {
            specFile(TestParameterStyles::class.java.getResource("parameter-styles.yaml")!!.path)
            validator { rules(RuleSet.Lenient) { unsupportedParameterStyles = Severity.Error } }
            model {
                typeMapping(type = "string+date-time", clazz = "java.time.OffsetDateTime")
                schemaMapping(schema = "Owner", clazz = "com.example.Owner")
            }
            clientKtor {}
            if (server) serverSpringV4 {}
        }
    }.build()

    @Test
    fun `the client writes a parameter as its style says`() {
        val dir = createTempDirectory("test-parameter-styles")
        val client = try {
            Generator(rootOutputDir = dir, logger = logger).generate(configs = configs(server = false))
            dir.walk().single { "/client/" in it.toString() }.readText()
        } finally {
            dir.toFile().deleteRecursively()
        }
        listOf(
            """encodePathParameter("matrixId", matrixId, style = PathStyle.MATRIX)""",
            """encodePathParameter("ids", ids)""",
            """this.listParameter("form", form)""",
            """this.listParameter("comma", comma, delimiter = ListDelimiter.COMMA)""",
            """this.listParameter("pipe", pipe.value, delimiter = ListDelimiter.PIPE)""",
            """this.listParameter("space", space, delimiter = ListDelimiter.SPACE)""",
            """this.listParameter("exploded", exploded)""",
            """this.listHeader("X-Ids", xIds)""",
            """this.listCookie("cookieIds", cookieIds, explode = true)""",
            """this.cookie("cookieId", cookieId)""",
            // what has no style ogen writes is left to the caller, as a string
            """filter: String? = null""",
            """this.parameter("filter", filter)""",
            """nested: String? = null""",
            """encodePathParameter("point", point)""",
            // a class of `typeMapping` has no `value`
            """this.parameter("date", date.toString())""",
            """this.listParameter("dates", dates.map { it.toString() })""",
            """this.listParameter("owners", owners.map { it.value })""",
            """this.listCookie("rawIds", rawIds, explode = false, raw = true)""",
            """this.rawCookie("rawId", rawId)""",
        ).forEach { assertContains(client, it) }
    }

    @Test
    fun `styles the Spring server can not read are reported`() {
        val at = "in '/items/{matrixId}/{ids}:GET'"
        val end = "which the generated Spring server can't read"
        val spec = parsedSpec("parameter-styles")
        val server = ValidatedSpec(spec.api, spec.sourceVersion, spec.bundle, hasSpringServer = true)
        assertEquals(
            listOf(
                "path parameter 'point' in '/points/{point}:GET' is an object, $end",
                "cookie parameter 'rawIds' in '/points/{point}:GET' is an array in a cookie, $end",
                "path parameter 'matrixId' $at has style 'matrix', $end",
                "query parameter 'pipe' $at is an array with style 'pipeDelimited', $end",
                "query parameter 'space' $at is an array with style 'spaceDelimited', $end",
                "query parameter 'filter' $at is an object, $end",
                "query parameter 'optionalFilter' $at is an object, $end",
                "cookie parameter 'cookieIds' $at is an array in a cookie, $end",
            ),
            unsupportedParameterStyleWarnings(server),
        )
        assertEquals(emptyList(), unsupportedParameterStyleWarnings(spec))
    }

    @Test
    fun `the rule only runs for a spec with a Spring server`() {
        Validator(logger).validate(configs(server = false))
        assertFailsWith<OgenException> { Validator(logger).validate(configs(server = true)) }
    }
}
