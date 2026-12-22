package de.quati.ogen.client.ktor

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.InternalAPI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ParametersTest {
    private val ids = listOf("1", "a,b|c d")

    private fun query(block: HttpRequestBuilder.() -> Unit) = HttpRequestBuilder().apply(block).url.build().encodedQuery

    @Test
    fun `a query list is repeated or joined with an unescaped delimiter`() {
        assertEquals("ids=1&ids=a%2Cb%7Cc%20d", query { listParameter("ids", ids) })
        assertEquals("ids=1,a%2Cb%7Cc%20d", query { listParameter("ids", ids, ListDelimiter.COMMA) })
        assertEquals("ids=1%20a%2Cb%7Cc%20d", query { listParameter("ids", ids, ListDelimiter.SPACE) })
        assertEquals("ids=1%7Ca%2Cb%7Cc%20d", query { listParameter("ids", ids, ListDelimiter.PIPE) })
        assertEquals("ids%5B%5D=1", query { listParameter("ids[]", listOf("1")) })
    }

    @Test
    fun `an empty list is left out`() {
        assertEquals("", query { listParameter("ids", emptyList()) })
        assertEquals("", query { listParameter("ids", emptyList(), ListDelimiter.COMMA) })
        val request = HttpRequestBuilder().apply {
            listHeader("X-Ids", emptyList())
            listCookie("ids", emptyList(), explode = false)
        }
        assertNull(request.headers["X-Ids"])
        assertNull(request.headers[HttpHeaders.Cookie])
    }

    @Test
    fun `header and cookie lists`() {
        val request = HttpRequestBuilder().apply {
            listHeader("X-Ids", listOf("1", "2"))
            listCookie("a", listOf("1", "2"), explode = true)
            listCookie("b", listOf("1", "2"), explode = false)
            listCookie("c", listOf("1", "2"), explode = false, raw = true)
            listCookie("d", listOf("1", "2"), explode = true, raw = true)
            rawCookie("e", "x/y")
        }
        assertEquals("1,2", request.headers["X-Ids"])
        assertEquals("a=1; a=2; b=1%2C2; c=1,2; d=1; d=2; e=x/y", request.headers[HttpHeaders.Cookie])
    }

    @Test
    fun `path parameters by style`() {
        val values = listOf("1", "a,b/c")
        assertEquals("1,a%2Cb%2Fc", encodePathParameter("id", values))
        assertEquals(".1,a%2Cb%2Fc", encodePathParameter("id", values, PathStyle.LABEL))
        assertEquals(".1.a%2Cb%2Fc", encodePathParameter("id", values, PathStyle.LABEL, explode = true))
        assertEquals(";id=1,a%2Cb%2Fc", encodePathParameter("id", values, PathStyle.MATRIX))
        assertEquals(";id=1;id=a%2Cb%2Fc", encodePathParameter("id", values, PathStyle.MATRIX, explode = true))
        assertEquals("a,b%2Fc", encodePathParameter("id", "a,b/c"))
        assertEquals(".5", encodePathParameter("id", "5", PathStyle.LABEL))
        assertEquals(";id=5", encodePathParameter("id", "5", PathStyle.MATRIX))
        for (style in PathStyle.entries) assertEquals("", encodePathParameter("id", emptyList(), style))
    }

    @Test
    fun `buildEncodedUrl encodes the template but not the values`() {
        val client = HttpClientOgen.Base(httpClient = HttpClient(NoEngine), baseUrl = "http://localhost/base/")
        fun url(path: String, vararg params: Pair<String, String>) = client.buildEncodedUrl(path, mapOf(*params)).toString()
        assertEquals("http://localhost/base/x/1,a%2Cb:do", url("/x/{ids}:do", "ids" to "1,a%2Cb"))
        // a value that looks like a variable is not replaced
        assertEquals("http://localhost/base/%7Bb%7D-2/a%20b", url("/{a}-{b}/a b", "a" to "%7Bb%7D", "b" to "2"))
        assertEquals("http://localhost/base/%7Bc%7D", url("/{c}"))
    }

    private object NoEngine : HttpClientEngineBase("none") {
        override val config = HttpClientEngineConfig()

        @InternalAPI
        override suspend fun execute(data: HttpRequestData): HttpResponseData = error("not used")
    }
}
