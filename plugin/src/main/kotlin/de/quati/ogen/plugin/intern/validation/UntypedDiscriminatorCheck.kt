package de.quati.ogen.plugin.intern.validation

import de.quati.ogen.plugin.intern.oas.model.Schema
import de.quati.ogen.plugin.intern.parsing.ParsedOneOf
import de.quati.ogen.plugin.intern.parsing.parseWithFindings
import java.util.IdentityHashMap

/**
 * `oneOf`s with a discriminator that become an untyped value (`JsonElement`) instead of a sealed interface, with the
 * reason. The parser decides, so only what code is generated for is reported; the walk only names each place.
 */
internal fun untypedDiscriminatorWarnings(spec: ValidatedSpec): List<String> {
    // Operation IDs don't change which schemas are read. A spec the parser can't read gets no warnings here: code
    // generation reports it.
    val parsed = try {
        spec.api.parseWithFindings(spec.sourceVersion, operationIdGenerator = null)
    } catch (_: Exception) {
        return emptyList()
    }
    val locations = IdentityHashMap<Schema.Obj, String>()
    spec.walkSchemas { node -> locations.putIfAbsent(node.migrated, node.location) }
    fun ParsedOneOf.location() = locations[schema] ?: name.toString()

    return parsed.untypedOneOfs.map { untyped ->
        val reason = untyped.reason ?: untyped.conflicts.joinToString("; ") { conflict ->
            val others = conflict.others.joinToString { (other, tag, property) ->
                "'$tag' (property '$property') in '${other.location()}'"
            }
            "schema '${conflict.targetName}' is tagged '${conflict.tag}' (property '${conflict.property}') here, " +
                "but $others"
        }
        "oneOf with discriminator in '${untyped.oneOf.location()}' becomes an untyped value (JsonElement): $reason"
    }
}
