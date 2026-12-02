package de.quati.ogen.plugin.intern.validation

import de.quati.ogen.plugin.intern.parsing.DiscriminatedOneOf
import de.quati.ogen.plugin.intern.parsing.discriminatedOneOf
import de.quati.ogen.plugin.intern.parsing.helper.RawSchemas
import de.quati.ogen.plugin.intern.parsing.tagConflicts
import de.quati.ogen.plugin.intern.parsing.toSpecVersion

/**
 * Every `oneOf` with a discriminator that code generation makes an untyped value instead of a sealed interface, with
 * the reason. The parser decides by the same rules, and makes those of [tagConflicts] untyped with this list.
 */
internal fun ValidatedSpec.untypedDiscriminatedOneOfs(): List<Pair<SchemaNode, String>> {
    val context = RawSchemas(sourceVersion.toSpecVersion(), api.components?.schemas.orEmpty())
    val matches = mutableListOf<Pair<SchemaNode, DiscriminatedOneOf>>()
    walkSchemas { node ->
        // A schema inside `not` is never generated.
        if (node.isInsideNot) return@walkSchemas
        with(context) { node.migrated.discriminatedOneOf() }?.let { matches += node to it }
    }
    val typed = matches.mapNotNull { (node, match) -> (match as? DiscriminatedOneOf.Typed)?.let { node to it } }
    val conflicts = tagConflicts(typed) { it.location }
    return matches.mapNotNull { (node, match) ->
        when (match) {
            is DiscriminatedOneOf.Untyped -> node to match.reason
            is DiscriminatedOneOf.Typed -> conflicts[node]?.let { node to it }
        }
    }
}

/** `oneOf`s with a discriminator that become an untyped value (`JsonElement`) instead of a sealed interface. */
internal fun untypedDiscriminatorWarnings(spec: ValidatedSpec): List<String> =
    spec.untypedDiscriminatedOneOfs().map { (node, reason) ->
        "oneOf with discriminator in '${node.location}' becomes an untyped value (JsonElement): $reason"
    }
