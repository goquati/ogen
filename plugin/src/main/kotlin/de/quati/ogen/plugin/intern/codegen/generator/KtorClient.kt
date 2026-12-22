package de.quati.ogen.plugin.intern.codegen.generator

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LambdaTypeName
import com.squareup.kotlinpoet.ParameterizedTypeName
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.asClassName
import com.squareup.kotlinpoet.buildCodeBlock
import de.quati.kotlin.util.poet.dsl.addClass
import de.quati.kotlin.util.poet.dsl.addCode
import de.quati.kotlin.util.poet.dsl.addCompanionObject
import de.quati.kotlin.util.poet.dsl.addFunction
import de.quati.kotlin.util.poet.dsl.addParameter
import de.quati.kotlin.util.poet.dsl.addProperty
import de.quati.kotlin.util.poet.dsl.getter
import de.quati.kotlin.util.poet.dsl.indent
import de.quati.kotlin.util.poet.dsl.primaryConstructor
import de.quati.kotlin.util.poet.dsl.addConstructorProperty
import de.quati.kotlin.util.poet.makeDifferent
import de.quati.kotlin.util.poet.NameConflictResolver
import de.quati.ogen.plugin.intern.DirectorySyncService
import de.quati.ogen.plugin.intern.codegen.CodeGenContext
import de.quati.ogen.plugin.intern.codegen.Poet
import de.quati.ogen.plugin.intern.codegen.getTypeName
import de.quati.ogen.plugin.intern.codegen.oGenCapitalize
import de.quati.ogen.plugin.intern.codegen.toParameterMapCodeBlock
import de.quati.ogen.plugin.intern.model.ContentType
import de.quati.ogen.plugin.intern.model.Endpoint
import de.quati.ogen.plugin.intern.model.HttpCode
import de.quati.ogen.plugin.intern.model.ParameterStyle
import de.quati.ogen.plugin.intern.model.config.GeneratorConfig
import de.quati.ogen.plugin.intern.model.essence


context(d: DirectorySyncService, c: CodeGenContext)
internal fun GeneratorConfig.ClientKtor.sync() {
    c.spec.paths.groupedByTag.forEach { (tag, endpoints) ->
        val controllerName = tag.prettyName(postfix = this@sync.postfix)
        d.sync(fileName = "$controllerName.kt") {
            addController(controllerName = controllerName, endpoints = endpoints)
        }
    }
}

private data class RequestBodyInfo(
    val name: String,
    val typeInfoName: String?,
    val typeName: TypeName,
    val body: Endpoint.RequestBodyResolved,
)

private data class PartInfo(
    val name: String,
    val prettyName: String,
    val typeName: TypeName,
    val required: Boolean,
    val file: Endpoint.Part.File,
) {
    // the name as it is written in code, escaped when it is a keyword
    val ref: String get() = CodeBlock.of("%N", prettyName).toString()
}

context(_: CodeGenContext)
private fun Endpoint.Part.toPartInfo(reservedNames: Set<String>) = PartInfo(
    name = name,
    prettyName = prettyName.makeDifferent(reservedNames),
    typeName = when (file) {
        Endpoint.Part.File.ONE -> Poet.Lib.Client.Ktor.fileUpload
        Endpoint.Part.File.MANY -> List::class.asClassName().parameterizedBy(Poet.Lib.Client.Ktor.fileUpload)
        Endpoint.Part.File.NONE -> schema.getTypeName(withFlow = false).poet
    },
    required = required,
    file = file,
)

private val streamContentTypes = setOf("application/x-ndjson", "application/ndjson")

private data class ResponseBodyInfo(
    val typeName: TypeName,
    val contentType: String?,
)

context(_: CodeGenContext)
private fun Endpoint.kdocCodeBlock(
    parameters: List<Endpoint.StringableParameter>,
    requestBodyInfo: RequestBodyInfo?,
    includeReturn: Boolean,
): CodeBlock? {
    val paramDocs = buildList {
        parameters.forEach { param -> param.description?.also { add(param.prettyName to it) } }
        requestBodyInfo?.also { info -> info.body.description?.also { add(info.name to it) } }
    }
    val returnDoc = if (includeReturn) responseResolved.data.entries
        .firstOrNull { it.key.isSuccess }?.value?.description
        ?: responseResolved.data.values.singleOrNull()?.description
    else null

    val sections = buildList {
        summary?.also { add(listOf(it)) }
        description?.also { add(listOf(it)) }
        if (paramDocs.isNotEmpty())
            add(paramDocs.map { (name, desc) -> "@param $name $desc" })
        returnDoc?.also { add(listOf("@return $it")) }
    }
    if (sections.isEmpty()) return null
    return buildCodeBlock {
        sections.forEachIndexed { index, lines ->
            if (index > 0) addStatement("")
            lines.forEach { addStatement("%L", it) }
        }
    }
}

context(c: CodeGenContext, config: GeneratorConfig.ClientKtor)
private fun FileSpec.Builder.addController(
    controllerName: String,
    endpoints: List<Endpoint>,
) = addClass(name = controllerName) {
    val className = config.packageName.className(controllerName)
    primaryConstructor {
        addConstructorProperty("client", Poet.Lib.Client.Ktor.httpClientOgen)
    }
    addCompanionObject {
        addProperty(
            name = controllerName.replaceFirstChar(Char::lowercaseChar),
            type = className
        ) {
            receiver(Poet.Lib.Client.Ktor.httpClientOgen)
            getter {
                addCode("return %T(this)", className)
            }
        }
    }

    with(NameConflictResolver()) {
        for (endpoint in endpoints)
            addEndpoint(
                controllerName = controllerName,
                endpoint = endpoint,
            )
    }
}

context(c: CodeGenContext, config: GeneratorConfig.ClientKtor, funNameResolver: NameConflictResolver)
private fun TypeSpec.Builder.addEndpoint(
    controllerName: String,
    endpoint: Endpoint,
) {
    val funName = funNameResolver.resolve(endpoint.operationName.name)
    val funNamePrepare = funNameResolver.resolve("prepare" + funName.replaceFirstChar(Char::titlecaseChar))
    val parameters = run {
        val paramNameResolver = NameConflictResolver(separator = "")
        endpoint.parameters.map { it.toStringableParameter }
            .map { it.copy(prettyName = paramNameResolver.resolve(it.prettyName)) }
    }
    val reservedNames = parameters.map { it.prettyName }.toSet()
    val blockName = "block".makeDifferent(reservedNames)
    val (responseBodyInfo, responseStreamBodyInfo) = endpoint.responseResolved.let { responseBody ->
        val contentType = responseBody.successMediaType?.contentType
        val typeName = when (contentType) {
            null -> Unit::class.asClassName()
            is ContentType.Unknown, is ContentType.Multipart -> Any::class.asClassName()
            is ContentType.Json -> responseBody.getSchemaSuccessTypeName(withFlow = false)
        }
        val contentTypeStream = contentType?.values
            ?.firstOrNull { it.essence in streamContentTypes }
        val innerListTypeName = (typeName as? ParameterizedTypeName)
            ?.takeIf { it.rawType == List::class.asClassName() }
            ?.typeArguments?.singleOrNull()
        val streamInfo = if (innerListTypeName != null && contentTypeStream != null)
            ResponseBodyInfo(
                typeName = innerListTypeName,
                contentType = contentTypeStream,
            ) else null
        val info = if (contentType?.preferredType?.essence !in streamContentTypes)
            ResponseBodyInfo(
                typeName = typeName,
                contentType = contentType?.preferredType,
            ) else null
        info to streamInfo
    }
    val requestBodyParts = run {
        val parts = endpoint.requestBodyResolved?.parts ?: emptyList()
        val taken = reservedNames.toMutableSet()
        parts.map { part -> part.toPartInfo(taken).also { taken += it.prettyName } }
    }
    val requestBodyInfo = endpoint.requestBodyResolved?.takeIf { requestBodyParts.isEmpty() }?.let { body ->
        val type = when (body.contentType) {
            null, is ContentType.Unknown, is ContentType.Multipart -> null
            is ContentType.Json -> body.typeName
        }
        // like in the Spring server, a body that isn't JSON keeps no name of its schema's type
        val name = (if (type != null) body.prettyBodyName else "body").makeDifferent(reservedNames)
        RequestBodyInfo(
            name = name,
            typeName = type ?: Any::class.asClassName(),
            body = body,
            typeInfoName = "bodyType".takeIf { type == null }?.makeDifferent(reservedNames),
        )
    }
    val paramNames = parameters.map { it.prettyName } + requestBodyParts.map { it.prettyName } + listOfNotNull(
        requestBodyInfo?.name,
        requestBodyInfo?.typeInfoName,
        blockName,
    )
    val acceptParamName = "acceptContentType".makeDifferent(paramNames)

    fun FunSpec.Builder.addParams(block: FunSpec.Builder.() -> Unit) {
        parameters.forEach { param ->
            addParameter(
                name = param.prettyName,
                type = param.type.copy(nullable = param.nullable),
            ) {
                if (param.nullable) defaultValue("null")
            }
        }
        requestBodyParts.forEach { part ->
            addParameter(
                name = part.prettyName,
                type = part.typeName.copy(nullable = !part.required),
            ) {
                if (!part.required) defaultValue("null")
            }
        }
        requestBodyInfo?.also { bodyInfo ->
            addParameter(
                name = bodyInfo.name,
                type = bodyInfo.typeName.copy(nullable = !bodyInfo.body.required)
            ) {
                if (!bodyInfo.body.required) defaultValue("null")
            }
            // an optional body can be left out without a type; one that is sent without falls back to its class
            if (bodyInfo.typeInfoName != null)
                addParameter(
                    name = bodyInfo.typeInfoName,
                    type = Poet.Ktor.typeInfo.copy(nullable = !bodyInfo.body.required),
                ) {
                    if (!bodyInfo.body.required) defaultValue("null")
                }
        }
        block()
        addParameter(
            name = blockName,
            type = LambdaTypeName.get(receiver = Poet.Ktor.httpRequestBuilder, returnType = Unit::class.asClassName())
        ) { defaultValue("{}") }
    }

    val kdocWithReturn = endpoint.kdocCodeBlock(parameters, requestBodyInfo, includeReturn = true)
    val kdocWithoutReturn = endpoint.kdocCodeBlock(parameters, requestBodyInfo, includeReturn = false)

    responseBodyInfo?.also { info ->
        val responseType = endpoint.buildClientResponseTypeSpec(name = funName.oGenCapitalize() + "Response")
        addType(responseType.spec)
        val responseTypeName = config.packageName.className(controllerName, responseType.spec.name!!)
        val responseName = "response".makeDifferent(paramNames + acceptParamName)
        addFunction(funName) {
            kdocWithReturn?.also { addKdoc(it) }
            addParams {}
            addModifiers(KModifier.SUSPEND)
            returns(responseTypeName)
            addCode("val %N = $funNamePrepare(\n", responseName)
            paramNames.forEach { paramName ->
                addCode("    %N = %N,\n", paramName, paramName)
            }
            addCode(
                "    $acceptParamName = %L,\n",
                info.contentType?.let { Poet.Ktor.contentTypeCodeBlock(it) } ?: "null",
            )
            addCode(").execute()\n")
            addCode {
                beginControlFlow("return when (%N.status.value)", responseName)
                responseType.cases.forEach { case ->
                    val range = case.code.range
                    when {
                        case.code is HttpCode.Explicit -> add("%L -> ", case.code.code)
                        range != null -> add("in %L..%L -> ", range.first, range.last)
                        else -> add("else -> ")
                    }
                    add("%T(%N)\n", responseType.caseTypeName(responseTypeName, case), responseName)
                }
                // a status the spec doesn't define throws, like Ktor's `expectSuccess` does on an error status
                if (responseType.cases.none { it.code == HttpCode.Default })
                    add("else -> throw %N.%T()\n", responseName, Poet.Lib.Client.Ktor.toResponseException)
                endControlFlow()
            }
        }
    }
    responseStreamBodyInfo?.also { info ->
        addFunction(funNameResolver.resolve(funName + "AsFlow")) {
            kdocWithReturn?.also { addKdoc(it) }
            addParams {}
            addModifiers(KModifier.SUSPEND)
            returns(Poet.flow.parameterizedBy(info.typeName))
            addCode("val stmt = $funNamePrepare(\n")
            paramNames.forEach { paramName ->
                addCode("    %N = %N,\n", paramName, paramName)
            }
            addCode("    $acceptParamName = %L,\n", Poet.Ktor.contentTypeCodeBlock(info.contentType!!))
            addCode(")\n")
            addCode(
                "return this@$controllerName.client.%T<%T>(stmt)",
                Poet.Lib.Client.Ktor.bodyAsFlow,
                info.typeName,
            )
        }
    }

    addFunction(name = funNamePrepare) {
        kdocWithoutReturn?.also { addKdoc(it) }
        addParams {
            addParameter(acceptParamName, Poet.Ktor.contentType.copy(nullable = true)) {
                defaultValue("null")
            }
        }
        addModifiers(KModifier.SUSPEND)
        returns(Poet.Ktor.httpStatement)
        addCode {
            add("return this@$controllerName.client.httpClient.%T {\n", Poet.Ktor.Request.prepareRequest)
            indent {
                addStatement("this.method = %L", endpoint.method.ktorCode)
                addStatement(
                    "this.attributes[%T] = %L",
                    Poet.Lib.Client.Ktor.ogenAuthAttr,
                    securityRequirementListCodeBlock(endpoint.security)
                )
                addPath(
                    controllerName = controllerName,
                    path = endpoint.path,
                    params = parameters,
                )
                parameters.forEach { param ->
                    addParam(param)
                }
                addStatement("%L?.also { this.%T(it) }", acceptParamName, Poet.Ktor.Request.accept)
                if (requestBodyParts.isNotEmpty())
                    addMultipartRequestBody(
                        parts = requestBodyParts,
                        optional = endpoint.requestBodyResolved?.required == false,
                    )
                if (requestBodyInfo != null)
                    addRequestBody(requestBodyInfo)
                addStatement("this@$controllerName.client.baseModifier(this)")
                addStatement("$blockName(this)")
            }
            add("}")
        }
    }
}

context(_: CodeGenContext)
private fun CodeBlock.Builder.addParam(param: Endpoint.StringableParameter) {
    val setterTypeName = when (param.inType) {
        Endpoint.Parameter.Type.QUERY ->
            if (param.isList) Poet.Lib.Client.Ktor.listParameter else Poet.Ktor.Request.parameter
        Endpoint.Parameter.Type.HEADER ->
            if (param.isList) Poet.Lib.Client.Ktor.listHeader else Poet.Ktor.Request.header
        Endpoint.Parameter.Type.COOKIE ->
            if (param.isList) Poet.Lib.Client.Ktor.listCookie
            else if (param.style == ParameterStyle.COOKIE) Poet.Lib.Client.Ktor.rawCookie
            else Poet.Ktor.Request.cookie
        Endpoint.Parameter.Type.PATH -> return
    }
    val listArgument = when {
        !param.isList -> null
        param.inType == Endpoint.Parameter.Type.COOKIE -> CodeBlock.of(
            ", explode = %L%L", param.explode, if (param.style == ParameterStyle.COOKIE) ", raw = true" else "",
        )
        param.inType == Endpoint.Parameter.Type.QUERY && !param.explode -> when (param.style) {
            ParameterStyle.SPACE_DELIMITED -> "SPACE"
            ParameterStyle.PIPE_DELIMITED -> "PIPE"
            else -> "COMMA"
        }.let { CodeBlock.of(", delimiter = %T.%L", Poet.Lib.Client.Ktor.listDelimiter, it) }
        else -> null
    } ?: CodeBlock.of("")
    if (param.nullable)
        add("if (%N != null) ", param.prettyName)
    add(
        "this.%T(%S, %N%L%L)\n",
        setterTypeName, param.name,
        param.prettyName, param.toStringCodeBlock, listArgument,
    )
}

context(_: CodeGenContext, _: GeneratorConfig.ClientKtor)
private fun CodeBlock.Builder.addPath(
    controllerName: String,
    path: String,
    params: List<Endpoint.StringableParameter>,
) {
    add("this@$controllerName.client.buildEncodedUrl(\n")
    indent {
        add("path = %S,\n", path)
        add("encodedParams = %L,\n", params.filter { it.inType == Endpoint.Parameter.Type.PATH }.toParameterMapCodeBlock())
    }
    add(").also(this::%T)\n", Poet.Ktor.Request.url)
}

context(_: CodeGenContext)
private fun CodeBlock.Builder.addMultipartRequestBody(parts: List<PartInfo>, optional: Boolean) {
    // an optional body whose parts are all left out is sent as no body at all, not as an empty form
    // a list of files that is empty adds no part either
    if (optional) beginControlFlow("if (%L)", parts.joinToString(" || ") {
        if (it.file == Endpoint.Part.File.MANY) "!${it.ref}.isNullOrEmpty()" else "${it.ref} != null"
    })
    addStatement(
        "this.%T(%T(%T {",
        Poet.Ktor.Request.setBody,
        Poet.Ktor.Request.multiPartFormDataContent,
        Poet.Ktor.Request.formData,
    )
    indent {
        parts.forEach { part -> addPart(part) }
    }
    addStatement("}))")
    if (optional) endControlFlow()
}

context(_: CodeGenContext)
private fun CodeBlock.Builder.addPart(part: PartInfo) {
    val access = part.ref
    when (part.file) {
        Endpoint.Part.File.NONE -> {
            if (!part.required) add("if (%L != null) ", access)
            val isString = part.typeName.copy(nullable = false) == String::class.asClassName()
            addStatement("append(%S, %L%L)", part.name, access, if (isString) "" else ".toString()")
        }

        Endpoint.Part.File.ONE -> {
            if (!part.required) add("if (%L != null) ", access)
            addFileAppend(wireName = part.name, access = access)
        }

        Endpoint.Part.File.MANY -> {
            addStatement("%L%L.forEach { file ->", access, if (part.required) "" else "?")
            indent { addFileAppend(wireName = part.name, access = "file") }
            addStatement("}")
        }
    }
}

private fun CodeBlock.Builder.addFileAppend(wireName: String, access: String) {
    addStatement("append(%S, %L.content, %T.build {", wireName, access, Poet.Ktor.headers)
    indent {
        addStatement(
            "append(%T.ContentDisposition, %P)",
            Poet.Ktor.httpHeaders,
            "filename=\"\${$access.fileName}\"",
        )
        addStatement("%L.contentType?.also { append(%T.ContentType, it) }", access, Poet.Ktor.httpHeaders)
    }
    addStatement("})")
}

private fun CodeBlock.Builder.addRequestBody(info: RequestBodyInfo) {
    // an optional body that is left out is sent as no body at all, not as a JSON `null`; so an optional body
    // whose schema is nullable can't be sent as an explicit `null`
    val optional = !info.body.required
    if (optional) beginControlFlow("if (%L != null)", info.name)
    val contentType = info.body.contentType?.preferredType
    if (contentType != null)
        addStatement("this.%T(%L)", Poet.Ktor.contentTypeFun, Poet.Ktor.contentTypeCodeBlock(contentType))
    addStatement("this.%T(%L)", Poet.Ktor.Request.setBody, buildCodeBlock {
        add(info.name)
        when {
            info.typeInfoName == null -> Unit
            optional -> add(", %L ?: %T(%L::class)", info.typeInfoName, Poet.Ktor.typeInfo, info.name)
            else -> add(", %L", info.typeInfoName)
        }
    })
    if (optional) endControlFlow()
}

private data class ClientResponseCase(
    val name: String,
    /** the status code or range it matches; [HttpCode.Default] matches any other status */
    val code: HttpCode,
    val bodyType: TypeName?,
)

private class ClientResponseType(
    val spec: TypeSpec,
    /** in the order a status is matched: explicit codes, then ranges, then the rest */
    val cases: List<ClientResponseCase>,
) {
    /** a single response is the response type itself, several are its nested classes */
    fun caseTypeName(responseTypeName: ClassName, case: ClientResponseCase) =
        if (cases.size == 1) responseTypeName else responseTypeName.nestedClass(case.name)
}

/**
 * The typed response of an endpoint: a single class for a single response, otherwise a sealed interface with a class
 * per response, named like the cases of the Spring server's `apiResponse`. A status the spec doesn't define falls back
 * to `default`; without one, the generated function throws. A status code the spec writes in an unknown form matches
 * no status, so it gets no case.
 */
context(_: CodeGenContext)
private fun Endpoint.buildClientResponseTypeSpec(name: String): ClientResponseType {
    val responses = distinctResponses.filter { (code, _) -> code !is HttpCode.Unknown }
        .sortedBy { (code, _) ->
            when {
                code is HttpCode.Explicit -> 0
                code.range != null -> 1
                else -> 2
            }
        }
        .map { (code, response) -> code to response.objOrNull }

    // like the Spring server's `apiResponse`: a single class for a single response, a sealed interface for several
    responses.singleOrNull()?.also { (code, content) ->
        val case = ClientResponseCase(name = name, code = code, bodyType = content.clientBodyTypeName())
        val spec = buildClientResponseCase(
            case = case,
            description = content?.description,
            superinterface = Poet.Lib.Client.Ktor.apiResponse,
        )
        return ClientResponseType(spec = spec, cases = listOf(case))
    }
    // without any response in the spec, there is nothing to check a status against: any status is taken
    if (responses.isEmpty()) {
        val case = ClientResponseCase(name = name, code = HttpCode.Default, bodyType = null)
        val spec =
            buildClientResponseCase(case = case, description = null, superinterface = Poet.Lib.Client.Ktor.apiResponse)
        return ClientResponseType(spec = spec, cases = listOf(case))
    }

    val nameResolver = NameConflictResolver(separator = "")
    val sealedName = ClassName("", name)
    val cases = responses.map { (code, content) ->
        ClientResponseCase(
            name = nameResolver.resolve(code.apiResponseName),
            code = code,
            bodyType = content.clientBodyTypeName(),
        )
    }
    val spec = TypeSpec.interfaceBuilder(name)
        .addModifiers(KModifier.SEALED)
        .addSuperinterface(Poet.Lib.Client.Ktor.apiResponse)
        .addTypes(responses.zip(cases) { (_, content), case ->
            buildClientResponseCase(case = case, description = content?.description, superinterface = sealedName)
        })
        .apply { addSuccessShortcuts(sealedName = sealedName, cases = cases) }
        .build()
    return ClientResponseType(spec = spec, cases = cases)
}

/**
 * Shortcuts to the success case, for a caller who only wants that one (e.g. while trying out an API); only if there is
 * exactly one, as with several (e.g. 200 and 202) it would be ambiguous which one is meant.
 */
private fun TypeSpec.Builder.addSuccessShortcuts(sealedName: ClassName, cases: List<ClientResponseCase>) {
    val success = cases.singleOrNull { case ->
        val code = case.code
        code == HttpCode.Success || (code is HttpCode.Explicit && code.code in 200..299)
    } ?: return
    val successTypeName = sealedName.nestedClass(success.name)
    addFunction(
        FunSpec.builder("successOrNull")
            .addKdoc("The [%L] response, or `null` for any other.", success.name)
            .returns(successTypeName.copy(nullable = true))
            .addStatement("return this as? %T", successTypeName)
            .build()
    )
    if (success.bodyType != null)
        addFunction(
            FunSpec.builder("successBody")
                .addKdoc(
                    "The body of the [%L] response; any other throws the `ResponseException` Ktor's `expectSuccess` " +
                        "would throw.",
                    success.name,
                )
                .addModifiers(KModifier.SUSPEND)
                .returns(success.bodyType)
                .beginControlFlow("return when (this)")
                .addStatement("is %T -> body()", successTypeName)
                .addStatement("else -> throw raw.%T()", Poet.Lib.Client.Ktor.toResponseException)
                .endControlFlow()
                .build()
        )
}

/**
 * The type `body()` decodes a response's body as: that of its JSON content, as the generated code speaks JSON; `null`
 * for a response without a body, a body that isn't JSON or one without a schema, which are left in the raw response.
 */
context(_: CodeGenContext)
private fun Endpoint.Response.Content?.clientBodyTypeName(): TypeName? = this?.content
    ?.firstOrNull { it.contentType is ContentType.Json && it.contentType.preferredType.essence !in streamContentTypes }
    ?.schema?.getTypeName(withFlow = false)?.poet

private fun buildClientResponseCase(
    case: ClientResponseCase,
    description: String?,
    superinterface: TypeName,
): TypeSpec {
    val constructor = FunSpec.constructorBuilder()
        .addParameter("raw", Poet.Ktor.httpResponse)
    val builder = TypeSpec.classBuilder(case.name)
        .addSuperinterface(superinterface)
        .addProperty(PropertySpec.builder("raw", Poet.Ktor.httpResponse, KModifier.OVERRIDE).initializer("raw").build())
    description?.takeIf { it.isNotBlank() }?.also { builder.addKdoc("%L", it) }
    // decoded only when asked for, so a body that doesn't match the spec (e.g. a proxy's error page) throws there, and
    // not before the caller has the case and its status; the response is held in memory, so it can be read again
    if (case.bodyType != null)
        builder.addFunction(
            FunSpec.builder("body")
                .addModifiers(KModifier.SUSPEND)
                .returns(case.bodyType)
                .addStatement("return raw.%T<%T>()", Poet.Ktor.Call.body, case.bodyType)
                .build()
        )
    return builder.primaryConstructor(constructor.build()).build()
}
