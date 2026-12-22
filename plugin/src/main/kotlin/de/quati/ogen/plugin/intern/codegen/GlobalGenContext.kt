package de.quati.ogen.plugin.intern.codegen

import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import de.quati.kotlin.util.poet.dsl.buildObject
import de.quati.kotlin.util.poet.makeDifferent
import de.quati.ogen.plugin.intern.model.Type
import de.quati.ogen.plugin.intern.model.config.SpecConfigs

internal class GlobalGenContext(
    val specConfigs: SpecConfigs,
    /** Whether the code is generated into multiplatform common code rather than for the JVM. */
    val multiplatform: Boolean = false,
) {
    val utilConfig get() = specConfigs.util
    val serverSpringV4EnumConversionTypes = mutableListOf<Type>()

    /** The value classes Spring is to convert strings to, with the type of their value. */
    val serverSpringV4ValueClassConversionTypes = mutableListOf<Pair<Type, Type.PrimitiveType>>()

    private val serializerTypeSpecBuilder = TypeSpec.objectBuilder("Serializer")
        .addModifiers(KModifier.INTERNAL)

    fun buildSerializerTypeSpec() = serializerTypeSpecBuilder.build()
    private val serializers = mutableMapOf<Type, String>()

    /** Whether a helper serializer was registered, i.e. whether `Serializer` has any content. */
    val hasSerializers get() = serializers.isNotEmpty()

    context(_: CodeGenContext)
    fun registerSerializer(
        register: Boolean,
        type: Type,
        delegate: CodeBlock,
    ): TypeName {
        fun serializerClassName(name: String) = utilConfig.model.packageName.className("Serializer", name)
        serializers[type]?.let {
            return serializerClassName(it)
        }

        val name = type.prettyName().makeDifferent(serializers.values, separator = "")
        val typeName = serializerClassName(name)
        if (!register) return typeName
        serializerTypeSpecBuilder.addType(buildObject(name) {
            addSuperinterface(
                Poet.kSerializer.parameterizedBy(type.poet),
                delegate = delegate
            )
        })
        serializers[type] = name
        return typeName
    }
}