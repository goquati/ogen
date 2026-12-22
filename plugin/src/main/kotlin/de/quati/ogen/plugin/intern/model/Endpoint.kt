package de.quati.ogen.plugin.intern.model

import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.asClassName
import de.quati.kotlin.util.mapValuesNotNull
import de.quati.kotlin.util.poet.toCamelCase
import de.quati.ogen.plugin.intern.codegen.CodeGenContext
import de.quati.ogen.plugin.intern.codegen.ComponentsContext
import de.quati.ogen.plugin.intern.codegen.SchemaTypeSpecData
import de.quati.ogen.plugin.intern.codegen.getMappingOrNull
import de.quati.ogen.plugin.intern.codegen.getTypeName
import de.quati.ogen.plugin.intern.codegen.isNullableResolved
import de.quati.ogen.plugin.intern.codegen.prettyName
import de.quati.ogen.plugin.intern.codegen.resolveAlias
import de.quati.ogen.plugin.intern.codegen.toTypeSpecData


internal data class Endpoint(
    val method: HttpMethod,
    val path: String,
    val tag: Tag,
    val operationName: OperationName,
    val deprecated: Boolean,
    val security: Security,
    val summary: String?,
    val description: String?,
    val parameters: List<Parameter>,
    val requestBody: RequestBody,
    val responses: Map<HttpCode, Response>,
) {
    val operationNameContextName get() = operationName.name.replaceFirstChar(Char::titlecase) + "Context"

    context(_: CodeGenContext)
    val responseResolved: ResponseResolved
        get() {
            val defaultSuccessStatus = when (responses.keys.size) {
                0 -> 200
                1 -> responses.keys.single().defaultCode
                else -> {
                    val exCodes = responses.keys.filterIsInstance<HttpCode.Explicit>()
                    exCodes.filter { it.isSuccess }.minOfOrNull { it.code }
                        ?: exCodes.firstOrNull()?.code
                        ?: responses.keys.first().defaultCode
                }
            }
            val data = responses.mapValuesNotNull { it.value.objOrNull }
            val successMediaType = data.filterKeys { it.isSuccess }.values.flatMap { it.content }.combine()
            return ResponseResolved(
                data = data,
                successMediaType = successMediaType,
                defaultSuccessStatus = defaultSuccessStatus
            )
        }

    context(_: CodeGenContext)
    val requestBodyResolved
        get() = requestBody.objOrNull?.let {
            val mediaType = it.content.combine()
            RequestBodyResolved(
                data = it,
                mediaType = mediaType,
                type = mediaType?.schema?.getTypeName(withFlow = false)
            )
        }

    context(_: ComponentsContext)
    val parametersContents get() = parameters.map { it.obj }

    data class StringableParameter(
        val name: String,
        val prettyName: String,
        val nullable: Boolean,
        val type: TypeName,
        val inType: Parameter.Type,
        val description: String?,
        val style: ParameterStyle,
        val explode: Boolean,
        /** Whether [toStringCodeBlock] makes a `List<String>` of the value rather than a `String`. */
        val isList: Boolean,
        /** Whether the value has no string form ogen knows (an object, a composition) and is passed as a `String`. */
        val isEncodedByCaller: Boolean,
        /** What follows the parameter's name to make its value a string, or a list of strings. */
        val toStringCodeBlock: CodeBlock,
    )

    sealed interface Parameter {
        data class Ref(val value: RefString.Parameter) : Parameter
        data class Content(
            val name: String,
            val key: ComponentName.Parameter,
            val type: Type,
            val description: String?,
            val required: Boolean,
            val schema: Component.Schema,
            val style: ParameterStyle,
            val explode: Boolean,
        ) : Parameter {
            val prettyName get() = name.toCamelCase(capitalized = false)

            /** Whether the parameter may be left out; a path parameter never can, even when its schema is nullable. */
            context(_: CodeGenContext)
            val isNullable get() = !required || (type != Type.PATH && schema.isNullableResolved())
        }

        enum class Type { QUERY, PATH, HEADER, COOKIE }

        context(_: ComponentsContext)
        val obj: Content
            get() = when (this) {
                is Content -> this
                is Ref -> value.obj
            }

        context(_: CodeGenContext)
        val toStringableParameter: StringableParameter
            get() {
                val o = obj
                val toListCodeBlock = o.schema.toStringListCodeBlock()
                val toStringCodeBlock = toListCodeBlock ?: o.schema.toStringValueCodeBlock()
                return StringableParameter(
                    name = o.name,
                    prettyName = o.prettyName,
                    nullable = o.isNullable,
                    inType = o.type,
                    type = if (toStringCodeBlock == null) String::class.asClassName()
                    else o.schema.getTypeName(withFlow = false).poet,
                    description = o.description,
                    style = o.style,
                    explode = o.explode,
                    isList = toListCodeBlock != null,
                    isEncodedByCaller = toStringCodeBlock == null,
                    toStringCodeBlock = toStringCodeBlock ?: CodeBlock.of("") // a parameter without one is passed as a String
                )
            }

        companion object {
            /** For an array whose items can be strings, inline or a component; null for any other schema. */
            context(c: CodeGenContext)
            private fun Component.Schema.toStringListCodeBlock(): CodeBlock? {
                if (getMappingOrNull() != null) return null
                val array = (if (this is Component.Schema.Ref) c.allSchemas[resolveAlias().name] else this)
                        as? Component.Schema.Array ?: return null
                val itemToString = array.items.toStringValueCodeBlock() ?: return null
                return CodeBlock.builder().apply {
                    if (array is Component.Schema.Array.Value) add(".value")
                    // a null item is left out, as in RFC 6570
                    if (array.items.isNullableResolved()) add(".filterNotNull()")
                    if (itemToString.isNotEmpty()) add(".map { it%L }", itemToString)
                }.build()
            }

            context(c: CodeGenContext)
            private fun Component.Schema.toStringValueCodeBlock(followRef: Boolean = true): CodeBlock? = when (this) {
                is Component.Schema.Array, is Component.Schema.Composed, is Component.Schema.MapS,
                Component.Schema.Null, is Component.Schema.Obj, is Component.Schema.SealedInterface,
                is Component.Schema.Unknown -> null

                is Component.Schema.EnumString -> CodeBlock.of(".value")
                is Component.Schema.Primitiv -> when (getTypeName(withFlow = false)) {
                    de.quati.ogen.plugin.intern.model.Type.PrimitiveType.String -> CodeBlock.of("")
                    else -> CodeBlock.of(".toString()")
                }

                is Component.Schema.Ref -> run {
                    if (!followRef) return@run null
                    // a class of `typeMapping` stands for the value itself, one of `schemaMapping` for the value class
                    // or enum ogen would generate, so it has a `value` like those
                    val mapping = getMappingOrNull()
                    val target = c.allSchemas[resolveAlias().name]
                    if (mapping != null && mapping !in c.schemaMappings.values &&
                        (target is Component.Schema.Primitiv || target is Component.Schema.EnumString)
                    ) return@run CodeBlock.of(".toString()")
                    when (val typeSpecData = target?.toTypeSpecData()!!) {
                        is SchemaTypeSpecData.DataClass, is SchemaTypeSpecData.SealedInterface -> null
                        is SchemaTypeSpecData.Enum -> CodeBlock.of(".value")
                        is SchemaTypeSpecData.ValueClass -> CodeBlock.of(
                            ".value%L",
                            typeSpecData.schema.toInline().toStringValueCodeBlock(followRef = false) ?: return@run null,
                        )
                    }
                }
            }
        }
    }

    sealed interface RequestBody {
        data class Ref(val value: RefString.RequestBody) : RequestBody
        data object Empty : RequestBody
        data class Content(
            val key: ComponentName.RequestBody,
            val required: Boolean,
            val description: String?,
            val content: List<ContentMediaType>
        ) : RequestBody

        context(_: ComponentsContext)
        val objOrNull: Content?
            get() = when (this) {
                is Content -> this
                Empty -> null
                is Ref -> value.objOrNull
            }
    }

    class RequestBodyResolved(
        private val data: RequestBody.Content,
        private val mediaType: ContentMediaType?,
        private val type: Type?,
    ) {
        val required get() = data.required
        val description get() = data.description
        val contentType get() = mediaType?.contentType
        val schema get() = mediaType?.schema
        val typeName get() = (type?.poet ?: Any::class.asClassName()).copy(nullable = !data.required)
        val prettyBodyName get() = type?.prettyName(capitalized = false) ?: "body"

        context(c: CodeGenContext)
        val parts: List<Part>
            get() {
                if (contentType !is ContentType.Multipart) return emptyList()
                val schema = mediaType?.schema?.let {
                    if (it is Component.Schema.Ref) c.allSchemas[it.resolveAlias().name] else it
                }
                val obj = schema as? Component.Schema.Obj ?: return emptyList()
                // the parts beyond the properties have no parameter, so the body is passed whole
                if (obj.additionalProperties != null) return emptyList()
                // the parts of an optional body are all optional, as the whole body may be left out; so a present
                // body that lacks a required part is accepted too, as per-part checks can't tell the two apart
                return obj.properties.map { (name, propertySchema) ->
                    Part(name = name, schema = propertySchema, required = data.required && name in obj.required)
                }
            }
    }

    data class Part(
        val name: String,
        val schema: Component.Schema,
        val required: Boolean,
    ) {
        val prettyName get() = name.toCamelCase(capitalized = false)

        val file
            get() = when {
                schema.isBinary -> File.ONE
                (schema as? Component.Schema.Array)?.items?.isBinary == true -> File.MANY
                else -> File.NONE
            }

        enum class File { NONE, ONE, MANY }
    }

    class ResponseResolved(
        val data: Map<HttpCode, Response.Content>,
        val successMediaType: ContentMediaType?,
        val defaultSuccessStatus: Int
    ) {
        val successContentType get() = successMediaType?.contentType

        context(_: CodeGenContext)
        fun getSchemaSuccessTypeName(withFlow: Boolean) =
            successMediaType?.schema?.getTypeName(withFlow = withFlow)?.poet ?: Any::class.asClassName()
    }

    sealed interface Response {
        data class Ref(val value: RefString.Response) : Response
        data object Empty : Response
        data class Content(
            val key: ComponentName.Response,
            val description: String?,
            val content: List<ContentMediaType>
        ) : Response

        context(_: ComponentsContext)
        val objOrNull: Content?
            get() = when (this) {
                is Content -> this
                Empty -> null
                is Ref -> value.objOrNull
            }
    }
}

private val Component.Schema.isBinary
    get() = when (this) {
        is Component.Schema.Primitiv -> type == Component.Schema.Primitiv.Type.STRING && format == "binary"
        else -> false
    }
