package de.quati.ogen.plugin.intern.model.config

/**
 * A generator whose code can be exported: written to its own directory, not compiled by the module that generates it,
 * but by another module of the build that imports it.
 */
internal enum class Export(
    /** The name of the generator in the DSL, e.g. `serverSpringV4`. */
    val dslName: String,
) {
    ServerSpringV4("serverSpringV4"),
    ClientKtor("clientKtor");

    val capitalizedName: String get() = dslName.replaceFirstChar(Char::uppercaseChar)
}
