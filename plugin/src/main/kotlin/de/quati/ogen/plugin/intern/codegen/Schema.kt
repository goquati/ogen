package de.quati.ogen.plugin.intern.codegen

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.asClassName
import com.squareup.kotlinpoet.joinToCode
import de.quati.kotlin.util.poet.dsl.addCode
import de.quati.kotlin.util.poet.dsl.addCompanionObject
import de.quati.kotlin.util.poet.dsl.addEnumConstant
import de.quati.kotlin.util.poet.dsl.addFunction
import de.quati.kotlin.util.poet.dsl.addParameter
import de.quati.kotlin.util.poet.dsl.addProperty
import de.quati.kotlin.util.poet.dsl.buildObject
import de.quati.kotlin.util.poet.dsl.buildValueClass
import de.quati.kotlin.util.poet.dsl.primaryConstructor
import de.quati.kotlin.util.poet.toCamelCase
import de.quati.kotlin.util.poet.toSnakeCase
import de.quati.ogen.plugin.intern.model.Component
import de.quati.ogen.plugin.intern.model.ComponentName
import de.quati.ogen.plugin.intern.model.Constraints
import de.quati.ogen.plugin.intern.model.ElementDiscriminatorInfo
import de.quati.ogen.plugin.intern.model.Type

/**
 * This reference followed by the references of the aliases it passes through, ending at a reference to a
 * schema that is not an alias. A component that only refers to another schema generates no class of its own.
 */
context(c: CodeGenContext)
private fun Component.Schema.Ref.aliasChain(): List<Component.Schema.Ref> {
    val chain = mutableListOf(this)
    while (true) {
        val next = c.schemaAliases[chain.last().name] ?: return chain
        require(chain.none { it.name == next.name }) {
            "Schema aliases form a cycle: ${(chain + next).joinToString(" -> ") { it.name.toString() }}"
        }
        chain += next
    }
}

/** The reference this one stands for once aliases are followed; nullable when any reference on the way is. */
context(c: CodeGenContext)
internal fun Component.Schema.Ref.resolveAlias(): Component.Schema.Ref {
    val chain = aliasChain()
    if (chain.size == 1) return this
    return Component.Schema.Ref.create(name = chain.last().name, isNullable = chain.any { it.isNullable })
}

context(c: CodeGenContext)
internal fun Component.Schema.getMappingOrNull(): Type.NonPrimitiveType.Custom? {
    if (this is Component.Schema.Ref) {
        val chain = aliasChain()
        chain.firstNotNullOfOrNull { c.schemaMappings[it.name] }?.also { return it }
        return requireNotNull(c.allSchemas[chain.last().name]).getMappingOrNull()
    }
    when (this) {
        is Component.Schema.Inline -> Unit
        is Component.Schema.NonInline -> c.schemaMappings[name]?.also { return it }
    }
    c.typeMappings[typeWithFormat]?.also { return it }
    return null
}

/**
 * Whether a value here may be null. A reference is, when the schema it names is nullable: OpenAPI 3.0
 * ignores `nullable` beside a `$ref`, but `nullable` inside the referenced schema still applies.
 */
context(c: CodeGenContext)
internal fun Component.Schema.isNullableResolved(): Boolean = when (this) {
    is Component.Schema.Ref -> resolveAlias().let { it.isNullable || c.allSchemas[it.name]?.isNullable == true }
    else -> isNullable
}

context(c: CodeGenContext)
internal fun Component.Schema.getTypeName(
    withFlow: Boolean,
): Type {
    getMappingOrNull()?.also { return it }
    return when (this) {
        is Component.Schema.NonInline -> Type.NonPrimitiveType.SerializableObject(
            packageName = c.packageModel,
            simpleNames = name.classNameSimpleNames
        )

        is Component.Schema.Inline -> when (this) {
            is Component.Schema.Array.Inline -> items.getTypeName(withFlow = false).nullable(items.isNullableResolved()).let { itemTypeData ->
                when (withFlow) {
                    true -> Type.NonPrimitiveType.Flow(itemTypeData)
                    false -> Type.NonPrimitiveType.List(itemTypeData)
                }
            }

            is Component.Schema.MapS.Inline -> Type.NonPrimitiveType.Map(
                keyType = Type.PrimitiveType.String,
                valueType = valueSchema.getTypeName(withFlow = withFlow).nullable(valueSchema.isNullableResolved()),
            )

            is Component.Schema.Primitiv.Inline -> when (type) {
                Component.Schema.Primitiv.Type.STRING -> when (typeWithFormat.format) {
                    "uuid" -> Type.PrimitiveType.Uuid
                    else -> Type.PrimitiveType.String
                }

                Component.Schema.Primitiv.Type.INTEGER -> when (format) {
                    "int32" -> Type.PrimitiveType.Int
                    "int64" -> Type.PrimitiveType.Long
                    else -> Type.PrimitiveType.Int
                }

                Component.Schema.Primitiv.Type.NUMBER -> when (format) {
                    "float" -> Type.PrimitiveType.Float
                    "double" -> Type.PrimitiveType.Double
                    else -> Type.PrimitiveType.Double
                }

                Component.Schema.Primitiv.Type.BOOLEAN -> Type.PrimitiveType.Boolean
            }

            is Component.Schema.Ref -> Type.NonPrimitiveType.SerializableObject(
                packageName = c.packageModel,
                simpleNames = resolveAlias().name.classNameSimpleNames
            )

            is Component.Schema.Unknown.Inline -> Type.PrimitiveType.JsonElement
            Component.Schema.Null -> Type.PrimitiveType.JsonNull
        }
    }
}

/**
 * The class this composition generates, merging the properties of its members; null if it can't be one. [path] are the
 * schemas on the way here, aliases included, ending with this one: a composition that includes itself is an error.
 */
context(c: CodeGenContext)
private fun Component.Schema.Composed.toObjOrNull(
    path: List<ComponentName.Schema> = listOf(name),
): Component.Schema.Obj? {
    require(name !in path.dropLast(1)) {
        val cycle = path.drop(path.indexOf(name))
        val keywords = cycle.dropLast(1).mapNotNull { (c.allSchemas[it] as? Component.Schema.Composed)?.type }
            .distinct().joinToString(" and ") { it.keyword }
        "Schema '$name' includes itself via $keywords: ${cycle.joinToString(" -> ")}"
    }
    val innerSchemas = schemas.map { schema ->
        when (schema) {
            is Component.Schema.Ref -> when (val refSchema = c.allSchemas[schema.resolveAlias().name]) {
                is Component.Schema.Obj -> refSchema
                is Component.Schema.Composed -> refSchema.toObjOrNull(path = path + schema.aliasChain().map { it.name })
                else -> null
            }

            else -> null
        } ?: return null
    }
    // the members' additional properties would each need a map of their own
    if (innerSchemas.any { it.additionalProperties != null }) return null
    val allPropNames = innerSchemas.flatMap { it.properties.keys }
    if (allPropNames.size != allPropNames.distinct().size)
        return null // TODO
    return Component.Schema.Obj(
        required = when (type) {
            Component.Schema.Composed.Type.AllOf -> innerSchemas.flatMap { it.required }.toSet()
            Component.Schema.Composed.Type.AnyOf -> emptySet()
        },
        properties = innerSchemas.flatMap { it.properties.entries }
            .associate { it.key to it.value },
        name = name,
        isNullable = isNullable,
        typeWithFormat = typeWithFormat,
    )
}

internal sealed interface SchemaTypeSpecData {
    val schema: Component.Schema

    data class Enum(override val schema: Component.Schema.EnumString) : SchemaTypeSpecData
    data class SealedInterface(override val schema: Component.Schema.SealedInterface) : SchemaTypeSpecData
    data class DataClass(override val schema: Component.Schema.Obj) : SchemaTypeSpecData
    data class ValueClass(override val schema: Component.Schema.Value) : SchemaTypeSpecData
}

context(_: CodeGenContext)
internal fun SchemaTypeSpecData.toTypeSpec(): TypeSpec? = when (this) {
    is SchemaTypeSpecData.Enum -> schema.generateEnumTypeSpec()
    is SchemaTypeSpecData.SealedInterface -> schema.generateSealedInterfaceTypeSpec()
    is SchemaTypeSpecData.DataClass -> schema.generateDataClassTypeSpec()
    is SchemaTypeSpecData.ValueClass -> schema.generateValueClassTypeSpec()
}

context(c: CodeGenContext)
internal fun Component.Schema.NonInline.toTypeSpecData(): SchemaTypeSpecData? {
    return when (this) {
        is Component.Schema.EnumString -> SchemaTypeSpecData.Enum(this)
        is Component.Schema.Composed -> toObjOrNull()?.toTypeSpecData()
            ?: SchemaTypeSpecData.ValueClass(
                Component.Schema.Unknown.Value(
                    name = name,
                    typeWithFormat = typeWithFormat
                )
            )

        is Component.Schema.SealedInterface -> SchemaTypeSpecData.SealedInterface(this)
        is Component.Schema.Obj -> SchemaTypeSpecData.DataClass(this)
        is Component.Schema.Value -> SchemaTypeSpecData.ValueClass(this)
    }
}

context(_: CodeGenContext)
internal fun Component.Schema.NonInline.toTypeSpec(): TypeSpec? {
    getMappingOrNull()?.also { return null }
    return toTypeSpecData()?.toTypeSpec()
}

context(_: CodeGenContext)
internal fun Component.Schema.NonInline.toInnerTypeSpec(): TypeSpec? { // TODO why?
    getMappingOrNull()?.also { return null }
    return when (this) {
        is Component.Schema.EnumString -> generateEnumTypeSpec()
        is Component.Schema.Composed -> toObjOrNull()?.toInnerTypeSpec()
        is Component.Schema.SealedInterface -> generateSealedInterfaceTypeSpec()
        is Component.Schema.Obj -> generateDataClassTypeSpec()
        is Component.Schema.Array.Value,
        is Component.Schema.MapS.Value,
        is Component.Schema.Primitiv.Value,
        is Component.Schema.Unknown.Value -> null
    }
}

context(c: CodeGenContext)
private fun Component.Schema.Value.generateValueClassTypeSpec(): TypeSpec = buildValueClass(name.prettyClassName) {
    val type = toInline().getTypeName(withFlow = false)
    val valueName = "value"
    val discInfo = c.discriminatorInfoMap[this@generateValueClassTypeSpec.name]
    if (discInfo != null) {
        addAnnotation(Poet.serialName(discInfo.elementName))
        addAnnotation(Poet.experimentalSerializationApi)
        discInfo.interfaces.forEach { addSuperinterface(it.name.typename) }
    }
    val valueSerializer = type.getSerializerTypeName(register = true)?.let { innerSerializer ->
        val serializerName = this@generateValueClassTypeSpec.name.serializerObjectName()
        val serializerTypeSpec = buildObject(serializerName) {
            addSuperinterface(
                Poet.kSerializer.parameterizedBy(this@generateValueClassTypeSpec.name.typename),
                delegate = CodeBlock.of(
                    "%T(inner = %T, unwrap = %T::$valueName, wrap = ::%T)",
                    Poet.Lib.Core.valueSerializer,
                    innerSerializer,
                    this@generateValueClassTypeSpec.name.typename,
                    this@generateValueClassTypeSpec.name.typename,
                )
            )
        }
        addType(serializerTypeSpec)
        this@generateValueClassTypeSpec.name.typename.nestedClass(serializerName)
    }
    addAnnotation(Poet.serializable(valueSerializer))
    val inline = this@generateValueClassTypeSpec.toInline()
    val typeName = if (!beanValidation) type.poet
    else inline.withElementConstraints(type.poet) { it.forModelType() }
    primaryConstructor {
        addParameter(valueName, typeName)
        addProperty(valueName, typeName) {
            initializer(valueName)
            if (beanValidation)
                addAnnotations(
                    inline.validationAnnotations(nullable = false, inContainer = false).forModelField()
                )
        }
    }
    addFunction("toString") {
        addModifiers(KModifier.OVERRIDE)
        returns(String::class)
        if (type == Type.PrimitiveType.String)
            addStatement("return %N", valueName)
        else
            addStatement("return %N.toString()", valueName)
    }

    this@generateValueClassTypeSpec.toInnerTypeSpec()?.also {
        addType(it)
    }
    c.childSchemas[this@generateValueClassTypeSpec.name]?.forEach { childSchema -> // TODO recursive
        childSchema.toInnerTypeSpec()?.also {
            addType(it)
        }
    }
}


context(c: CodeGenContext)
private fun Component.Schema.SealedInterface.generateSealedInterfaceTypeSpec(): TypeSpec =
    TypeSpec.interfaceBuilder(name.prettyClassName).apply {
        addModifiers(KModifier.SEALED)
        addAnnotation(Poet.serializable())
        addAnnotation(Poet.experimentalSerializationApi)
        addAnnotation(Poet.jsonClassDiscriminator(this@generateSealedInterfaceTypeSpec.discriminatorName))
        c.childSchemas[name]?.forEach { childSchema -> // TODO recursive
            childSchema.toInnerTypeSpec()?.also {
                addType(it)
            }
        }
    }.build()

context(c: CodeGenContext)
private fun Component.Schema.EnumString.generateEnumTypeSpec(
): TypeSpec = TypeSpec.enumBuilder(name.prettyClassName).apply {
    addAnnotation(Poet.serializable())
    val nameMapping = values.associateWith { it.toSnakeCase(uppercase = true) }
    val valueName = "value"

    nameMapping.forEach { (value, prettyName) ->
        primaryConstructor {
            addParameter(valueName, String::class)
            addProperty(valueName, String::class.asClassName()) { initializer(valueName) }
        }
        addEnumConstant(prettyName) {
            addSuperclassConstructorParameter("%S", value)
            if (prettyName != value)
                addAnnotation(Poet.serialName(value))
        }
    }

    addFunction("toString") {
        addModifiers(KModifier.OVERRIDE)
        returns(String::class)
        addStatement("return %N", valueName)
    }

    addCompanionObject {
        addFunction("fromSerialOrNull") {
            addParameter("value", String::class)
            returns(name.typename.copy(nullable = true))
            addCode {
                beginControlFlow("return when(value)")
                nameMapping.values.forEach { prettyName ->
                    addStatement("%T.%L.$valueName -> %T.%L", name.typename, prettyName, name.typename, prettyName)
                }
                addStatement("else -> null")
                endControlFlow()
            }
        }
        addFunction("fromSerial") {
            addParameter("value", String::class)
            returns(name.typename)
            addCode(
                $$"""return fromSerialOrNull(value) ?: throw %T("Unknown enum value '$value' for enum $${name.prettyClassName}")""",
                ClassName("kotlin", "IllegalArgumentException"),
            )
        }
    }
    c.childSchemas[name]?.forEach { childSchema -> // TODO recursive
        childSchema.toInnerTypeSpec()?.also {
            addType(it)
        }
    }
}.build()

context(c: CodeGenContext)
private fun Component.Schema.Obj.generateDataClassTypeSpec(): TypeSpec {
    val discInfo = c.discriminatorInfoMap[this@generateDataClassTypeSpec.name]
    // A variant whose only property is the discriminator tag (and any property-less
    // object) has no constructor parameters; a data class requires at least one.
    val hasConstructorProperties =
        properties.keys.any { it != discInfo?.discriminatorName } || additionalProperties != null
    if (!hasConstructorProperties) return generateObjectTypeSpec(discInfo)

    return TypeSpec.classBuilder(name.prettyClassName).apply {
        val type = this@generateDataClassTypeSpec.getTypeName(withFlow = false)
        addModifiers(KModifier.DATA)
        if (additionalProperties == null)
            addAnnotation(Poet.serializable(type.getSerializerTypeName(register = true)))
        if (discInfo != null) {
            addAnnotation(Poet.serialName(discInfo.elementName))
            addAnnotation(Poet.experimentalSerializationApi)
            discInfo.interfaces.forEach { addSuperinterface(it.name.typename) }
        }
        primaryConstructor {
            val kotlinNames = this@generateDataClassTypeSpec.propertyKotlinNames(discInfo)
            this@generateDataClassTypeSpec.properties.forEach { (fieldName, prop) ->
                if (fieldName == discInfo?.discriminatorName) return@forEach
                val prettyFieldName = kotlinNames.getValue(fieldName)
                val isRequired = this@generateDataClassTypeSpec.required.contains(fieldName)
                val propType = prop.getTypeName(withFlow = false)
                    .nullable(prop.isNullableResolved())
                    .let {
                        if (isRequired)
                            it
                        else
                            Type.NonPrimitiveType.Option(it).nullable(false)
                    }
                val propTypeName = if (!beanValidation) propType.poet else {
                    val valueType = prop.getTypeName(withFlow = false).nullable(prop.isNullableResolved()).poet
                        .let { prop.withElementConstraints(it) { annotations -> annotations.forModelType() } }
                    if (isRequired) valueType else Poet.option.parameterizedBy(valueType)
                }
                addParameter(prettyFieldName, propTypeName) {
                    if (!isRequired)
                        defaultValue("%T", Poet.option.nestedClass("Undefined"))
                }
                addProperty(prettyFieldName, propTypeName) {
                    initializer(prettyFieldName)
                    if (beanValidation)
                        addAnnotations(
                            prop.validationAnnotations(
                                nullable = prop.isNullableResolved(),
                                inContainer = !isRequired,
                            ).forModelField()
                        )
                    val propSerializer = propType.type.getSerializerTypeName(register = true)
                    if (propSerializer != null)
                        addAnnotation(Poet.serializable(propSerializer))
                    if (prettyFieldName != fieldName)
                        addAnnotation(Poet.serialName(fieldName))
                }
            }
            this@generateDataClassTypeSpec.additionalProperties?.let { valueSchema ->
                addAdditionalProperties(this@generateDataClassTypeSpec, this@apply, valueSchema, discInfo)
            }
        }
        c.childSchemas[name]?.forEach { childSchema -> // TODO recursive
            childSchema.toInnerTypeSpec()?.also {
                addType(it)
            }
        }
    }.build()
}

context(c: CodeGenContext)
private fun Component.Schema.Obj.generateObjectTypeSpec(discInfo: ElementDiscriminatorInfo?): TypeSpec =
    TypeSpec.objectBuilder(name.prettyClassName).apply {
        addAnnotation(Poet.serializable())
        if (discInfo != null) {
            addAnnotation(Poet.serialName(discInfo.elementName))
            addAnnotation(Poet.experimentalSerializationApi)
            discInfo.interfaces.forEach { addSuperinterface(it.name.typename) }
        }
        c.childSchemas[this@generateObjectTypeSpec.name]?.forEach { childSchema -> // TODO recursive
            childSchema.toInnerTypeSpec()?.also {
                addType(it)
            }
        }
    }.build()

/**
 * `minProperties` and `maxProperties` of [this] as bounds of the size of its map of additional properties. They count
 * the map's keys and the properties, so they are only known when every property is required and thus present; with an
 * optional property they are not checked. Nor are they for a variant of a sealed interface: its class discriminator is
 * a key only when the value is (de)serialized as the interface, not as the variant itself.
 */
private fun Component.Schema.Obj.additionalPropertiesConstraints(discInfo: ElementDiscriminatorInfo?): Constraints {
    if (discInfo != null || !properties.keys.all { it in required }) return Constraints.NONE
    val count = properties.size
    return Constraints(
        minProperties = constraints.minProperties?.let { it - count }?.takeIf { it > 0 },
        maxProperties = constraints.maxProperties?.let { (it - count).coerceAtLeast(0) },
    )
}

/**
 * The Kotlin name of each property of [this]: its name in camel case. Of the names that have the same one, a name that
 * already is it keeps it, and the others get `_` appended until it is free; `@SerialName` keeps their JSON name (#129).
 * The class discriminator of [discInfo] has no property in the class, so it takes no name.
 */
private fun Component.Schema.Obj.propertyKotlinNames(discInfo: ElementDiscriminatorInfo?): Map<String, String> {
    val camelCase = properties.keys.filter { it != discInfo?.discriminatorName }
        .associateWith { it.toCamelCase(capitalized = false) }
    val taken = mutableSetOf<String>()
    val kotlinNames = camelCase.entries.sortedBy { (name, kotlinName) -> name != kotlinName }
        .associate { (name, kotlinName) -> name to generateSequence(kotlinName) { "${it}_" }.first(taken::add) }
    return camelCase.keys.associateWith(kotlinNames::getValue)
}

/** The Kotlin name of the map of additional properties; one that no property of [obj] has. */
private fun additionalPropertiesName(obj: Component.Schema.Obj, discInfo: ElementDiscriminatorInfo?): String {
    val taken = obj.propertyKotlinNames(discInfo).values.toSet()
    return generateSequence("additionalProperties") { "${it}_" }.first { it !in taken }
}

/**
 * The map of the keys [obj] does not declare, as the last constructor parameter, and the serializer that fills it:
 * [Poet.Lib.Core.additionalPropertiesSerializer] around the serializer the compiler plugin generates for the class.
 */
context(c: CodeGenContext)
private fun FunSpec.Builder.addAdditionalProperties(
    obj: Component.Schema.Obj,
    type: TypeSpec.Builder,
    valueSchema: Component.Schema.Inline,
    discInfo: ElementDiscriminatorInfo?,
) {
    val className = obj.name.typename
    val propName = additionalPropertiesName(obj, discInfo)
    val mapSchema = Component.Schema.MapS.Inline(
        valueSchema = valueSchema,
        isNullable = false,
        typeWithFormat = null,
        constraints = obj.additionalPropertiesConstraints(discInfo),
    )
    val mapType = mapSchema.getTypeName(withFlow = false) as Type.NonPrimitiveType.Map
    val mapTypeName = if (!beanValidation) mapType.poet
    else mapSchema.withElementConstraints(mapType.poet) { it.forModelType() }
    addParameter(propName, mapTypeName) { defaultValue("emptyMap()") }
    type.addProperty(propName, mapTypeName) {
        initializer(propName)
        addAnnotation(Poet.transient)
        if (beanValidation)
            addAnnotations(mapSchema.validationAnnotations(nullable = false, inContainer = false).forModelField())
    }

    val serializerName = obj.name.serializerObjectName()
    // the discriminator is known also when the variant doesn't declare it
    val knownKeys = (obj.properties.keys + listOfNotNull(discInfo?.discriminatorName))
        .map { CodeBlock.of("%S", it) }.joinToCode(", ")
    type.addType(buildObject(serializerName) {
        addSuperinterface(
            Poet.kSerializer.parameterizedBy(className),
            delegate = CodeBlock.builder()
                .add("%T(\n", Poet.Lib.Core.additionalPropertiesSerializer).indent()
                .add("inner = %T.generatedSerializer(),\n", className)
                .add("valueSerializer = { %L },\n", mapType.valueType.serializerCreateCode())
                .add("knownKeys = setOf(%L),\n", knownKeys)
                .add("get = %T::%N,\n", className, propName)
                .add("set = { value, additional -> value.copy(%N = additional) },\n", propName)
                .unindent().add(")")
                .build(),
        )
    })
    type.addAnnotation(Poet.serializable(className.nestedClass(serializerName)))
    type.addAnnotation(Poet.keepGeneratedSerializer)
    type.addAnnotation(Poet.optIn(Poet.experimentalSerializationApi))
}

/** The name of the serializer object of the class of this schema: `Serializer`, unless a nested class has that name. */
context(c: CodeGenContext)
private fun ComponentName.Schema.serializerObjectName(): String {
    val nested = c.childSchemas[this].orEmpty().map { it.name.prettyClassName }.toSet()
    return generateSequence("Serializer") { "${it}_" }.first { it !in nested }
}
