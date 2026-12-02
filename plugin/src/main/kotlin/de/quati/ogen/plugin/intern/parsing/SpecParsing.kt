package de.quati.ogen.plugin.intern.parsing

import de.quati.ogen.plugin.intern.model.Component
import de.quati.ogen.plugin.intern.model.ComponentName
import de.quati.ogen.plugin.intern.model.Spec
import de.quati.ogen.plugin.intern.model.SpecSecurityContext
import de.quati.ogen.plugin.intern.model.config.SpecConfig
import de.quati.ogen.plugin.intern.oas.OasVersion
import de.quati.ogen.plugin.intern.oas.model.Components
import de.quati.ogen.plugin.intern.oas.model.OpenApi
import de.quati.ogen.plugin.intern.oas.model.Parameter
import de.quati.ogen.plugin.intern.oas.model.Paths
import de.quati.ogen.plugin.intern.oas.model.RefOr
import de.quati.ogen.plugin.intern.oas.model.Schema
import de.quati.ogen.plugin.intern.parsing.helper.ParserContext
import de.quati.ogen.plugin.intern.parsing.helper.SchemaLocation
import de.quati.ogen.plugin.intern.parsing.helper.longestCommonPrefix
import de.quati.ogen.plugin.EndpointInfo
import java.util.Collections
import java.util.IdentityHashMap

/** The spec as code generation needs it, from the bundled and migrated OAS model. */
internal fun OpenApi.parse(sourceVersion: OasVersion, config: SpecConfig): Spec =
    parseWithFindings(sourceVersion, config.operationIdGenerator).spec

/**
 * The parsed spec, and every `oneOf` with a discriminator the parser made untyped, by its schema object (compared by
 * identity), with the reason. Only what the parser reads counts: a `oneOf` no code is generated for has no tags.
 */
internal class ParsedSpec(val spec: Spec, val untypedOneOfs: List<UntypedOneOf>)

/** A `oneOf` with a discriminator that is untyped: its tags are unclear ([reason]), or [conflicts] with others'. */
internal class UntypedOneOf(val oneOf: ParsedOneOf, val reason: String?, val conflicts: List<TagConflict<ParsedOneOf>>)

internal fun OpenApi.parseWithFindings(
    sourceVersion: OasVersion,
    operationIdGenerator: ((EndpointInfo) -> String?)?,
): ParsedSpec {
    val first = parseOnce(sourceVersion, operationIdGenerator, conflictingOneOfs = emptySet())
    // A oneOf is parsed once per place: a media type of the components is read for every content that uses it.
    val seen = Collections.newSetFromMap(IdentityHashMap<Schema.Obj, Boolean>())
    val parsed = first.second.filter { seen.add(it.schema) }
    // Whether a oneOf's tags agree with the others' needs all of them; if some don't, the spec is parsed again.
    val conflicts = tagConflicts(parsed.mapNotNull { o -> (o.match as? DiscriminatedOneOf.Typed)?.let { o to it } })
    val spec = if (conflicts.isEmpty()) first.first else {
        val conflicting = Collections.newSetFromMap(IdentityHashMap<Schema.Obj, Boolean>())
        conflicts.keys.forEach { conflicting += it.schema }
        parseOnce(sourceVersion, operationIdGenerator, conflicting).first
    }
    val untyped = parsed.mapNotNull { o ->
        when (val match = o.match) {
            is DiscriminatedOneOf.Untyped -> UntypedOneOf(o, match.reason, emptyList())
            is DiscriminatedOneOf.Typed -> conflicts[o]?.let { UntypedOneOf(o, null, it) }
        }
    }
    return ParsedSpec(spec, untyped)
}

private fun OpenApi.parseOnce(
    sourceVersion: OasVersion,
    operationIdGenerator: ((EndpointInfo) -> String?)?,
    conflictingOneOfs: Set<Schema.Obj>,
): Pair<Spec, List<ParsedOneOf>> {
    // Both sections are optional; a spec without one parses as if it were empty.
    val rawComponents = components ?: Components()
    val rawPaths = paths ?: Paths()
    val version = sourceVersion.toSpecVersion()

    val securityRequirementObjects = rawComponents.securitySchemes?.parse() ?: emptyMap()
    val defaultSecurity = object : SpecSecurityContext {
        override val securityRequirementObjects = securityRequirementObjects
    }.run { security.parse() }

    val parserContext = ParserContext(
        version = version,
        defaultSecurity = defaultSecurity,
        securityRequirementObjects = securityRequirementObjects,
        operationIdGenerator = operationIdGenerator,
        tagPathPrefixes = rawPaths.getTagPathPrefixes(),
        mediaTypes = rawComponents.mediaTypes ?: emptyMap(),
        parameters = rawComponents.parameters ?: emptyMap(),
        rawSchemas = rawComponents.schemas ?: emptyMap(),
        conflictingOneOfs = conflictingOneOfs,
    )

    rawComponents.checkSchemaNameCollisions()
    val spec = with(parserContext) {
        rawComponents.schemas?.entries?.forEach { (rawName, obj) ->
            val name = ComponentName.Schema.Root.parse(rawName)
            val location = SchemaLocation.Root(
                type = SchemaLocation.Root.Type.COMPONENTS_SCHEMA,
                name = name,
            )
            val schema = obj.parse(location = location)
            // A component that only refers to another schema is not registered under its own name
            if (schema is Component.Schema.Ref && !isSchemaRegistered(name))
                addSchemaAlias(name = name, ref = schema)
        }
        val components = rawComponents.parse()
        val paths = rawPaths.parse()
        Spec(
            version = version,
            paths = paths,
            components = components,
            security = defaultSecurity,
            multipartBodySchemas = getMultipartBodySchemas(),
        )
    }
    return spec.copy(
        components = spec.components.copy(
            schemas = parserContext.getSchemas(),
            schemaAliases = parserContext.getSchemaAliases(),
        ),
    ) to parserContext.getParsedOneOfs()
}

// References name a schema by its Kotlin name, so two schemas sharing one cannot be told apart
private fun Components.checkSchemaNameCollisions() {
    val collisions = schemas?.keys.orEmpty()
        .groupBy(ComponentName.Schema.Root::parse)
        .filterValues { it.size > 1 }
    if (collisions.isEmpty()) return
    error(collisions.entries.joinToString(separator = "\n") { (name, rawNames) ->
        "Schemas ${rawNames.joinToString { "'$it'" }} share the Kotlin name '$name'; rename all but one of them"
    })
}

context(_: ParserContext)
private fun Components.parse() = Spec.Components(
    schemas = emptyMap(), // ParserContext includes the actual schemas
    schemaAliases = emptyMap(), // ParserContext includes the actual schema aliases
    // swagger-parser dropped a parameter whose `in` is missing or none of the locations.
    parameters = parameters?.filterValues { it !is RefOr.Value || it.value.location != null }?.entries?.associate { (name, obj) ->
        val name = ComponentName.Parameter.parse(name)
        name to obj.parse(name = name)
    } ?: emptyMap(),
    response = responses?.entries?.associate { (name, obj) ->
        val name = ComponentName.Response.parse(name)
        name to obj.parse(name = name)
    } ?: emptyMap(),
    requestBody = requestBodies?.entries?.associate { (name, obj) ->
        val name = ComponentName.RequestBody.parse(name)
        name to obj.parse(name = name)
    } ?: emptyMap(),
)

internal fun OasVersion.toSpecVersion() = when (this) {
    OasVersion.V3_0 -> Spec.Version.V3_0
    OasVersion.V3_1 -> Spec.Version.V3_1
    OasVersion.V3_2 -> Spec.Version.V3_2
}

private fun Paths.getTagPathPrefixes() = pathItems.flatMap { (path, pathItem) ->
    pathItem.operations().map { (_, op) ->
        val tag = op.parseTag()
        tag to path
    }
}.groupingBy { it.first }.fold(
    initialValueSelector = { _, v -> v.second }
) { _, a, b -> longestCommonPrefix(a, b.second) }
