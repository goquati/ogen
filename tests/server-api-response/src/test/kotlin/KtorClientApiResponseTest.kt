import de.quati.ogen.BaseApplication
import de.quati.ogen.client.ktor.HttpClientOgen
import de.quati.ogen.gen.client.UsersApi.Companion.usersApi
import de.quati.ogen.gen.client.UsersApi.GetUserAvatarResponse
import de.quati.ogen.gen.client.UsersApi.GetUserResponse
import de.quati.ogen.gen.model.ErrorDto
import de.quati.ogen.gen.model.UserDto
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import kotlin.test.Test
import kotlin.test.assertFails
import kotlin.test.assertFailsWith

/** The Ktor client's typed responses against the Spring server's `apiResponse`, which sends a typed body per status. */
@SpringBootTest(
    classes = [BaseApplication::class],
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
class KtorClientApiResponseTest {
    @LocalServerPort
    private var port: Int = 0

    private val client by lazy {
        HttpClientOgen.Base(
            httpClient = HttpClient(CIO) { install(ContentNegotiation) { json() } },
            baseUrl = "http://localhost:$port",
        )
    }

    @Test
    fun `success with a body`() = runTest {
        val response = client.usersApi.getUser("1").shouldBeInstanceOf<GetUserResponse.Ok>()
        response.body() shouldBe UserDto(id = "1", name = "John")
        response.raw.headers["x-user-id"] shouldBe "1"
    }

    @Test
    fun `error with a body of its own type`() = runTest {
        client.usersApi.getUser("2").shouldBeInstanceOf<GetUserResponse.NotFound>()
            .body() shouldBe ErrorDto(message = "User 2 not found")
    }

    @Test
    fun `error without a body`() = runTest {
        client.usersApi.getUser("unauthorized").shouldBeInstanceOf<GetUserResponse.Unauthorized>()
            .raw.headers["WWW-Authenticate"] shouldBe "Basic"
    }

    @Test
    fun `status range carries the status`() = runTest {
        val response = client.usersApi.getUser("error").shouldBeInstanceOf<GetUserResponse.ServerError>()
        response.status shouldBe HttpStatusCode.ServiceUnavailable
        response.body() shouldBe ErrorDto(message = "service unavailable")
    }

    @Test
    fun `body that does not match the spec throws only when it is read`() = runTest {
        // a 500 with Spring's own error body lacks the `message` of `Error`: the case still comes back with its status
        val response = client.usersApi.getUser("crash").shouldBeInstanceOf<GetUserResponse.ServerError>()
        response.status shouldBe HttpStatusCode.InternalServerError
        assertFails { response.body() }
        response.raw.bodyAsText() shouldContain "\"status\":500"
    }

    @Test
    fun `status the spec does not list falls back to default`() = runTest {
        client.usersApi.getUser("teapot").shouldBeInstanceOf<GetUserResponse.Default>()
            .status.value shouldBe 418
    }

    @Test
    fun `status the spec does not list throws without default`() = runTest {
        client.usersApi.deleteUser("1").status shouldBe HttpStatusCode.NoContent
        // a method the route doesn't allow
        val e = assertFailsWith<ClientRequestException> { client.usersApi.deleteUser("1") { method = HttpMethod.Patch } }
        e.response.status shouldBe HttpStatusCode.MethodNotAllowed
    }

    @Test
    fun `error of an operation whose success body is not JSON`() = runTest {
        client.usersApi.getUserAvatar("2").shouldBeInstanceOf<GetUserAvatarResponse.NotFound>()
            .body() shouldBe ErrorDto(message = "User 2 not found")
    }

    @Test
    fun `body that is not JSON stays in the raw response`() = runTest {
        client.usersApi.getUserAvatar("1").shouldBeInstanceOf<GetUserAvatarResponse.Ok>()
            .raw.readRawBytes().toList() shouldBe listOf<Byte>(1, 2, 3)
    }

    @Test
    fun `shortcuts to the success case`() = runTest {
        client.usersApi.getUser("1").successBody() shouldBe UserDto(id = "1", name = "John")
        client.usersApi.getUser("1").successOrNull()?.raw?.headers?.get("x-user-id") shouldBe "1"

        client.usersApi.getUser("2").successOrNull() shouldBe null
        val e = assertFailsWith<ClientRequestException> { client.usersApi.getUser("2").successBody() }
        e.response.status shouldBe HttpStatusCode.NotFound
        e.message shouldContain "User 2 not found"

        // a success body that isn't JSON has no `successBody()`
        client.usersApi.getUserAvatar("1").successOrNull()?.raw?.readRawBytes()?.toList() shouldBe listOf<Byte>(1, 2, 3)
    }

    @Test
    fun `single response`() = runTest {
        client.usersApi.getUsers()
            .body() shouldBe listOf(UserDto(id = "1", name = "John"), UserDto(id = "2", name = "Jane"))
    }
}
