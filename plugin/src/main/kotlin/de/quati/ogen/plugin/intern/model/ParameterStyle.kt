package de.quati.ogen.plugin.intern.model

/** How the value of a parameter is written, the `style` of a Parameter Object. */
internal enum class ParameterStyle(val value: String, private vararg val types: Endpoint.Parameter.Type) {
    FORM("form", Endpoint.Parameter.Type.QUERY, Endpoint.Parameter.Type.COOKIE),
    SPACE_DELIMITED("spaceDelimited", Endpoint.Parameter.Type.QUERY),
    PIPE_DELIMITED("pipeDelimited", Endpoint.Parameter.Type.QUERY),
    DEEP_OBJECT("deepObject", Endpoint.Parameter.Type.QUERY),
    SIMPLE("simple", Endpoint.Parameter.Type.PATH, Endpoint.Parameter.Type.HEADER),
    LABEL("label", Endpoint.Parameter.Type.PATH),
    MATRIX("matrix", Endpoint.Parameter.Type.PATH),
    COOKIE("cookie", Endpoint.Parameter.Type.COOKIE),
    ;

    /** The value of `explode` when a parameter of this style has none. */
    val defaultExplode get() = this == FORM || this == COOKIE

    companion object {
        /** The style named [value]; the default of [type] if there is none, or one a parameter of [type] can't have. */
        fun of(value: String?, type: Endpoint.Parameter.Type): ParameterStyle =
            entries.firstOrNull { it.value == value && type in it.types } ?: entries.first { type in it.types }
    }
}
