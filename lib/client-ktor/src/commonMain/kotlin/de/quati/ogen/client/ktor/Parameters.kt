package de.quati.ogen.client.ktor

import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.cookie
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart

/*
 * Encodes the parameters of the generated functions as OpenAPI's `style` and `explode` say. An empty list is left out,
 * as in RFC 6570, which OpenAPI refers to.
 */

/**
 * Adds a query parameter that is a list: once per value (`ids=1&ids=2`), or with a [delimiter] once with all values
 * (`ids=1,2`). The delimiter is told apart from the same character in a value, which is percent-encoded.
 */
public fun HttpRequestBuilder.listParameter(name: String, values: List<String>, delimiter: ListDelimiter? = null) {
    if (values.isEmpty()) return
    val encoded = values.map { it.encodeURLParameter() }
    val encodedName = name.encodeURLParameter()
    if (delimiter == null) encoded.forEach { url.encodedParameters.append(encodedName, it) }
    else url.encodedParameters.append(encodedName, encoded.joinToString(delimiter.encoded))
}

/** What separates the values of a list in a single query parameter. */
public enum class ListDelimiter(internal val encoded: String) {
    /** `style: form` */
    COMMA(","),

    /** `style: spaceDelimited` */
    SPACE("%20"),

    /** `style: pipeDelimited` */
    PIPE("%7C"),
}

/** Adds a header that is a list (`1,2`). A header has no escaping, so a comma in a value reads as a separator. */
public fun HttpRequestBuilder.listHeader(name: String, values: List<String>) {
    if (values.isNotEmpty()) header(name, values.joinToString(","))
}

/**
 * Adds a cookie that is a list: with [explode] once per value (`ids=1; ids=2`), otherwise once with all values. The
 * values are percent-encoded unless [raw], for `style: cookie`. Ktor's `HttpCookies` plugin keeps one cookie per name,
 * so with it only the last value of an exploded list is sent.
 */
public fun HttpRequestBuilder.listCookie(name: String, values: List<String>, explode: Boolean, raw: Boolean = false) {
    if (values.isEmpty()) return
    val cookies = if (explode) values else listOf(values.joinToString(","))
    cookies.forEach { if (raw) rawCookie(name, it) else cookie(name, it) }
}

/** Adds a cookie whose [value] is sent as it is, without percent-encoding: `style: cookie`. */
public fun HttpRequestBuilder.rawCookie(name: String, value: String) {
    val present = headers[HttpHeaders.Cookie]
    headers[HttpHeaders.Cookie] = if (present == null) "$name=$value" else "$present; $name=$value"
}

/** The `style` of a path parameter. */
public enum class PathStyle {
    /** `5` or `1,2` */
    SIMPLE,

    /** `.5` or `.1,2`, exploded `.1.2` */
    LABEL,

    /** `;id=5` or `;id=1,2`, exploded `;id=1;id=2` */
    MATRIX,
}

/** The percent-encoded [value] of a path parameter, for [HttpClientOgen.buildEncodedUrl]. */
public fun encodePathParameter(name: String, value: String, style: PathStyle = PathStyle.SIMPLE): String =
    when (style) {
        PathStyle.SIMPLE -> value.encodeURLPathPart()
        PathStyle.LABEL, PathStyle.MATRIX -> encodePathParameter(name, listOf(value), style)
    }

/**
 * The percent-encoded [values] of a path parameter that is a list, for [HttpClientOgen.buildEncodedUrl]. A separator in a
 * value is percent-encoded, except for a `.`, which a URL can't tell from an encoded one.
 */
public fun encodePathParameter(
    name: String,
    values: List<String>,
    style: PathStyle = PathStyle.SIMPLE,
    explode: Boolean = false,
): String {
    if (values.isEmpty()) return ""
    val encoded = values.map { it.encodeURLParameter() }
    return when (style) {
        PathStyle.SIMPLE -> encoded.joinToString(",")
        PathStyle.LABEL -> encoded.joinToString(if (explode) "." else ",", prefix = ".")
        PathStyle.MATRIX -> {
            val prefix = ";${name.encodeURLParameter()}="
            encoded.joinToString(if (explode) prefix else ",", prefix = prefix)
        }
    }
}
