package de.quati.ogen.client.ktor

import de.quati.ogen.core.SecurityRequirement
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.RedirectResponseException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.HttpStatement
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import io.ktor.util.AttributeKey
import io.ktor.utils.io.readLine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

public val ogenAuthAttr: AttributeKey<List<SecurityRequirement>> = AttributeKey("ogenAuth")

public fun HttpRequestBuilder.getOgenAuthNotes(): List<SecurityRequirement> =
    attributes.getOrNull(ogenAuthAttr) ?: emptyList()

public suspend fun <T, CLIENT : HttpClientOgen> CLIENT.use(
    block: suspend (CLIENT) -> T,
): T = httpClient.use {
    block(this)
}

/**
 * The items of a streamed (`application/x-ndjson`) response, one per line. A status that isn't a success throws the
 * [ResponseException] Ktor's `expectSuccess` would throw, instead of reading the error body as items.
 */
public inline fun <reified T> HttpClientOgen.bodyAsFlow(stmt: HttpStatement): Flow<T> = flow {
    stmt.execute { res ->
        if (!res.status.isSuccess()) throw res.toResponseException()
        val channel = res.bodyAsChannel()
        while (true) {
            val line = channel.readLine() ?: break
            if (line.isBlank()) continue
            emit(json.decodeFromString<T>(line))
        }
    }
}

/**
 * The [ResponseException] Ktor's `expectSuccess` throws for this response's status, with its body as text: thrown by the
 * generated functions for a status the spec doesn't define (any other type for a status that is a success).
 */
public suspend fun HttpResponse.toResponseException(): ResponseException {
    val text = bodyAsText()
    return when (status.value) {
        in 300..399 -> RedirectResponseException(this, text)
        in 400..499 -> ClientRequestException(this, text)
        in 500..599 -> ServerResponseException(this, text)
        else -> ResponseException(this, text)
    }
}
