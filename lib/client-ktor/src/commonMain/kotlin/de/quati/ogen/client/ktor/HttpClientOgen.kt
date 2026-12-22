package de.quati.ogen.client.ktor

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.http.Url
import io.ktor.http.appendEncodedPathSegments
import io.ktor.http.buildUrl
import io.ktor.http.encodeURLPathPart
import io.ktor.http.takeFrom
import kotlinx.serialization.json.Json

public interface HttpClientOgen {
    public val httpClient: HttpClient
    public val baseUrl: String
    public val baseModifier: HttpRequestBuilder.() -> Unit
    public val json: Json

    public class Base(
        public override val httpClient: HttpClient,
        public override val baseUrl: String,
        public override val baseModifier: HttpRequestBuilder.() -> Unit = {},
        public override val json: Json = Json {
            encodeDefaults = false      // omit Undefined (defaults)
            explicitNulls = true        // keep "field": null when Some(null)
        },
    ): HttpClientOgen

    /**
     * The URL of a [path] template below [baseUrl]. [encodedParams] are the values of its variables by name, already
     * percent-encoded (see [encodePathParameter]); the text of the template is encoded here.
     */
    public fun buildEncodedUrl(path: String, encodedParams: Map<String, String>): Url = buildUrl {
        takeFrom(baseUrl)
        val segments = path.trimStart('/').split('/').map { segment ->
            buildString {
                var end = 0
                for (variable in pathVariable.findAll(segment)) {
                    val value = encodedParams[variable.groupValues[1]] ?: continue
                    append(segment.substring(end, variable.range.first).encodeURLPathPart())
                    append(value)
                    end = variable.range.last + 1
                }
                append(segment.substring(end).encodeURLPathPart())
            }
        }
        appendEncodedPathSegments(segments)
    }
}

private val pathVariable = Regex("\\{([^{}]+)\\}")
