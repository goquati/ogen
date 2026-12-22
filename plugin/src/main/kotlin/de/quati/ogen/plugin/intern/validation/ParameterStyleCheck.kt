package de.quati.ogen.plugin.intern.validation

import de.quati.ogen.plugin.intern.model.Endpoint
import de.quati.ogen.plugin.intern.model.ParameterStyle
import de.quati.ogen.plugin.intern.oas.model.Schema

private enum class ValueKind { SCALAR, ARRAY, OBJECT }

/**
 * Parameters written in a way the generated Spring server can't read: Spring would reject the request, or pass on a
 * value that isn't split. Only for a spec a Spring server is generated from; the Ktor client writes every style.
 */
internal fun unsupportedParameterStyleWarnings(spec: ValidatedSpec): List<String> {
    if (!spec.hasSpringServer) return emptyList()
    return spec.parameters().mapNotNull { node ->
        val parameter = node.parameter
        val type = Endpoint.Parameter.Type.entries.firstOrNull { it.name == parameter.location?.name }
            ?: return@mapNotNull null
        val style = ParameterStyle.of(parameter.style, type)
        val explode = parameter.explode ?: style.defaultExplode
        val kind = spec.valueKind(parameter.schema)
        val problem = when {
            kind == ValueKind.OBJECT -> "is an object"
            style == ParameterStyle.LABEL || style == ParameterStyle.MATRIX -> "has style '${style.value}'"
            kind != ValueKind.ARRAY -> null
            type == Endpoint.Parameter.Type.COOKIE -> "is an array in a cookie"
            style == ParameterStyle.DEEP_OBJECT -> "is an array with style '${style.value}'"
            !explode && (style == ParameterStyle.SPACE_DELIMITED || style == ParameterStyle.PIPE_DELIMITED) ->
                "is an array with style '${style.value}'"
            else -> null
        } ?: return@mapNotNull null
        "${type.name.lowercase()} parameter '${parameter.name}' in '${node.ownerLocation}' $problem, " +
            "which the generated Spring server can't read"
    }
}

/** What a value of [schema] is, through references and compositions; null if the schema leaves it open. */
private fun ValidatedSpec.valueKind(schema: Schema?, visited: Set<String> = emptySet()): ValueKind? {
    if (schema !is Schema.Obj) return null
    schema.ref?.componentName("schemas")?.let { name ->
        return if (name in visited) null else valueKind(api.components?.schemas?.get(name), visited + name)
    }
    val types = schema.declaredTypes - "null"
    return when {
        types.size > 1 -> null
        "array" in types -> ValueKind.ARRAY
        "object" in types || !schema.properties.isNullOrEmpty() -> ValueKind.OBJECT
        types.isNotEmpty() -> ValueKind.SCALAR
        else -> schema.compositionMembers
            .filterNot { it is Schema.Obj && it.declaredTypes == setOf("null") }
            .map { valueKind(it, visited) }
            .distinct().singleOrNull()
    }
}
