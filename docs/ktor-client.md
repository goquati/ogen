# Ktor Client

`clientKtor {}` generates one class per tag (e.g. `UsersApi`) with a `suspend` function per operation. It runs on
every Kotlin platform Ktor supports and needs the `de.quati.ogen:client-ktor` library.

```kotlin
clientKtor {
    packageName = "com.example.api.gen.client" // default: <packageName>.client
    postfix = "Api"                            // default
}
```

## Parameters

Parameters have the types of their schemas, as in the Spring server: an array is a `List` of its items (`List<String>`,
`List<TenantIdDto>`, …). The client writes it as the parameter's `style` and `explode` say:

| In | `style` | `explode: true` | `explode: false` |
|---|---|---|---|
| query | `form` (default) | `ids=1&ids=2` (default) | `ids=1,2` |
| query | `spaceDelimited` | `ids=1&ids=2` | `ids=1%202` (default) |
| query | `pipeDelimited` | `ids=1&ids=2` | `ids=1%7C2` (default) |
| path | `simple` (default) | `1,2` | `1,2` (default) |
| path | `label` | `.1.2` | `.1,2` (default) |
| path | `matrix` | `;ids=1;ids=2` | `;ids=1,2` (default) |
| header | `simple` | `1,2` | `1,2` (default) |
| cookie | `form` (default) | `ids=1; ids=2` (default) | `ids=1%2C2` |
| cookie | `cookie` (3.2) | `ids=1; ids=2` (default) | `ids=1,2` |

- An empty list is left out, like `null`; a null item of a list is left out, too.
- In the query and the path, a comma in an item is percent-encoded, so it can be told from a separator. Headers have no
  such encoding.
- Ktor's `HttpCookies` plugin keeps one cookie per name: with it, only the last value of an exploded list is sent. Use
  `explode: false` in the spec, or leave the plugin out.
- An object, a composition or an array of those is a `String` the caller encodes, e.g. as the style `deepObject`.

## Typed responses

Every function returns a response type generated for its operation, like the Spring server's
[typed responses](spring-server.md#typed-responses): a single class (e.g. `CreateUserResponse`) if the operation
defines one response, otherwise a sealed interface with one class per response (`Ok`, `NotFound`, `ServerError` for
`5XX`, `Default`, …). They implement `de.quati.ogen.client.ktor.ApiResponse`, which gives the `raw` Ktor
`HttpResponse` and its `status`.

```yaml
responses:
  '200': { description: the user, content: { application/json: { schema: { $ref: '#/components/schemas/User' } } } }
  '404': { description: not found, content: { application/json: { schema: { $ref: '#/components/schemas/Error' } } } }
  '5XX': { description: server error }
```

```kotlin
when (val response = client.usersApi.getUser(userId = "42")) {
    is UsersApi.GetUserResponse.Ok -> response.body()              // UserDto
    is UsersApi.GetUserResponse.NotFound -> response.body().message // ErrorDto
    is UsersApi.GetUserResponse.ServerError -> response.status     // any status of 500..599
}
```

- The status of the response picks the case: an explicit code (`404`) before a range (`5XX`), and any other status
  goes to the `default` response. Without a `default`, a status the spec doesn't define throws the `ResponseException`
  Ktor's `expectSuccess` would throw (`ClientRequestException` for `4XX`, `ServerResponseException` for `5XX`, …),
  with the body as its text. A status code the spec writes in an unknown form gets no case.
- A case's `body()` decodes the body with the type of its own response, so an error body is never decoded as the
  success type. A response without a body has no `body()`; neither has one whose body isn't JSON (e.g. `image/png`) or
  has no schema: read it from `raw` (e.g. `response.raw.readRawBytes()`).
- The body is decoded only when `body()` is called: a body that doesn't match the spec (e.g. a proxy's HTML error page
  for a `5XX`) throws there, after the case and its status are known. The response is read completely before the
  function returns, so `body()` and `raw` can be read afterwards, and more than once.
- With Ktor's `expectSuccess = true`, Ktor throws on an error status before the client sees it; leave it off to get
  the typed error cases.

### The success case only

When only the success response matters, e.g. while trying out an API, a sealed response with exactly one success case
(an explicit `2xx` code or `2XX`) offers shortcuts to it:

```kotlin
val user: UserDto = client.usersApi.getUser(userId = "42").successBody()  // any other response throws
val ok: UsersApi.GetUserResponse.Ok? = client.usersApi.getUser(userId = "42").successOrNull()
```

`successBody()` throws the `ResponseException` Ktor's `expectSuccess` would throw for any other response, with its
body as text; it exists only if the success response has a JSON body. With several success responses (e.g. `200` and
`202`), there are no shortcuts, as it would be ambiguous which one is meant. A single response needs none: its class
has `body()` itself.

## Streamed responses

An operation whose success response offers `application/x-ndjson` (or `application/ndjson`) with an array schema also
gets a function `<operation>AsFlow` that returns a `Flow` of the items, read line by line as they arrive. An error
status throws the `ResponseException` Ktor's `expectSuccess` would throw (`ClientRequestException` for `4XX`,
`ServerResponseException` for `5XX`, …), with the error body as its text.

## The raw request

For each operation, `prepare<Operation>` returns the Ktor `HttpStatement` without executing it, e.g. to read a large
body as a stream. Every function takes a trailing `block: HttpRequestBuilder.() -> Unit` to change the request, e.g.
to add a header.
