package de.quati.ogen.plugin.intern.codegen.generator

import com.squareup.kotlinpoet.AnnotationSpec
import com.squareup.kotlinpoet.BYTE_ARRAY
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.LambdaTypeName
import com.squareup.kotlinpoet.MUTABLE_LIST
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.asClassName
import com.squareup.kotlinpoet.joinToCode
import de.quati.kotlin.util.poet.dsl.addAnnotation
import de.quati.kotlin.util.poet.dsl.addCode
import de.quati.kotlin.util.poet.dsl.addFunction
import de.quati.kotlin.util.poet.dsl.addInterface
import de.quati.kotlin.util.poet.dsl.addParameter
import de.quati.kotlin.util.poet.dsl.addStringArrayMember
import de.quati.kotlin.util.poet.NameConflictResolver
import de.quati.kotlin.util.takeIfNotEmpty
import de.quati.ogen.plugin.intern.DirectorySyncService
import de.quati.ogen.plugin.intern.codegen.CodeGenContext
import de.quati.ogen.plugin.intern.codegen.Poet
import de.quati.ogen.plugin.intern.codegen.getMappingOrNull
import de.quati.ogen.plugin.intern.codegen.getTypeName
import de.quati.ogen.plugin.intern.codegen.oGenCapitalize
import de.quati.ogen.plugin.intern.codegen.beanValidation
import de.quati.ogen.plugin.intern.codegen.parameterValidation
import de.quati.ogen.plugin.intern.model.Component
import de.quati.ogen.plugin.intern.model.ContentType
import de.quati.ogen.plugin.intern.model.Endpoint
import de.quati.ogen.plugin.intern.model.HttpCode
import de.quati.ogen.plugin.intern.model.Type
import de.quati.ogen.plugin.intern.model.config.GeneratorConfig


context(d: DirectorySyncService, c: CodeGenContext)
internal fun GeneratorConfig.ServerSpringV4.sync() {
    c.spec.paths.groupedByTag.forEach { (tag, endpoints) ->
        val controllerName = tag.prettyName(postfix = this@sync.postfix)
        d.sync(fileName = "$controllerName.kt") {
            addInterface(name = controllerName) {
                createController(
                    controllerName = controllerName,
                    endpoints = endpoints,
                )
            }
        }
    }
    c.globalGenContext.serverSpringV4EnumConversionTypes += c.enumSchemas.map { it.getTypeName(withFlow = false) }
    c.globalGenContext.serverSpringV4ValueClassConversionTypes += c.allSchemas.values
        .filterIsInstance<Component.Schema.Primitiv.Value>()
        .filter { it.getMappingOrNull() == null }
        .mapNotNull { schema ->
            val valueType = schema.toInline().getTypeName(withFlow = false) as? Type.PrimitiveType ?: return@mapNotNull null
            schema.getTypeName(withFlow = false) to valueType
        }
}

private fun getResponseTypeName(
    typeName: TypeName,
    contentType: ContentType?
) = when (contentType) {
    null -> Unit::class.asClassName()
    is ContentType.Unknown, is ContentType.Multipart -> Any::class.asClassName()
    is ContentType.Json -> typeName
}

context(_: CodeGenContext)
private val Endpoint.Part.springTypeName: TypeName
    get() = when (file) {
        Endpoint.Part.File.ONE -> Poet.Spring.WebFlux.filePart
        // invariant: a List<FilePart> override compiles to List<? extends FilePart>, which Spring can't bind (415)
        Endpoint.Part.File.MANY -> MUTABLE_LIST.parameterizedBy(Poet.Spring.WebFlux.filePart)
        Endpoint.Part.File.NONE -> schema.getTypeName(withFlow = false).poet
    }

private fun TypeName?.toSpringResponseEntity() =
    Poet.Spring.responseEntity.parameterizedBy(this ?: Unit::class.asClassName())

context(c: CodeGenContext, config: GeneratorConfig.ServerSpringV4)
private fun TypeSpec.Builder.createController(
    controllerName: String,
    endpoints: List<Endpoint>,
) {
    val operationContexts = mutableListOf<TypeSpec>()
    val apiResponseTypes = mutableListOf<TypeSpec>()

    addAnnotation(Poet.Spring.restController)
    for (endpoint in endpoints) {
        val paramNameResolver = NameConflictResolver(separator = "")
        val requestBody = endpoint.requestBodyResolved
        val requestBodyParts = requestBody?.parts ?: emptyList()
        val responseBody = endpoint.responseResolved
        addFunction(name = endpoint.operationName.name) {
            addModifiers(KModifier.ABSTRACT, KModifier.SUSPEND)
            val responseType = getResponseTypeName(
                typeName = responseBody.getSchemaSuccessTypeName(withFlow = true),
                contentType = responseBody.successMediaType?.contentType,
            )
            if (config.apiResponse) {
                val apiResponseTypeSpec = endpoint.createApiResponseTypeSpec()
                apiResponseTypes += apiResponseTypeSpec
                returns(config.packageName.className(controllerName, apiResponseTypeSpec.name!!))
            } else
                returns(responseType.toSpringResponseEntity())
            addAnnotation(Poet.Spring.requestMapping) {
                addMember("method = [%T.%L]", Poet.Spring.requestMethod, endpoint.method.name.uppercase())
                addMember("value = [%S]", endpoint.path)
                responseBody.successContentType?.values?.takeIfNotEmpty()?.toList()?.also { types ->
                    addStringArrayMember(name = "produces", values = types)
                }
                // without parameters: Spring rejects a request whose parameter differs, e.g. `charset=iso-8859-1` for
                // `consumes = ["application/json; charset=utf-8"]`
                // not for an optional body bound as parts: only `@RequestBody(required = false)` lets a request
                // without a body pass `consumes`, so it would get a 415
                requestBody?.takeUnless { !it.required && requestBodyParts.isNotEmpty() }
                    ?.contentType?.essences?.takeIfNotEmpty()?.toList()?.also { types ->
                    addStringArrayMember(name = "consumes", values = types)
                }
            }
            if (endpoint.security.anySecurity && config.contextIfAnySecurity != null)
                addParameter(
                    name = paramNameResolver.resolve("ctx"),
                    type = config.contextIfAnySecurity,
                )
            if (config.addOperationContext)
                addParameter(
                    name = paramNameResolver.resolve("op"),
                    type = config.packageName.className(controllerName, endpoint.operationNameContextName),
                ) {
                    // without an annotation Spring binds the request onto it as a model attribute, which reads a
                    // form or multipart body before a @RequestBody can; the missing attribute leaves the default
                    addAnnotation(Poet.Spring.requestAttribute) {
                        addMember("name = %S", "de.quati.ogen.internal.operationContext")
                        addMember("required = false")
                    }
                    defaultValue(endpoint.operationNameContextName)
                }
            for (parameter in endpoint.parametersContents) {
                val (type, validation) = parameter.schema.validated(
                    type = parameter.schema.getTypeName(withFlow = false).poet.copy(nullable = parameter.isNullable),
                    nullable = parameter.isNullable,
                )
                addParameter(name = paramNameResolver.resolve(parameter.prettyName), type = type) {
                    addAnnotation(Poet.Spring.annotationClassName(parameter.type)) {
                        addMember("value = %S", parameter.name)
                        addMember("required = %L", !parameter.isNullable)
                    }
                    addAnnotations(validation)
                }
            }
            when {
                requestBody == null -> Unit

                requestBodyParts.isNotEmpty() -> requestBodyParts.forEach { part ->
                    val partType = part.springTypeName.copy(nullable = !part.required)
                    val (type, validation) = when (part.file) {
                        Endpoint.Part.File.NONE -> part.schema.validated(type = partType, nullable = !part.required)
                        else -> partType to emptyList()
                    }
                    addParameter(name = paramNameResolver.resolve(part.prettyName), type = type) {
                        addAnnotation(Poet.Spring.requestPart) {
                            addMember("value = %S", part.name)
                            addMember("required = %L", part.required)
                        }
                        addAnnotations(validation)
                    }
                }

                // a multipart body without parts (extra properties, or not an object) comes as all its parts
                requestBody.contentType is ContentType.Multipart -> addParameter(
                    name = paramNameResolver.resolve("parts"),
                    type = Poet.Spring.multiValueMap
                        .parameterizedBy(String::class.asClassName(), Poet.Spring.WebFlux.part)
                        .copy(nullable = !requestBody.required),
                ) {
                    addAnnotation(Poet.Spring.requestBody) {
                        addMember("required = %L", requestBody.required)
                    }
                }

                else -> {
                    val isJson = requestBody.contentType is ContentType.Json
                    val (type, validation) = when (val bodySchema = requestBody.schema.takeIf { isJson }) {
                        // a body without a JSON schema is read as is: Spring has no decoder for `Any` (415), but
                        // reads any media type into a `ByteArray`, and text into a `String`
                        null -> when {
                            isJson -> requestBody.typeName
                            requestBody.contentType?.values?.takeIfNotEmpty()?.all { it.startsWith("text/") } == true ->
                                String::class.asClassName()
                            else -> BYTE_ARRAY
                        }.copy(nullable = !requestBody.required) to emptyList()
                        else -> bodySchema.validated(type = requestBody.typeName, nullable = !requestBody.required)
                    }
                    // a body that is read as is keeps no name of its schema's type
                    val name = if (isJson) requestBody.prettyBodyName else "body"
                    addParameter(name = paramNameResolver.resolve(name), type = type) {
                        // @RequestBody is required by default, so an optional body that is left out would get a 400
                        addAnnotation(Poet.Spring.requestBody) {
                            if (!requestBody.required) addMember("required = false")
                        }
                        addAnnotations(validation)
                    }
                }
            }

            if (config.addOperationContext)
                operationContexts += endpoint.generateOperationContextTypeSpec {
                    if (!config.apiResponse)
                        addCreateResponseFunctions(endpoint = endpoint, controllerResponseTypeName = responseType)
                }
        }
    }

    apiResponseTypes.forEach { addType(it) }
    operationContexts.forEach { addType(it) }
}

/** The type of a parameter of this schema and its annotations, both with the constraints if they are generated. */
context(_: CodeGenContext)
private fun Component.Schema.validated(type: TypeName, nullable: Boolean): Pair<TypeName, List<AnnotationSpec>> =
    if (beanValidation) parameterValidation(type = type, nullable = nullable) else type to emptyList()

context(_: CodeGenContext)
private fun Endpoint.Response.Content?.bodyTypeName(): TypeName? = this?.content
    ?.firstOrNull() // TODO support multiple content types
    ?.let { content ->
        getResponseTypeName(
            typeName = content.schema?.getTypeName(withFlow = true)?.poet ?: Any::class.asClassName(),
            contentType = content.contentType,
        )
    }

/**
 * Creates the typed response of an endpoint: a single data class if the endpoint defines at most one response,
 * otherwise a sealed interface with one data class per response.
 */
context(_: CodeGenContext)
private fun Endpoint.createApiResponseTypeSpec(): TypeSpec {
    val name = operationName.name.oGenCapitalize() + "Response"
    val responses = distinctResponses
    val single = responses.singleOrNull()
    if (responses.isEmpty() || single != null) return buildApiResponseDataClass(
        name = name,
        code = single?.key ?: HttpCode.Explicit(200),
        response = single?.value?.objOrNull,
        superinterface = Poet.Lib.Server.Spring.apiResponse,
    )

    val nameResolver = NameConflictResolver(separator = "")
    return TypeSpec.interfaceBuilder(name)
        .addModifiers(KModifier.SEALED)
        .addSuperinterface(Poet.Lib.Server.Spring.apiResponse)
        .apply {
            val sealedName = ClassName("", name)
            responses.forEach { (code, response) ->
                addType(
                    buildApiResponseDataClass(
                        name = nameResolver.resolve(code.apiResponseName),
                        code = code,
                        response = response.objOrNull,
                        superinterface = sealedName,
                    )
                )
            }
        }
        .build()
}

context(_: CodeGenContext)
private fun buildApiResponseDataClass(
    name: String,
    code: HttpCode,
    response: Endpoint.Response.Content?,
    superinterface: TypeName,
): TypeSpec {
    val bodyType = response.bodyTypeName()?.takeIf { it != Unit::class.asClassName() }
    val statusCode = (code as? HttpCode.Explicit)?.code
    val constructor = FunSpec.constructorBuilder()
    val builder = TypeSpec.classBuilder(name)
        .apply { if (bodyType?.hasValueEquality != false) addModifiers(KModifier.DATA) }
        .addSuperinterface(superinterface)
    response?.description?.takeIf { it.isNotBlank() }?.also { builder.addKdoc("%L", it) }

    fun addConstructorProperty(name: String, type: TypeName, default: CodeBlock? = null) {
        constructor.addParameter(
            ParameterSpec.builder(name, type).apply { if (default != null) defaultValue(default) }.build()
        )
        builder.addProperty(
            PropertySpec.builder(name, type, KModifier.OVERRIDE).initializer("%N", name).build()
        )
    }

    if (statusCode == null)
        addConstructorProperty("status", Poet.Spring.httpStatusCodeInterface)
    else
        builder.addProperty(
            PropertySpec.builder("status", Poet.Spring.httpStatusCodeInterface, KModifier.OVERRIDE)
                .initializer(
                    httpStatusNames[statusCode]
                        ?.takeIf { statusCode !in deprecatedHttpStatusCodes }
                        ?.let { CodeBlock.of("%T.%L", Poet.Spring.httpStatusCode, it) }
                        ?: CodeBlock.of("%T.valueOf(%L)", Poet.Spring.httpStatusCodeInterface, statusCode)
                )
                .build()
        )
    if (bodyType != null)
        addConstructorProperty("body", bodyType)
    val contentTypes = response?.content?.flatMap { it.contentType.values }?.distinct().orEmpty()
    if (bodyType != null && contentTypes.isNotEmpty()) {
        val listType = List::class.asClassName().parameterizedBy(Poet.Spring.mediaType)
        builder.addProperty(
            PropertySpec.builder("contentTypes", listType, KModifier.OVERRIDE)
                .initializer(contentTypes.map { CodeBlock.of("%T.valueOf(%S)", Poet.Spring.mediaType, it) }
                    .joinToCode(prefix = "listOf(", suffix = ")"))
                .build()
        )
    }
    addConstructorProperty(
        name = "headers",
        type = Poet.Spring.httpHeaders,
        default = CodeBlock.of("%T.EMPTY", Poet.Spring.httpHeaders),
    )
    return builder.primaryConstructor(constructor.build()).build()
}

/** streamed (`Flow`) and untyped (`Any`, e.g. binary) bodies only have identity equality, so no data class for them */
private val TypeName.hasValueEquality
    get() = when (this) {
        is ParameterizedTypeName -> rawType != Poet.flow
        else -> copy(nullable = false) != Any::class.asClassName()
    }

/** codes whose `org.springframework.http.HttpStatus` enum entries are deprecated */
private val deprecatedHttpStatusCodes = setOf(102, 418, 509, 510)

context(_: CodeGenContext)
private fun TypeSpec.Builder.addCreateResponseFunctions(
    endpoint: Endpoint,
    controllerResponseTypeName: TypeName,
) {
    endpoint.distinctResponses
        .forEach { (code, response) ->
            val responseType = response.objOrNull.bodyTypeName()

            addFunction("createResponse${code.value.oGenCapitalize()}") {
                // A response without a body is built as ResponseEntity<Unit>.
                val castRequired = controllerResponseTypeName != (responseType ?: Unit::class.asClassName())
                val statusCodeInt = when (code) {
                    is HttpCode.Explicit -> code.code
                    is HttpCode.Default -> code.defaultCode
                    else -> null
                }
                if (castRequired)
                    addAnnotation(Suppress::class.asClassName()) { addMember("%S", "UNCHECKED_CAST") }
                if (statusCodeInt == null)
                    addParameter("status", Poet.Spring.httpStatusCode)
                if (responseType != null)
                    addParameter("body", responseType)
                addParameter(
                    "block", LambdaTypeName.get(
                        receiver = Poet.Spring.responseEntity.nestedClass("BodyBuilder"),
                        returnType = Unit::class.asClassName(),
                    )
                ) { defaultValue("{}") }
                returns(controllerResponseTypeName.toSpringResponseEntity())
                addCode {
                    add(
                        "return %T.status(%L).apply(block)",
                        Poet.Spring.responseEntity,
                        statusCodeInt ?: "status",
                    )
                    if (responseType == null)
                        add(".build<Unit>()")
                    else
                        add(".body<%T>(body)", responseType)
                    if (castRequired)
                        add(" as %T", controllerResponseTypeName.toSpringResponseEntity())
                }
            }
        }
}
