package de.quati.ogen.plugin.intern.validation

import de.quati.ogen.plugin.intern.oas.model.Schema

/**
 * Component schemas that include themselves, through `$ref`s and `allOf`, `anyOf` or `oneOf` members that apply to the
 * same value, directly or through other components (#163): no value can be checked against them, and the generator
 * can't resolve them. A reference inside `properties`, `items` and the like is a recursive type, which is fine. Each
 * cycle is reported once, starting at its component declared first; the message names the composition keywords on
 * the way, or `$ref` for a cycle of references alone.
 */
internal fun schemaCycleErrors(spec: ValidatedSpec): List<String> {
    val components = spec.api.components?.schemas.orEmpty()
    // The components each one includes, with the keyword it includes them through; a composition keyword wins over
    // `$ref` when both lead to the same one.
    val includes: Map<String, Map<String, String>> = components.mapValues { (_, schema) ->
        val edges = LinkedHashMap<String, String>()
        fun collect(schema: Schema, via: String?) {
            val obj = schema as? Schema.Obj ?: return
            obj.ref?.componentName("schemas")?.takeIf { it in components }?.let { target ->
                if (via != null || target !in edges) edges[target] = via ?: $$"$ref"
            }
            for ((keyword, members) in listOf("allOf" to obj.allOf, "anyOf" to obj.anyOf, "oneOf" to obj.oneOf))
                members.orEmpty().forEach { collect(it, keyword) }
        }
        collect(schema, via = null)
        edges
    }

    val reported = mutableSetOf<String>()
    return components.keys.mapNotNull { start ->
        if (start in reported) return@mapNotNull null
        val cycle = shortestPathBack(start, includes) ?: return@mapNotNull null
        reported += cycle
        val keywords = cycle.zipWithNext { from, to -> includes.getValue(from).getValue(to) }
        val via = keywords.filter { it != $$"$ref" }.distinct().ifEmpty { listOf($$"$ref") }
        "schema '$start' includes itself via ${via.joinToString(" and ")}: ${cycle.joinToString(" -> ")}"
    }
}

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
