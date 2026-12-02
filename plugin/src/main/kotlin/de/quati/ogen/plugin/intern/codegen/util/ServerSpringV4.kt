package de.quati.ogen.plugin.intern.codegen.util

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
        }
    }
}

private const val WEB_FLUX_CONVERSION_CONFIG = "OgenWebFluxConversionConfig"
