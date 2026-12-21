import de.quati.ogen.CustomerId
import de.quati.ogen.client.ktor.HttpClientOgen
import de.quati.ogen.export.gen.billing.client.InvoicesApi.Companion.invoicesApi
import de.quati.ogen.export.gen.billing.model.InvoiceModel
import de.quati.ogen.export.gen.billing.model.IssueInvoiceRequestBodyModel
import de.quati.ogen.export.gen.orders.client.OrdersApi.Companion.ordersApi
import de.quati.ogen.export.gen.orders.model.OrderDto
import io.kotest.matchers.shouldBe
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** The client code export-api exports, compiled here for all targets against export-api's models (#176). */
class ExportClientTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun client(response: String, status: HttpStatusCode = HttpStatusCode.OK) = HttpClientOgen.Base(
        httpClient = HttpClient(MockEngine { request ->
            requests += request
            respond(
                content = response,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }) {
            install(ContentNegotiation) { json() }
        },
        baseUrl = "http://localhost",
    )

    @Test
    fun issueInvoice() = runTest {
        val customerId = CustomerId(Uuid.parse("9df36116-ca51-45eb-9e2e-713d348f855a"))
        val client = client(
            """{"id":"inv-1","customerId":"${customerId.value}","items":["a"],"createdAt":"2026-01-02T03:04:05Z"}""",
            status = HttpStatusCode.Created,
        )
        client.invoicesApi.issueInvoice(IssueInvoiceRequestBodyModel(customerId = customerId, items = listOf("a")))
            .body() shouldBe InvoiceModel(
            id = "inv-1",
            customerId = customerId,
            items = listOf("a"),
            createdAt = Instant.parse("2026-01-02T03:04:05Z"),
        )
        requests.single().url.encodedPath shouldBe "/invoices"
        (requests.single().body as TextContent).text shouldBe
                """{"customerId":"9df36116-ca51-45eb-9e2e-713d348f855a","items":["a"]}"""
    }

    /** on JS, Ktor reads the response in another coroutine than the one collecting the flow */
    @Test
    fun getOrdersAsFlow() = runTest {
        client("{\"id\":\"o-1\",\"amount\":5}\n{\"id\":\"o-2\",\"amount\":6}\n").ordersApi.getOrdersAsFlow()
            .toList() shouldBe listOf(OrderDto(id = "o-1", amount = 5), OrderDto(id = "o-2", amount = 6))
    }

    @Test
    fun getOrders() = runTest {
        client("""[{"id":"o-1","amount":5}]""").ordersApi.getOrders()
            .body() shouldBe listOf(OrderDto(id = "o-1", amount = 5))
        requests.single().url.encodedPath shouldBe "/orders"
    }
}
