package de.quati.ogen

import de.quati.kotlin.util.toOption
import de.quati.ogen.gen.client.DebugApi.Companion.debugApi
import de.quati.ogen.gen.client.UsersApi
import de.quati.ogen.gen.client.UsersApi.Companion.usersApi
import de.quati.ogen.gen.search.client.SearchApi.Companion.searchApi
import de.quati.ogen.gen.search.model.SearchRequestDto
import de.quati.ogen.gen.search.model.SearchResultDto
import de.quati.ogen.gen.model.DebugArrayParametersParamLevelsItemDto
import de.quati.ogen.gen.model.DebugLabelDto
import de.quati.ogen.gen.model.DebugLabelsDto
import de.quati.ogen.gen.model.DebugNoteDto
import de.quati.ogen.gen.model.DebugTraceIdDto
import de.quati.ogen.gen.model.LocaleDto
import de.quati.ogen.gen.model.TenantIdDto
import de.quati.ogen.gen.model.UserCreateDto
import de.quati.ogen.gen.model.UserDto
import de.quati.ogen.gen.model.UserFileDto
import de.quati.ogen.gen.model.UserUpdateDto
import de.quati.ogen.client.ktor.FileUpload
import de.quati.ogen.client.ktor.HttpClientOgen
import de.quati.ogen.client.ktor.getOgenAuthNotes
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BasicAuthCredentials
import io.ktor.client.plugins.auth.providers.basic
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.util.reflect.typeInfo
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.uuid.Uuid

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class KtorClientTest {
    companion object {
        private val getUsersContent = listOf(
            UserDto(
                id = UserId(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")),
                firstName = "John",
                lastName = "Doe",
                email = "foo@bar.de",
                isEmailVerified = false,
                locale = LocaleDto.EN,
                tenants = emptyList(),
            ),
            UserDto(
                id = UserId(Uuid.parse("c449c5c7-3fd1-4a5b-85b3-75a5b957b9cb")),
                firstName = "Jane",
                lastName = "Deo",
                email = "hello@world.de",
                isEmailVerified = true,
                locale = LocaleDto.DE,
                tenants = listOf(
                    TenantIdDto(Uuid.parse("9df36116-ca51-45eb-9e2e-713d348f855a")),
                    TenantIdDto(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")),
                ),
            ),
        )
    }

    @LocalServerPort
    private var port: Int = 0

    fun createClient(user: User?) = HttpClientOgen.Base(
        httpClient = HttpClient(CIO) {
            install(Auth) {
                if (user != null)
                    basic {
                        sendWithoutRequest { it.getOgenAuthNotes().isNotEmpty() }
                        credentials {
                            BasicAuthCredentials(username = user.userName, password = user.password)
                        }
                    }
            }
            install(ContentNegotiation) {
                json(Json {
                    encodeDefaults = false      // omit Undefined (defaults)
                    explicitNulls = true        // keep "field": null when Some(null)
                })
            }
        },
        baseUrl = "http://localhost:$port",
    )

    private val clientUser by lazy { createClient(user = User.USER) }
    private val clientAdmin by lazy { createClient(user = User.ADMIN) }
    private val clientPublic by lazy { createClient(user = null) }

    @Test
    fun `test getUsers stream`(): TestResult = runTest {
        clientUser.usersApi.getUsersAsFlow().toList() shouldBe getUsersContent
    }

    @Test
    fun `test getUsers stream with an error status`(): TestResult = runTest {
        // without the status check, the error body would be decoded as an item
        val e = assertFailsWith<ClientRequestException> { clientPublic.usersApi.getUsersAsFlow().toList() }
        e.response.status.value shouldBe 401
    }

    @Test
    fun `test getUser typed responses`(): TestResult = runTest {
        val userId = UserId("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")
        clientUser.usersApi.getUser(userId).shouldBeInstanceOf<UsersApi.GetUserResponse.Ok>()
            .body().id shouldBe userId

        // without the status check, the empty body of the 404 would be decoded as a user
        clientUser.usersApi.getUser(UserId("65897dbc-8dea-4d14-82c6-dd0ee2243cb2"))
            .shouldBeInstanceOf<UsersApi.GetUserResponse.NotFound>()
            .check(expectedStatus = 404)

        // a range carries the status
        clientUser.usersApi.getUser(UserId("25897dbc-8dea-4d14-82c6-dd0ee2243cb1"))
            .shouldBeInstanceOf<UsersApi.GetUserResponse.ServerError>()
            .status shouldBe HttpStatusCode.ServiceUnavailable

        // `default` takes a status the spec doesn't list
        clientPublic.usersApi.getUser(userId).shouldBeInstanceOf<UsersApi.GetUserResponse.Default>()
            .status shouldBe HttpStatusCode.Unauthorized

        // without `default`, such a status throws
        assertFailsWith<ClientRequestException> { clientPublic.usersApi.getUsers() }
            .response.status shouldBe HttpStatusCode.Unauthorized
    }

    @Test
    fun `test getUsers`(): TestResult = runTest {
        val expectedBody = BodyData(
            status = 200,
            type = "application/json",
            content = getUsersContent,
        )

        clientUser.usersApi.getUsers().check(
            expectedInput = "testUser|null|null|null|null|null",
            expectedBody = expectedBody,
        )

        clientUser.usersApi.getUsers(isEmailVerified = true).check(
            expectedInput = "testUser|null|true|null|null|null",
            expectedBody = expectedBody,
        )
        clientUser.usersApi.getUsers(search = "foobar").check(
            expectedInput = "testUser|null|null|foobar|null|null",
            expectedBody = expectedBody,
        )

        clientUser.usersApi.getUsers(locale = LocaleDto.DE).check(
            expectedInput = "testUser|null|null|null|de|null",
            expectedBody = expectedBody,
        )

        clientUser.usersApi.getUsers(email = "foo@bar.com").check(
            expectedInput = "testUser|null|null|null|null|foo@bar.com",
            expectedBody = expectedBody,
        )

        clientUser.usersApi.getUsers(tenantId = TenantIdDto(Uuid.parse("b25f68fb-61c6-4338-b98e-3bdc3afc5c22"))).check(
            expectedInput = "testUser|b25f68fb-61c6-4338-b98e-3bdc3afc5c22|null|null|null|null",
            expectedBody = expectedBody,
        )

        clientUser.usersApi.getUsers(
            tenantId = TenantIdDto(Uuid.parse("b25f68fb-61c6-4338-b98e-3bdc3afc5c22")),
            isEmailVerified = false,
            search = "hello",
            locale = LocaleDto.EN,
            email = "foo@bar.de"
        ).check(
            expectedInput = "testUser|b25f68fb-61c6-4338-b98e-3bdc3afc5c22|false|hello|en|foo@bar.de",
            expectedBody = expectedBody,
        )

        clientAdmin.usersApi.getUsers().check(
            expectedInput = "testAdmin|null|null|null|null|null",
            expectedBody = expectedBody,
        )

        // no user: a status the spec doesn't define
        assertFailsWith<ClientRequestException> { clientPublic.usersApi.getUsers() }
            .response.status.value shouldBe 401
    }

    @Test
    fun `test createUser`(): TestResult = runTest {
        val expectedBody = BodyData(
            status = 201,
            type = "application/json",
            content = UserDto(
                id = UserId(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")),
                firstName = "Foo",
                lastName = "Bar",
                email = "foo@bar.com",
                isEmailVerified = false,
                locale = LocaleDto.EN,
                tenants = listOf(
                    TenantIdDto(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")),
                    TenantIdDto(Uuid.parse("9df36116-ca51-45eb-9e2e-713d348f855a")),
                )
            )
        )

        clientUser.usersApi.createUser(
            UserCreateDto(
                email = "foo@bar.de",
                tenants = listOf()
            )
        ).check(
            expectedInput = "testUser|Undefined|Undefined|foo@bar.de|Undefined|Undefined|[]",
            expectedBody = expectedBody
        )

        clientUser.usersApi.createUser(
            UserCreateDto(
                firstName = "Foo".toOption(),
                lastName = "Bar".toOption(),
                email = "foo@bar.com",
                isEmailVerified = false.toOption(),
                locale = LocaleDto.EN.toOption(),
                tenants = listOf(
                    TenantIdDto(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")),
                    TenantIdDto(Uuid.parse("9df36116-ca51-45eb-9e2e-713d348f855a")),
                )
            )
        ).check(
            expectedInput = "testUser|Some(value=Foo)|Some(value=Bar)|foo@bar.com|Some(value=false)|Some(value=en)|[75897dbc-8dea-4d14-82c6-dd0ee2243cb3, 9df36116-ca51-45eb-9e2e-713d348f855a]",
            expectedBody = expectedBody
        )
    }

    @Test
    fun `test uploadUserFile`(): TestResult = runTest {
        val userId = UserId(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3"))

        clientUser.usersApi.uploadUserFile(
            userId = userId,
            file = FileUpload(fileName = "notes.txt", content = "file content".encodeToByteArray()),
            name = "report",
            description = "q3",
        ).check(
            expectedInput = "testUser|$userId|notes.txt|report|q3|file content",
            expectedBody = BodyData(
                status = 201,
                type = "application/json",
                content = UserFileDto(fileId = "notes.txt", name = "report", size = 12),
            )
        )

        clientUser.usersApi.uploadUserFile(
            userId = userId,
            file = FileUpload(fileName = "notes.txt", content = "file content".encodeToByteArray()),
            name = "report",
        ).check(
            expectedInput = "testUser|$userId|notes.txt|report|null|file content",
            expectedBody = BodyData(
                status = 201,
                type = "application/json",
                content = UserFileDto(fileId = "notes.txt", name = "report", size = 12),
            )
        )
    }

    @Test
    fun `test uploadUserDocument`(): TestResult = runTest {
        val userId = UserId(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3"))

        clientUser.usersApi.uploadUserDocument(
            userId = userId,
            body = MultiPartFormDataContent(formData {
                append("title", "report")
                append("author", "jane")
                append(
                    key = "file",
                    value = "file content".encodeToByteArray(),
                    headers = Headers.build { append(HttpHeaders.ContentDisposition, "filename=\"notes.txt\"") },
                )
            }),
            bodyType = typeInfo<MultiPartFormDataContent>(),
        ).check(
            expectedStatus = 201,
            expectedInput = "testUser|$userId|author=jane|file=notes.txt|title=report",
        )
    }

    @Test
    fun `test uploadUserAttachments`(): TestResult = runTest {
        val userId = UserId(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3"))

        clientUser.usersApi.uploadUserAttachments(
            userId = userId,
            files = listOf(
                FileUpload(fileName = "a.txt", content = "first".encodeToByteArray()),
                FileUpload(fileName = "b.txt", content = "second".encodeToByteArray()),
            ),
        ).check(
            expectedStatus = 201,
            expectedInput = "testUser|$userId|a.txt|b.txt",
        )
    }

    @Test
    fun `test getUser`(): TestResult = runTest {
        clientUser.usersApi.getUser(UserId("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")).check(
            expectedInput = "testUser|75897dbc-8dea-4d14-82c6-dd0ee2243cb3",
            expectedBody = BodyData(
                status = 200,
                type = "application/json",
                content = UserDto(
                    id = UserId("75897dbc-8dea-4d14-82c6-dd0ee2243cb3"),
                    firstName = "John",
                    lastName = "Doe",
                    email = "john.doe@example.com",
                    isEmailVerified = true,
                    locale = LocaleDto.EN,
                    tenants = listOf(
                        TenantIdDto(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `test updateUser`(): TestResult = runTest {
        val userId = UserId("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")
        clientUser.usersApi.updateUser(
            userId = userId,
            userUpdateDto = UserUpdateDto(
                firstName = "Jane".toOption(),
                lastName = "Doe".toOption(),
                locale = LocaleDto.DE.toOption(),
            )
        ).check(
            expectedStatus = 200,
            expectedInput = "testUser|$userId|Some(value=de)|Some(value=Jane)|Some(value=Doe)"
        )
    }

    @Test
    fun `test deleteUser`(): TestResult = runTest {
        val userId = UserId("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")
        clientUser.usersApi.deleteUser(userId).check(
            expectedStatus = 200,
            expectedInput = "testUser|$userId"
        )
    }

    @Test
    fun `test getUserFile`(): TestResult = runTest {
        clientUser.usersApi.getUserFile(
            userId = UserId("75897dbc-8dea-4d14-82c6-dd0ee2243cb3"),
            fileId = "file123",
            xRequestID = Uuid.parse("dfd078df-dd62-425b-ba9e-070a6b130402"),
        ).check(
            expectedStatus = 200,
            expectedContentType = "application/octet-stream",
            expectedInput = "testUser|75897dbc-8dea-4d14-82c6-dd0ee2243cb3|file123|dfd078df-dd62-425b-ba9e-070a6b130402",
        ).also { response ->
            response.raw.bodyAsText() shouldBe "file content"
        }
    }

    @Test
    fun `test setPasswordChangeAction`(): TestResult = runTest {
        clientUser.usersApi.setPasswordChangeAction(UserId("75897dbc-8dea-4d14-82c6-dd0ee2243cb3")).check(
            expectedStatus = 201,
            expectedInput = "testUser|75897dbc-8dea-4d14-82c6-dd0ee2243cb3"
        )
    }

    @Test
    fun `test createEmailChangeRequest`(): TestResult = runTest {
        clientUser.usersApi.createEmailChangeRequest(
            userId = UserId("75897dbc-8dea-4d14-82c6-dd0ee2243cb3"),
            email = "new@email.com",
            locale = LocaleDto.EN,
        ).check(
            expectedStatus = 201,
            expectedInput = "testUser|75897dbc-8dea-4d14-82c6-dd0ee2243cb3|new@email.com|en"
        )
    }

    @Test
    fun `test public debug endpoints`(): TestResult = runTest {
        clientPublic.debugApi.debugInfo().check(expectedStatus = 200, expectedInput = "null")
        clientUser.debugApi.debugInfo().check(expectedStatus = 200, expectedInput = "null")
        clientAdmin.debugApi.debugInfo().check(expectedStatus = 200, expectedInput = "null")

        clientPublic.debugApi.debugInfo(debugSession = "foo").check(expectedStatus = 200, expectedInput = "foo")
        clientUser.debugApi.debugInfo(debugSession = "foo").check(expectedStatus = 200, expectedInput = "foo")
        clientAdmin.debugApi.debugInfo(debugSession = "foo").check(expectedStatus = 200, expectedInput = "foo")
    }

    @Test
    fun `test punctuated parameter names`(): TestResult = runTest {
        clientPublic.debugApi.debugParameterNames(filterField = "customFields", scopeProjectId = "p1")
            .check(expectedStatus = 200, expectedInput = "customFields|p1")
        clientPublic.debugApi.debugParameterNames(filterField = "a[b].c")
            .check(expectedStatus = 200, expectedInput = "a[b].c|null")
    }

    @Test
    fun `test required parameters with nullable schemas`(): TestResult = runTest {
        val traceId = DebugTraceIdDto(Uuid.parse("75897dbc-8dea-4d14-82c6-dd0ee2243cb3"))
        clientPublic.debugApi.debugNullableParameters(id = traceId, traceId = traceId, note = "foo")
            .check(expectedStatus = 200, expectedInput = "75897dbc-8dea-4d14-82c6-dd0ee2243cb3|75897dbc-8dea-4d14-82c6-dd0ee2243cb3|foo")
        clientPublic.debugApi.debugNullableParameters(id = traceId)
            .check(expectedStatus = 200, expectedInput = "75897dbc-8dea-4d14-82c6-dd0ee2243cb3|null|null")
    }

    @Test
    fun `test string parameters`(): TestResult = runTest {
        clientPublic.debugApi.debugStringParameters(label = DebugLabelDto("foo"), tags = listOf("a", "b"))
            .check(expectedStatus = 200, expectedInput = "foo|a,b")
    }

    @Test
    fun `test array parameters`(): TestResult = runTest {
        val id1 = "75897dbc-8dea-4d14-82c6-dd0ee2243cb3"
        val id2 = "0b0f3a8e-6d3c-4a35-9a8c-0a1f5a3c7f11"
        val ids = listOf(id1, id2).map { TenantIdDto(Uuid.parse(it)) }
        clientPublic.debugApi.debugArrayParameters(
            ids = ids,
            tenants = ids,
            locales = listOf(LocaleDto.EN, LocaleDto.DE),
            levels = listOf(DebugArrayParametersParamLevelsItemDto.LOW, DebugArrayParametersParamLevelsItemDto.VERY_HIGH),
            numbers = listOf(1, null, 2),
            labels = DebugLabelsDto(listOf(DebugLabelDto("a b"), DebugLabelDto("c&d=e"))),
            xLabels = listOf(DebugLabelDto("x"), DebugLabelDto("y")),
        ).check(
            expectedStatus = 200,
            expectedInput = "[$id1, $id2]|[$id1, $id2]|[EN, DE]|[LOW, VERY_HIGH]|[1, 2]|[a b, c&d=e]|[x, y]",
        )
        // lists of one item, and parameters that are left out: also an empty list is
        clientPublic.debugApi.debugArrayParameters(
            ids = ids.take(1), tenants = ids.take(1), locales = emptyList(), numbers = listOf(1),
        ).check(expectedStatus = 200, expectedInput = "[$id1]|[$id1]|null|null|[1]|null|null")
    }

    @Test
    fun `test array styles the server does not split`(): TestResult = runTest {
        val values = listOf("a", "b")
        clientPublic.debugApi.debugArrayStyles(dotted = values, pipes = values, spaces = values)
            .check(expectedStatus = 200, expectedInput = "[.a, b]|[a|b]|[a b]")
    }

    @Test
    fun `test optional request bodies`(): TestResult = runTest {
        clientPublic.debugApi.debugOptionalJsonBody(DebugNoteDto(text = "foo"))
            .check(expectedStatus = 200, expectedInput = "foo")
        clientPublic.debugApi.debugOptionalJsonBody()
            .check(expectedStatus = 200, expectedInput = "null")
        clientPublic.debugApi.debugOptionalBinaryBody("raw bytes".encodeToByteArray())
            .check(expectedStatus = 200, expectedInput = "9")
        clientPublic.debugApi.debugOptionalBinaryBody()
            .check(expectedStatus = 200, expectedInput = "null")
    }

    @Test
    fun `test JSON body whose media type has a charset`(): TestResult = runTest {
        clientPublic.debugApi.debugJsonCharsetBody(DebugNoteDto(text = "foo"))
            .check(expectedStatus = 200, expectedInput = "foo")
    }

    @Test
    fun `test bodies read as is`(): TestResult = runTest {
        clientPublic.debugApi.debugTextBody("\"foo\" bar", typeInfo<String>())
            .check(expectedStatus = 200, expectedInput = "\"foo\" bar")
        clientPublic.debugApi.debugTextBody()
            .check(expectedStatus = 200, expectedInput = "null")
    }

    @Test
    fun `test optional multipart body with a required part`(): TestResult = runTest {
        val file = FileUpload(fileName = "notes.txt", content = "file content".encodeToByteArray())
        clientPublic.debugApi.debugOptionalMultipartBody(file = file, note = "foo")
            .check(expectedStatus = 200, expectedInput = "notes.txt|foo|null||null")
        clientPublic.debugApi.debugOptionalMultipartBody()
            .check(expectedStatus = 200, expectedInput = "null|null|null||null")
        // names that are Kotlin keywords
        clientPublic.debugApi.debugOptionalMultipartBody(file = file, `in` = "bar", is1 = "baz")
            .check(expectedStatus = 200, expectedInput = "notes.txt|null|bar||baz")
        // a list of files that is empty adds no part, so the body is left out
        clientPublic.debugApi.debugOptionalMultipartBody(attachments = emptyList())
            .check(expectedStatus = 200, expectedInput = "null|null|null||null")
        clientPublic.debugApi.debugOptionalMultipartBody(attachments = listOf(file, file))
            .check(expectedStatus = 200, expectedInput = "null|null|null|notes.txt,notes.txt|null")
    }

    @Test
    fun `test QUERY method with a request body`(): TestResult = runTest {
        clientPublic.searchApi.searchUsers(SearchRequestDto(term = "doe"))
            .body() shouldBe SearchResultDto(names = listOf("John Doe"))
        clientPublic.searchApi.searchUsers(SearchRequestDto(term = "J", limit = 1.toOption()))
            .body() shouldBe SearchResultDto(names = listOf("John Doe"))
    }

    @Test
    fun `test multipart body generates no model`() {
        assertFailsWith<ClassNotFoundException> {
            Class.forName("de.quati.ogen.gen.model.UploadUserFileRequestBodyDto")
        }
    }
}