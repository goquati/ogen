package de.quati.ogen.plugin.intern.codegen

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.TypeName
import de.quati.kotlin.util.poet.PackageName
import de.quati.kotlin.util.poet.dsl.buildAnnotationSpec
import de.quati.ogen.plugin.intern.model.Endpoint

internal object Poet {
    val jvmInline = ClassName("kotlin.jvm", "JvmInline")
    val serializer = ClassName("kotlinx.serialization.builtins", "serializer")
    val nullable = ClassName("kotlinx.serialization.builtins", "nullable")
    val kSerializer = ClassName("kotlinx.serialization", "KSerializer")
    val option = ClassName("de.quati.kotlin.util", "Option")
    val mapSerializer = ClassName("kotlinx.serialization.builtins", "MapSerializer")
    val listSerializer = ClassName("kotlinx.serialization.builtins", "ListSerializer")
    val serialDescriptor = ClassName("kotlinx.serialization.descriptors", "SerialDescriptor")
    val serializationException = ClassName("kotlinx.serialization", "SerializationException")
    val experimentalSerializationApi = ClassName("kotlinx.serialization", "ExperimentalSerializationApi")
    val json = ClassName("kotlinx.serialization.json", "Json")
    val transient = ClassName("kotlinx.serialization", "Transient")
    val keepGeneratedSerializer = ClassName("kotlinx.serialization", "KeepGeneratedSerializer")
    fun optIn(marker: ClassName) = buildAnnotationSpec(packageName = "kotlin", className = "OptIn") {
        addMember("%T::class", marker)
    }
    val flow = ClassName("kotlinx.coroutines.flow", "Flow")
    val flowFun = ClassName("kotlinx.coroutines.flow", "flow")

    fun serializable(with: TypeName? = null) = buildAnnotationSpec(
        packageName = "kotlinx.serialization",
        className = "Serializable",
    ) {
        if (with != null)
            addMember("with = %T::class", with)
    }

    fun serialName(value: String) = buildAnnotationSpec(
        packageName = "kotlinx.serialization",
        className = "SerialName",
    ) {
        addMember("value = %S", value)
    }

    fun jsonClassDiscriminator(value: String) = buildAnnotationSpec(
        packageName = "kotlinx.serialization.json",
        className = "JsonClassDiscriminator",
    ) {
        addMember("%S", value)
    }

    object Ktor {
        object Request {
            val parameter = ClassName("io.ktor.client.request", "parameter")
            val header = ClassName("io.ktor.client.request", "header")
            val cookie = ClassName("io.ktor.client.request", "cookie")
            val accept = ClassName("io.ktor.client.request", "accept")
            val url = ClassName("io.ktor.client.request", "url")
            val prepareRequest = ClassName("io.ktor.client.request", "prepareRequest")
            val httpRequestBuilder = ClassName("io.ktor.client.request", "HttpRequestBuilder")
            val setBody = ClassName("io.ktor.client.request", "setBody")
            val multiPartFormDataContent =
                ClassName("io.ktor.client.request.forms", "MultiPartFormDataContent")
            val formData = ClassName("io.ktor.client.request.forms", "formData")
        }

        object Call {
            val body = ClassName("io.ktor.client.call", "body")
        }

        val url = ClassName("io.ktor.http", "Url")
        val httpMethod = ClassName("io.ktor.http", "HttpMethod")
        val headers = ClassName("io.ktor.http", "Headers")
        val httpHeaders = ClassName("io.ktor.http", "HttpHeaders")
        val contentType = ClassName("io.ktor.http", "ContentType")
        fun contentTypeCodeBlock(type: String) = when (type) {
            "application/json" -> CodeBlock.of("%T.Application.Json", contentType)
            "application/octet-stream" -> CodeBlock.of("%T.Application.OctetStream", contentType)
            else -> CodeBlock.of("%T.parse(%S)", contentType, type)
        }

        val contentTypeFun = ClassName("io.ktor.http", "contentType")
        val httpResponse = ClassName("io.ktor.client.statement", "HttpResponse")
        val httpStatusCode = ClassName("io.ktor.http", "HttpStatusCode")
        val typeInfo = ClassName("io.ktor.util.reflect", "TypeInfo")
        val typeInfoFun = ClassName("io.ktor.util.reflect", "typeInfo")
        val httpRequestBuilder = ClassName("io.ktor.client.request", "HttpRequestBuilder")
        val takeFrom = ClassName("io.ktor.http", "takeFrom")
        val appendPathSegments = ClassName("io.ktor.http", "appendPathSegments")
        val buildUrl = ClassName("io.ktor.http", "buildUrl")
        val httpClient = ClassName("io.ktor.client", "HttpClient")
        val attributeKey = ClassName("io.ktor.util", "AttributeKey")
        val httpStatement = ClassName("io.ktor.client.statement", "HttpStatement")
        val bodyAsChannel = ClassName("io.ktor.client.statement", "bodyAsChannel")
        val readLine = ClassName("io.ktor.utils.io", "readLine")
    }

    object Lib {

        object Core {
            private val packageName get() = PackageName("de.quati.ogen.core")

            val securityRequirementObject get() = packageName.className("SecurityRequirementObject")
            val securityRequirement get() = packageName.className("SecurityRequirement")

            val optionSerializer = packageName.className("OptionSerializer")
            val valueSerializer = packageName.className("ValueSerializer")
            val additionalPropertiesSerializer = packageName.className("AdditionalPropertiesSerializer")
            val operationContext = packageName.className("OperationContext")
        }

        object Server {
            object Spring {
                private val packageName get() = PackageName("de.quati.ogen.server.spring")

                val apiResponse = packageName.className("ApiResponse")
            }
        }

        object Client {
            object Ktor {
                private val packageName get() = PackageName("de.quati.ogen.client.ktor")

                val apiResponse = packageName.className("ApiResponse")
                val fileUpload = packageName.className("FileUpload")
                val httpClientOgen = packageName.className("HttpClientOgen")
                val encodePathParameter = packageName.className("encodePathParameter")
                val pathStyle = packageName.className("PathStyle")
                val listParameter = packageName.className("listParameter")
                val listDelimiter = packageName.className("ListDelimiter")
                val listHeader = packageName.className("listHeader")
                val rawCookie = packageName.className("rawCookie")
                val listCookie = packageName.className("listCookie")
                val bodyAsFlow = packageName.className("bodyAsFlow")
                val toResponseException = packageName.className("toResponseException")
                val ogenAuthAttr = packageName.className("ogenAuthAttr")
            }
        }
    }

    /** Jakarta Bean Validation annotations. */
    object Validation {
        private const val PACKAGE = "jakarta.validation.constraints"
        private const val MULTIPLATFORM_PACKAGE = "de.quati.ogen.core.validation"
        val valid = ClassName("jakarta.validation", "Valid")
        val size = ClassName(PACKAGE, "Size")
        val pattern = ClassName(PACKAGE, "Pattern")
        val email = ClassName(PACKAGE, "Email")
        val min = ClassName(PACKAGE, "Min")
        val max = ClassName(PACKAGE, "Max")
        val decimalMin = ClassName(PACKAGE, "DecimalMin")
        val decimalMax = ClassName(PACKAGE, "DecimalMax")

        /** Constraints of `de.quati.ogen:core` for keywords Jakarta has none for, on all platforms. */
        val multipleOf = ClassName(MULTIPLATFORM_PACKAGE, "MultipleOf")
        val uniqueItems = ClassName(MULTIPLATFORM_PACKAGE, "UniqueItems")

        /**
         * The annotation of `de.quati.ogen:core` standing for this Jakarta one in multiplatform common code:
         * on the JVM it is the Jakarta annotation, on other platforms the compiler drops it.
         */
        fun multiplatform(jakarta: ClassName) = ClassName(MULTIPLATFORM_PACKAGE, jakarta.simpleNames)
    }

    object Spring {
        val configuration = buildAnnotationSpec("org.springframework.context.annotation", "Configuration")
        val restController = buildAnnotationSpec("org.springframework.web.bind.annotation", "RestController")
        val formatterRegistry = ClassName("org.springframework.format", "FormatterRegistry")
        val requestMethod = ClassName("org.springframework.web.bind.annotation", "RequestMethod")
        val requestMapping = ClassName("org.springframework.web.bind.annotation", "RequestMapping")
        val requestBody = ClassName("org.springframework.web.bind.annotation", "RequestBody")
        val requestPart = ClassName("org.springframework.web.bind.annotation", "RequestPart")
        val requestAttribute = ClassName("org.springframework.web.bind.annotation", "RequestAttribute")
        val responseEntity = ClassName("org.springframework.http", "ResponseEntity")
        val multiValueMap = ClassName("org.springframework.util", "MultiValueMap")
        val httpStatusCode = ClassName("org.springframework.http", "HttpStatus")
        val httpStatusCodeInterface = ClassName("org.springframework.http", "HttpStatusCode")
        val httpHeaders = ClassName("org.springframework.http", "HttpHeaders")
        val mediaType = ClassName("org.springframework.http", "MediaType")
        fun annotationClassName(type: Endpoint.Parameter.Type) = when (type) {
            Endpoint.Parameter.Type.PATH -> "PathVariable"
            Endpoint.Parameter.Type.QUERY -> "RequestParam"
            Endpoint.Parameter.Type.HEADER -> "RequestHeader"
            Endpoint.Parameter.Type.COOKIE -> "CookieValue"
        }.let { ClassName("org.springframework.web.bind.annotation", it) }

        object WebFlux {
            val webFluxConfigurer =
                ClassName("org.springframework.web.reactive.config", "WebFluxConfigurer")

            val filePart = ClassName("org.springframework.http.codec.multipart", "FilePart")
            val part = ClassName("org.springframework.http.codec.multipart", "Part")
        }
    }
}