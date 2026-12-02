import de.quati.ogen.BaseApplication
import io.kotest.matchers.shouldBe
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import kotlin.test.Test

/** The server code export-api exports, compiled here against export-api's models (#176). */
@SpringBootTest(
    classes = [BaseApplication::class],
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
class ExportServerTest {
    @LocalServerPort
    private var port: Int = 0
    private val client by lazy { WebTestClient.bindToServer().baseUrl("http://localhost:$port").build() }

    private fun issue(body: String, expectedStatus: Int) = client.post().uri("/invoices")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(body)
        .exchange()
        .expectStatus().isEqualTo(expectedStatus)
        .expectBody().returnResult().responseBody?.decodeToString()

    private fun fetchLabels(path: String, expectedStatus: Int) = client.get().uri(path)
        .exchange()
        .expectStatus().isEqualTo(expectedStatus)
        .expectBody().returnResult().responseBody?.decodeToString()

    @Test
    fun `issue an invoice`() {
        issue(
            body = """{"customerId":"9df36116-ca51-45eb-9e2e-713d348f855a","items":["a","b"]}""",
            expectedStatus = 201,
        ) shouldBe """{"id":"inv-1","customerId":"9df36116-ca51-45eb-9e2e-713d348f855a",""" +
                """"items":["a","b"],"createdAt":"2026-01-02T03:04:05Z"}"""
    }

    @Test
    fun `the models' constraints are validated`() {
        issue(body = """{"customerId":"9df36116-ca51-45eb-9e2e-713d348f855a","items":[]}""", expectedStatus = 400)
        issue(body = """{"customerId":"9df36116-ca51-45eb-9e2e-713d348f855a","items":["01234567890"]}""", expectedStatus = 400)
    }

    @Test
    fun `fetch labels`() {
        fetchLabels("/invoices/inv-1?labels=a,bc", expectedStatus = 200) shouldBe
                """{"invoiceId":"inv-1","labels":["a","bc"]}"""
    }

    @Test
    fun `the parameters' constraints are validated`() {
        fetchLabels("/invoices/ab", expectedStatus = 400)
        // List<@Size(max = 3) String>: needs the JVM type annotations the importing module compiles with
        fetchLabels("/invoices/inv-1?labels=a,abcd", expectedStatus = 400)
    }

    @Test
    fun `own server code next to the imported`() {
        fetchLabels("/status", expectedStatus = 200) shouldBe """{"state":"up"}"""
    }
}
