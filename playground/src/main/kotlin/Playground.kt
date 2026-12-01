import de.quati.ogen.plugin.EndpointInfo
import de.quati.ogen.plugin.NameConvention
import de.quati.ogen.plugin.PlaygroundEntry
import de.quati.ogen.plugin.RuleSet
import de.quati.ogen.plugin.Severity
import de.quati.ogen.plugin.SpecsConfigBuilder
import de.quati.ogen.plugin.ValidatorRule
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.slf4j.Marker
import org.slf4j.event.Level
import org.slf4j.helpers.LegacyAbstractLogger
import org.slf4j.helpers.MessageFormatter
import org.teavm.jso.JSExport

/** Collects the warnings and errors the validator logs. */
private class CollectingLogger : LegacyAbstractLogger() {
    val messages = mutableListOf<Pair<Level, String>>()

    override fun getFullyQualifiedCallerName(): String? = null
    override fun isTraceEnabled() = false
    override fun isDebugEnabled() = false
    override fun isInfoEnabled() = false
    override fun isWarnEnabled() = true
    override fun isErrorEnabled() = true

    override fun handleNormalizedLoggingCall(
        level: Level, marker: Marker?, messagePattern: String?, arguments: Array<out Any?>?, throwable: Throwable?,
    ) {
        val message = MessageFormatter.basicArrayFormat(messagePattern, arguments).trim()
        if (message.isNotEmpty() && (level == Level.WARN || level == Level.ERROR)) messages += level to message
    }
}

/**
 * The generator options of the playground page, as JSON; each maps to a call of the `ogen {}` DSL, and what is
 * missing keeps the DSL default:
 * ```
 * {"multiplatform", "utilPackageName", "packageName", "beanValidation", "operationIdGenerator": template?,
 *  "validator": {"enabled", "ruleSet", "severities": {"unusedSchemas": "Off", …},
 *                "naming": {"schema": convention, …, "parameter": {"path": convention, …}}?},
 *  "model": {"postfix", "packageName"?, "skipGeneration"?, "typeMappings": [{"type", "clazz", "serializerObject"}],
 *            "schemaMappings": [{"schema", "clazz", "serializerObject"}]},
 *  "clientKtor": {"enabled", "postfix", "packageName"?},
 *  "serverSpringV4": {"enabled", "postfix", "packageName"?, "addOperationContext", "apiResponse", "contextIfAnySecurity"?}}
 * ```
 */
private class Options(private val json: JsonObject) {
    private fun JsonObject.obj(name: String) = get(name)?.jsonObject ?: JsonObject(emptyMap())
    private fun JsonObject.objOrNull(name: String) = get(name)?.takeIf { it is JsonObject }?.jsonObject
    private fun JsonObject.list(name: String) =
        (get(name) as? JsonArray)?.map { it.jsonObject }.orEmpty()
    private fun JsonObject.bool(name: String) = get(name)?.jsonPrimitive?.booleanOrNull
    private fun JsonObject.string(name: String) = get(name)?.takeIf { it is JsonPrimitive }?.jsonPrimitive?.contentOrNull

    val multiplatform = json.bool("multiplatform") ?: false
    val utilPackageName = json.string("utilPackageName") ?: "com.example.gen.util"
    val packageName = json.string("packageName") ?: "com.example.gen"

    /** The body of `add(packageName) { … }`. */
    fun configure(spec: SpecsConfigBuilder.SpecConfingBuilder) = with(spec) {
        json.bool("beanValidation")?.let { beanValidation = it }
        json.string("operationIdGenerator")?.let { template ->
            val generate = operationIdTemplate(template)
            operationIdGenerator { generate(it) }
        }
        val validator = json.obj("validator")
        validator {
            validator.bool("enabled")?.let { enabled = it }
            val ruleSet = when (validator.string("ruleSet")) {
                "Strict" -> RuleSet.Strict
                "Lenient" -> RuleSet.Lenient
                else -> RuleSet.Default
            }
            val severities = validator.obj("severities")
            rules(ruleSet) {
                severities.forEach { (rule, severity) ->
                    this[ValidatorRule.valueOf(rule.replaceFirstChar(Char::uppercaseChar))] =
                        Severity.valueOf(severity.jsonPrimitive.content)
                }
            }
            validator.objOrNull("naming")?.let { naming -> naming { configureNaming(naming) } }
        }
        val model = json.obj("model")
        model {
            model.string("postfix")?.let { postfix = it }
            model.string("packageName")?.let { packageName = it }
            model.bool("skipGeneration")?.let { skipGeneration = it }
            model.list("typeMappings").forEach {
                typeMapping(
                    type = it.string("type").orEmpty(),
                    clazz = it.string("clazz").orEmpty(),
                    serializerObject = it.string("serializerObject")?.takeIf(String::isNotBlank),
                )
            }
            model.list("schemaMappings").forEach {
                schemaMapping(
                    schema = it.string("schema").orEmpty(),
                    clazz = it.string("clazz").orEmpty(),
                    serializerObject = it.string("serializerObject")?.takeIf(String::isNotBlank),
                )
            }
        }
        val client = json.obj("clientKtor")
        if (client.bool("enabled") != false) clientKtor {
            client.string("postfix")?.let { postfix = it }
            client.string("packageName")?.let { packageName = it }
        }
        val server = json.obj("serverSpringV4")
        if (server.bool("enabled") != false) serverSpringV4 {
            server.string("postfix")?.let { postfix = it }
            server.string("packageName")?.let { packageName = it }
            server.bool("addOperationContext")?.let { addOperationContext = it }
            server.bool("apiResponse")?.let { apiResponse = it }
            server.string("contextIfAnySecurity")?.let { contextIfAnySecurity(it) }
        }
    }

    private fun SpecsConfigBuilder.SpecConfingBuilder.ValidatorConfig.Naming.configureNaming(naming: JsonObject) {
        naming.conventionOrNull("schema")?.let { schema = it }
        naming.conventionOrNull("property")?.let { property = it }
        naming.conventionOrNull("tag")?.let { tag = it }
        naming.conventionOrNull("operationId")?.let { operationId = it }
        naming.conventionOrNull("pathSegment")?.let { pathSegment = it }
        naming.conventionOrNull("pathExtension")?.let { pathExtension = it }
        naming.conventionOrNull("enumValue")?.let { enumValue = it }
        naming.objOrNull("parameter")?.let { parameter ->
            parameter {
                parameter.conventionOrNull("path")?.let { path = it }
                parameter.conventionOrNull("query")?.let { query = it }
                parameter.conventionOrNull("header")?.let { header = it }
                parameter.conventionOrNull("cookie")?.let { cookie = it }
            }
        }
    }

    /**
     * A naming convention: its name, or `{"name", "acronyms"?, "except"?: [names], "regex"?}` for
     * `NameConvention.CamelCase { acronyms = false; except("ID") }` and `NameConvention.RegexFormat("…") { … }`.
     */
    private fun JsonObject.conventionOrNull(key: String): NameConvention? {
        val value = get(key) ?: return null
        val config = value as? JsonObject ?: JsonObject(mapOf("name" to value))
        val acronyms = config.bool("acronyms")
        val except = (config["except"] as? JsonArray)?.map { it.jsonPrimitive.content }?.filter(String::isNotBlank)
            .orEmpty().toTypedArray()
        val configured = acronyms != null || except.isNotEmpty()
        return when (val name = config.string("name")) {
            "CamelCase" -> if (configured) NameConvention.CamelCase {
                acronyms?.let { this.acronyms = it }
                except(*except)
            } else NameConvention.CamelCase
            "PascalCase" -> if (configured) NameConvention.PascalCase {
                acronyms?.let { this.acronyms = it }
                except(*except)
            } else NameConvention.PascalCase
            "KebabCase" -> if (configured) NameConvention.KebabCase { except(*except) } else NameConvention.KebabCase
            "RegexFormat" -> NameConvention.RegexFormat(config.string("regex").orEmpty()) { except(*except) }
            "Any" -> NameConvention.Any
            else -> error("unknown naming convention '$name'")
        }
    }

    /**
     * The playground can't run Kotlin, so `operationIdGenerator { "…" }` takes a string template whose only
     * expressions are the [EndpointInfo] properties, optionally with `.lowercase()` / `.uppercase()`
     * (`.name.lowercase()` for the method), e.g. `"${it.method.name.lowercase()} ${it.relativePath}"`.
     */
    private fun operationIdTemplate(template: String): (EndpointInfo) -> String {
        val expression = Regex("""\$\{it\.(method(?:\.name)?|tag|path|relativePath)(\.lowercase\(\)|\.uppercase\(\))?}""")
        require('$' !in expression.replace(template, "")) {
            "operationIdGenerator: the playground only supports \${it.method}, \${it.tag}, \${it.path} and " +
                "\${it.relativePath} (optionally with .lowercase() or .uppercase()) in the template"
        }
        return { info ->
            expression.replace(template) {
                val value = when (it.groupValues[1]) {
                    "method", "method.name" -> info.method.name
                    "tag" -> info.tag
                    "path" -> info.path
                    else -> info.relativePath
                }
                when (it.groupValues[2]) {
                    ".lowercase()" -> value.lowercase()
                    ".uppercase()" -> value.uppercase()
                    else -> value
                }
            }
        }
    }
}

/**
 * Generates the code for a spec with the options of the page (see [Options]):
 * `{"files": {path: content}, "messages": [{level, text}], "error": text?}` as JSON.
 */
@JSExport
fun generate(spec: String, options: String): String {
    val logger = CollectingLogger()
    var error: String? = null
    val files = try {
        val opts = Options(Json.parseToJsonElement(options.ifBlank { "{}" }).jsonObject)
        PlaygroundEntry.generate(
            spec = spec,
            logger = logger,
            utilPackageName = opts.utilPackageName,
            packageName = opts.packageName,
            multiplatform = opts.multiplatform,
            configure = { opts.configure(this) },
        )
    } catch (e: Throwable) {
        error = e.message ?: e::class.simpleName
        emptyMap()
    }
    return buildJsonObject {
        putJsonObject("files") { files.forEach { (path, content) -> put(path, content) } }
        putJsonArray("messages") {
            logger.messages
                .filterNot { (_, text) -> text.endsWith("Issues:") }
                .forEach { (level, text) -> add(buildJsonObject { put("level", level.name); put("text", text) }) }
        }
        put("error", JsonPrimitive(error))
    }.toString()
}

fun main(args: Array<String>) {
    // For tests from the command line: generate the spec of the first argument and print the files.
    val spec = args.firstOrNull() ?: return
    println(generate(spec, args.getOrElse(1) { "{}" }))
}
