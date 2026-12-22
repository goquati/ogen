package de.quati.ogen.plugin.intern.codegen.util

import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.KModifier
import de.quati.kotlin.util.poet.dsl.addClass
import de.quati.kotlin.util.poet.dsl.addCode
import de.quati.kotlin.util.poet.dsl.addFunction
import de.quati.ogen.plugin.intern.OutputSink
import de.quati.ogen.plugin.intern.codegen.GlobalGenContext
import de.quati.ogen.plugin.intern.codegen.Poet
import de.quati.ogen.plugin.intern.model.Type
import de.quati.ogen.plugin.intern.model.config.GeneratorConfig
import de.quati.ogen.plugin.intern.tasks.Generator

context(c: GlobalGenContext)
internal fun Generator.syncServerSpringV4Utils(sink: OutputSink) {
    if (!c.specConfigs.hasGeneratorConfig<GeneratorConfig.ServerSpringV4>()) return
    directorySync(packageName = c.utilConfig.serverSpringV4.packageName, sink = sink) {
        sync(fileName = "$WEB_FLUX_CONVERSION_CONFIG.kt") {
            addWebFluxConversionConfig()
        }
    }
}

context(c: GlobalGenContext)
private fun FileSpec.Builder.addWebFluxConversionConfig() = addClass(WEB_FLUX_CONVERSION_CONFIG) {
    // Named after its package: an application may contain several, e.g. the server code of several modules (#176),
    // and Spring's default bean name, the simple class name, would clash.
    addAnnotation(
        Poet.Spring.configuration.toBuilder()
            .addMember("%S", "${c.utilConfig.serverSpringV4.packageName.name}.$WEB_FLUX_CONVERSION_CONFIG")
            .build()
    )
    addSuperinterface(Poet.Spring.WebFlux.webFluxConfigurer)
    addFunction("addFormatters") {
        addModifiers(KModifier.OVERRIDE)
        addParameter("reg", Poet.Spring.formatterRegistry)
        addCode {
            run {
                val type = Type.PrimitiveType.Uuid.poet
                add("reg.addConverter(String::class.java, %T::class.java) { %T.parse(it) }\n", type, type)
            }
            c.serverSpringV4EnumConversionTypes.forEach { type ->
                val typeName = type.poet
                add("reg.addConverter(String::class.java, %T::class.java) { %T.fromSerial(it) }\n", typeName, typeName)
            }
            // Spring sees a parameter that is a value class as the value itself, but not the items of a list of them
            c.serverSpringV4ValueClassConversionTypes.forEach { (type, valueType) ->
                val value = when (valueType) {
                    Type.PrimitiveType.String -> CodeBlock.of("it")
                    Type.PrimitiveType.Int -> CodeBlock.of("it.toInt()")
                    Type.PrimitiveType.Long -> CodeBlock.of("it.toLong()")
                    Type.PrimitiveType.Float -> CodeBlock.of("it.toFloat()")
                    Type.PrimitiveType.Double -> CodeBlock.of("it.toDouble()")
                    Type.PrimitiveType.Boolean -> CodeBlock.of("it.toBooleanStrict()")
                    Type.PrimitiveType.Uuid -> CodeBlock.of("%T.parse(it)", valueType.poet)
                    Type.PrimitiveType.JsonElement, Type.PrimitiveType.JsonObject, Type.PrimitiveType.JsonNull -> return@forEach
                }
                add("reg.addConverter(String::class.java, %T::class.java) { %T(%L) }\n", type.poet, type.poet, value)
            }
        }
    }
}

private const val WEB_FLUX_CONVERSION_CONFIG = "OgenWebFluxConversionConfig"
