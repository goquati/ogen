import de.quati.ogen.plugin.NameConvention
import de.quati.ogen.plugin.RuleSet
import de.quati.ogen.plugin.SpecsConfigBuilder
import de.quati.ogen.plugin.intern.model.config.SpecConfigs
import de.quati.ogen.plugin.intern.tasks.Validator
import de.quati.ogen.plugin.intern.validation.ValidatedSpec
import de.quati.ogen.plugin.intern.OgenException
import org.slf4j.LoggerFactory
import org.slf4j.Marker
import org.slf4j.event.Level
import org.slf4j.helpers.LegacyAbstractLogger
import org.slf4j.helpers.MessageFormatter
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private val defaultLogger = LoggerFactory.getLogger("ValidatorTest")!!

/** Validates a spec from the test resources; every name format is Any, so only the check under test can fail. */
internal fun validatorConfigs(
    spec: String,
    validator: SpecsConfigBuilder.SpecConfingBuilder.ValidatorConfig.() -> Unit = {},
): SpecConfigs = SpecsConfigBuilder().apply {
    utilPackageName("de.quati.ogen.test.gen.util")
    add(packageName = "de.quati.ogen.test.gen") {
        specFile(Validator::class.java.getResource("/$spec.yaml")!!.path)
        model {}
        validator {
            naming {
                tag = NameConvention.Any
                operationId = NameConvention.Any
                property = NameConvention.Any
                schema = NameConvention.Any
                pathSegment = NameConvention.Any
                pathExtension = NameConvention.Any
                parameter {
                    path = NameConvention.Any
                    query = NameConvention.Any
                }
            }
            validator()
        }
    }
}.build()

/** The spec as the checks read it: parsed, migrated and bundled. */
internal fun parsedSpec(spec: String): ValidatedSpec {
    val result = validatorConfigs(spec).specs.single().oasParseResult
    val api = result.openApi ?: error("spec '$spec' does not parse: ${result.errors}")
    return ValidatedSpec(api, result.sourceVersion!!, result.bundle)
}

/** The same as [parsedSpec]: there is only one model now, with the types the spec declares. */
internal fun declaredTypesSpec(spec: String): ValidatedSpec = parsedSpec(spec)

/** The spec as the validator's messages name it. */
internal fun specName(spec: String) = "spec '${validatorConfigs(spec).specs.single().specName}'"

internal fun failedMessage(spec: String) = "Validation of the ${specName(spec)} failed."

internal fun errorsMessage(spec: String, count: Int) = "Found $count errors in the ${specName(spec)}."

/** Asserts that validation fails with [RuleSet.Strict], with at least [atLeast] errors. */
internal fun assertStrictFails(spec: String, atLeast: Int = 1) {
    val e = assertFailsWith<OgenException> { validate(spec) { rules(RuleSet.Strict) } }
    val count = Regex("Found (\\d+) errors in the .*\\.").matchEntire(e.message!!)?.groupValues?.get(1)?.toInt()
    assertTrue(count != null && count >= atLeast, e.message)
}

internal fun validate(
    spec: String,
    validator: SpecsConfigBuilder.SpecConfingBuilder.ValidatorConfig.() -> Unit = {},
) = Validator(defaultLogger).validate(validatorConfigs(spec, validator))

internal fun assertValidationFails(
    spec: String,
    message: String,
    validator: SpecsConfigBuilder.SpecConfingBuilder.ValidatorConfig.() -> Unit = {},
) {
    val e = assertFailsWith<OgenException> { validate(spec, validator = validator) }
    assertEquals(message, e.message)
}

/** Asserts the check's messages, and that validation fails on them. */
internal fun assertErrors(
    spec: String,
    check: (ValidatedSpec) -> List<String>,
    expected: List<String>,
    validator: SpecsConfigBuilder.SpecConfingBuilder.ValidatorConfig.() -> Unit = {},
    parse: (String) -> ValidatedSpec = ::parsedSpec,
) {
    assertEquals(expected, check(parse(spec)))
    assertValidationFails(spec, errorsMessage(spec, expected.size), validator)
}

/** Asserts the check's messages, and that validation fails on them only with [RuleSet.Strict]. */
internal fun assertWarnings(
    spec: String,
    check: (ValidatedSpec) -> List<String>,
    expected: List<String>,
    parse: (String) -> ValidatedSpec = ::parsedSpec,
) {
    assertEquals(expected, check(parse(spec)))
    validate(spec)
    assertStrictFails(spec, atLeast = expected.size)
}

/** Asserts that the check finds nothing and that the spec validates. */
internal fun assertPasses(spec: String, check: (ValidatedSpec) -> List<String>, parse: (String) -> ValidatedSpec = ::parsedSpec) {
    assertEquals(emptyList(), check(parse(spec)))
    validate(spec)
}

/** Keeps every log entry, to assert what the validator prints. */
internal class CapturingLogger : LegacyAbstractLogger() {
    val entries = mutableListOf<Pair<Level, String>>()

    fun at(level: Level) = entries.filter { it.first == level }.map { it.second }

    override fun getFullyQualifiedCallerName(): String? = null
    override fun handleNormalizedLoggingCall(
        level: Level, marker: Marker?, messagePattern: String?, arguments: Array<out Any?>?, throwable: Throwable?,
    ) {
        entries.add(level to MessageFormatter.basicArrayFormat(messagePattern, arguments))
    }

    override fun isTraceEnabled() = true
    override fun isDebugEnabled() = true
    override fun isInfoEnabled() = true
    override fun isWarnEnabled() = true
    override fun isErrorEnabled() = true
}
