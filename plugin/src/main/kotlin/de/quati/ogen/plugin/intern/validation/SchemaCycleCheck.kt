package de.quati.ogen.plugin.intern.validation

import de.quati.ogen.plugin.intern.model.RefString
import de.quati.ogen.plugin.intern.oas.model.Schema

/**
 * Component schemas that include themselves, through `$ref`s and `allOf` or `anyOf` members that apply to the same
 * value, directly or through other components (#163): the generator can't resolve them. A reference inside
 * `properties`, `items` and the like is a recursive type, which is fine. So are `oneOf` alternatives and those of an
 * `anyOf` with a `discriminator`: a parent that lists its subtypes, which extend it with `allOf`, is common for
 * polymorphism, and the generator doesn't merge such alternatives.
 *
 * Each cycle is reported once, starting at its component declared first; the message names the composition keywords
 * on the way, or `$ref` for a cycle of references alone.
 */
internal fun schemaCycleErrors(spec: ValidatedSpec): List<String> {
    val components = spec.api.components?.schemas.orEmpty()
    val order = components.keys.withIndex().associate { it.value to it.index }
    // The components each one includes, with the keyword it includes them through. The first composition keyword
    // found wins, allOf before anyOf, and any composition keyword over `$ref`.
    val includes: Map<String, Map<String, String>> = components.mapValues { (_, schema) ->
        val edges = LinkedHashMap<String, String>()
        fun collect(schema: Schema, via: String?) {
            val obj = schema as? Schema.Obj ?: return
            obj.ref?.let { RefString.Schema.parse(it).componentName }?.takeIf { it in components }?.let { target ->
                val current = edges[target]
                if (current == null || (current == REF && via != null)) edges[target] = via ?: REF
            }
            obj.allOf.orEmpty().forEach { collect(it, "allOf") }
            if (obj.discriminator == null) obj.anyOf.orEmpty().forEach { collect(it, "anyOf") }
        }
        collect(schema, via = null)
        edges
    }

    val reported = mutableSetOf<List<String>>()
    return components.keys.mapNotNull { start ->
        val found = shortestPathBack(start, includes) ?: return@mapNotNull null
        // The same cycle, found from another of its components, starts at the one declared first.
        val nodes = found.dropLast(1)
        val first = nodes.indices.minBy { order.getValue(nodes[it]) }
        val cycle = (nodes.drop(first) + nodes.take(first)).let { it + it.first() }
        if (!reported.add(cycle)) return@mapNotNull null
        val keywords = cycle.zipWithNext { from, to -> includes.getValue(from).getValue(to) }
        val via = keywords.filter { it != REF }.distinct().ifEmpty { listOf(REF) }
        cycle to "schema '${cycle.first()}' includes itself via ${via.joinToString(" and ")}: ${cycle.joinToString(" -> ")}"
    }.sortedBy { order.getValue(it.first.first()) }.map { it.second }
}

private const val REF = $$"$ref"

/** The shortest way from [start] back to itself, both ends included, or null if there is none. */
private fun shortestPathBack(start: String, edges: Map<String, Map<String, String>>): List<String>? {
    val previous = mutableMapOf<String, String>()
    val queue = ArrayDeque(listOf(start))
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        for (next in edges[current].orEmpty().keys) {
            if (next == start) {
                val path = generateSequence(current) { if (it == start) null else previous[it] }.toList().reversed()
                return path + start
            }
            if (next !in previous) {
                previous[next] = current
                queue.addLast(next)
            }
        }
    }
    return null
}
