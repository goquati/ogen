package de.quati.ogen.client.ktor

import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode

/**
 * A typed response of a generated client function: each operation has a sealed interface extending this one, with a
 * case per response its spec defines. A status the spec doesn't define goes to its `default` response; without one,
 * the function throws the [io.ktor.client.plugins.ResponseException] from [toResponseException].
 */
public interface ApiResponse {
    /** The response as Ktor received it, e.g. for its headers or a body that isn't JSON. */
    public val raw: HttpResponse

    public val status: HttpStatusCode get() = raw.status
}
