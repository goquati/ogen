package de.quati.ogen.plugin.intern.codegen

import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.buildCodeBlock
import de.quati.kotlin.util.poet.dsl.indent
import de.quati.ogen.plugin.intern.model.Endpoint
import de.quati.ogen.plugin.intern.model.ParameterStyle

context(_: CodeGenContext)
internal fun List<Endpoint.StringableParameter>.toParameterMapCodeBlock(): CodeBlock {
    return if (isEmpty())
        CodeBlock.of("emptyMap()")
    else buildCodeBlock {
        add("mapOf(\n")
        indent {
            this@toParameterMapCodeBlock.forEach { param ->
                add("%S to %T(%S, %N%L", param.name, Poet.Lib.Client.Ktor.encodePathParameter, param.name,
                    param.prettyName, param.toStringCodeBlock)
                // a string the caller encoded has its prefix and separators already
                val style = if (param.isEncodedByCaller) null else when (param.style) {
                    ParameterStyle.LABEL -> "LABEL"
                    ParameterStyle.MATRIX -> "MATRIX"
                    else -> null
                }
                if (style != null) {
                    add(", style = %T.%L", Poet.Lib.Client.Ktor.pathStyle, style)
                    if (param.isList) add(", explode = %L", param.explode)
                }
                add("),\n")
            }
        }
        add(")")
    }
}