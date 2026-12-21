package de.quati.ogen.plugin.intern.codegen.generator

import de.quati.ogen.plugin.intern.codegen.oGenCapitalize
import de.quati.ogen.plugin.intern.model.Endpoint
import de.quati.ogen.plugin.intern.model.HttpCode


/** The responses of an endpoint, one per status code: the cases of its typed response. */
internal val Endpoint.distinctResponses get() = responses.entries.distinctBy { (code, _) -> code.value }

/** The name of the case of a typed response for this status code, e.g. `NotFound` for 404 or `ServerError` for 5XX. */
internal val HttpCode.apiResponseName: String
    get() = when (this) {
        is HttpCode.Explicit -> httpStatusNames[code]
            ?.split('_')?.joinToString("") { it.lowercase().oGenCapitalize() }
            ?: "Status$code"

        HttpCode.Information -> "Information"
        HttpCode.Success -> "Success"
        HttpCode.Redirection -> "Redirection"
        HttpCode.ClientError -> "ClientError"
        HttpCode.ServerError -> "ServerError"
        HttpCode.Default -> "Default"
        is HttpCode.Unknown -> "Status" + value.filter { it.isLetterOrDigit() }.oGenCapitalize()
    }

/**
 * names of the `org.springframework.http.HttpStatus` enum entries; also the source of the names of the typed responses
 * of the Spring server and the Ktor client, so both name a status alike
 */
internal val httpStatusNames = mapOf(
    100 to "CONTINUE",
    101 to "SWITCHING_PROTOCOLS",
    102 to "PROCESSING",
    103 to "EARLY_HINTS",
    200 to "OK",
    201 to "CREATED",
    202 to "ACCEPTED",
    203 to "NON_AUTHORITATIVE_INFORMATION",
    204 to "NO_CONTENT",
    205 to "RESET_CONTENT",
    206 to "PARTIAL_CONTENT",
    207 to "MULTI_STATUS",
    208 to "ALREADY_REPORTED",
    226 to "IM_USED",
    300 to "MULTIPLE_CHOICES",
    301 to "MOVED_PERMANENTLY",
    302 to "FOUND",
    303 to "SEE_OTHER",
    304 to "NOT_MODIFIED",
    307 to "TEMPORARY_REDIRECT",
    308 to "PERMANENT_REDIRECT",
    400 to "BAD_REQUEST",
    401 to "UNAUTHORIZED",
    402 to "PAYMENT_REQUIRED",
    403 to "FORBIDDEN",
    404 to "NOT_FOUND",
    405 to "METHOD_NOT_ALLOWED",
    406 to "NOT_ACCEPTABLE",
    407 to "PROXY_AUTHENTICATION_REQUIRED",
    408 to "REQUEST_TIMEOUT",
    409 to "CONFLICT",
    410 to "GONE",
    411 to "LENGTH_REQUIRED",
    412 to "PRECONDITION_FAILED",
    413 to "CONTENT_TOO_LARGE",
    414 to "URI_TOO_LONG",
    415 to "UNSUPPORTED_MEDIA_TYPE",
    416 to "REQUESTED_RANGE_NOT_SATISFIABLE",
    417 to "EXPECTATION_FAILED",
    418 to "I_AM_A_TEAPOT",
    421 to "MISDIRECTED_REQUEST",
    422 to "UNPROCESSABLE_CONTENT",
    423 to "LOCKED",
    424 to "FAILED_DEPENDENCY",
    425 to "TOO_EARLY",
    426 to "UPGRADE_REQUIRED",
    428 to "PRECONDITION_REQUIRED",
    429 to "TOO_MANY_REQUESTS",
    431 to "REQUEST_HEADER_FIELDS_TOO_LARGE",
    451 to "UNAVAILABLE_FOR_LEGAL_REASONS",
    500 to "INTERNAL_SERVER_ERROR",
    501 to "NOT_IMPLEMENTED",
    502 to "BAD_GATEWAY",
    503 to "SERVICE_UNAVAILABLE",
    504 to "GATEWAY_TIMEOUT",
    505 to "HTTP_VERSION_NOT_SUPPORTED",
    506 to "VARIANT_ALSO_NEGOTIATES",
    507 to "INSUFFICIENT_STORAGE",
    508 to "LOOP_DETECTED",
    509 to "BANDWIDTH_LIMIT_EXCEEDED",
    510 to "NOT_EXTENDED",
    511 to "NETWORK_AUTHENTICATION_REQUIRED",
)
