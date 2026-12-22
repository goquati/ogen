# ogen - OpenAPI Generator for Kotlin

[![Check](https://github.com/goquati/ogen/actions/workflows/check.yml/badge.svg)](https://github.com/goquati/ogen/actions/workflows/check.yml)
[![Gradle Plugin Portal](https://img.shields.io/gradle-plugin-portal/v/de.quati.ogen)](https://plugins.gradle.org/plugin/de.quati.ogen)
[![Maven Central](https://img.shields.io/maven-central/v/de.quati.ogen/core)](https://central.sonatype.com/namespace/de.quati.ogen)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Playground](https://img.shields.io/badge/try_it-playground-7f52ff)](https://playground.ogen.quati.de)

`ogen` is a Gradle plugin that generates Kotlin code from OpenAPI specifications. It is designed to be idiomatic,
supporting both Kotlin Multiplatform (KMP) and modern server/client frameworks.

**Try it in the browser: [playground.ogen.quati.de](https://playground.ogen.quati.de).** Paste a spec, set the
generator options in an `ogen {}` block, and see the generated Kotlin and the validator's findings. The generator runs
in the browser, so the spec never leaves your machine; *Copy* gives the configuration for your `build.gradle.kts`.
*Share* copies a link with the spec and the options, compressed into the URL fragment, which isn't sent to any server.

## Features

- **Type-safe Models**: Kotlin data classes and enums with
  [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) support.
- **Shared Models**: models are generated in one Gradle module, the server and client code exported to the modules
  that compile them.
- **Advanced OpenAPI Support**: OpenAPI 3.0, 3.1 and 3.2, including `oneOf` (via sealed interfaces), `allOf`,
  `anyOf`, and complex nested schemas.
- **Kotlin Multiplatform**: generates code into the appropriate source sets of KMP projects.
- **Spring Boot Server**: server interfaces for Spring Boot 4 (WebFlux), optionally with typed responses.
- **Ktor Client**: Ktor clients for every platform (a Ktor server generator is planned).
- **Bean Validation**: optional Jakarta Bean Validation annotations from the schemas' validation keywords.
- **Multipart and binary bodies**: `multipart/form-data` (including file uploads), binary and text request bodies.
- **OpenAPI Validation**: a built-in validator checks that specs are valid and follow best practices and naming
  conventions.
- **Highly Configurable**: custom type mappings, schema mappings, and naming convention enforcement.

## Quickstart

Put a spec into `specs/api.yaml`:

```yaml
openapi: 3.1.0
info: { title: Users, version: 1.0.0 }
paths:
  /users/{userId}:
    get:
      tags: [users]
      operationId: getUser
      parameters:
        - { name: userId, in: path, required: true, schema: { type: string } }
      responses:
        "200":
          description: The user
          content:
            application/json:
              schema: { $ref: "#/components/schemas/User" }
components:
  schemas:
    User:
      type: object
      required: [id, name]
      properties:
        id: { type: string }
        name: { type: string }
```

Apply the plugin (see [Installation](#installation) for the dependencies) and configure what to generate:

```kotlin
ogen {
    utilPackageName("com.example.api.gen.util")
    add(packageName = "com.example.api.gen") {
        specFile("$projectDir/specs/api.yaml")
        model {}
        clientKtor {}       // and/or serverSpringV4 {}
    }
}
```

The next build generates `UserDto` in `com.example.api.gen.model` and one API class per tag: `UsersApi` in
`com.example.api.gen.client` for the Ktor client, and in `com.example.api.gen.server` for the Spring server.

Calling the API with the Ktor client:

```kotlin
import com.example.api.gen.client.UsersApi.Companion.usersApi
import de.quati.ogen.client.ktor.HttpClientOgen

// Optional properties that are left out (Option.Undefined) must not be encoded: Ktor's default Json does
val json = Json {
    encodeDefaults = false
    explicitNulls = true
}
val client = HttpClientOgen.Base(
    httpClient = HttpClient(CIO) {
        install(ContentNegotiation) { json(json) }
    },
    baseUrl = "https://api.example.com",
    json = json,
)

// the spec's only response; a status it doesn't define throws Ktor's ResponseException
val response = client.usersApi.getUser(userId = "42")   // UsersApi.GetUserResponse
val user: UserDto = response.body()
```

Implementing it with Spring Boot:

```kotlin
@Service
class UsersController : UsersApi {
    override suspend fun getUser(userId: String): ResponseEntity<UserDto> =
        ResponseEntity.ok(UserDto(id = userId, name = "Jane"))
}
```

## Installation

Apply the plugin and add the runtime libraries in your `build.gradle.kts`:

```kotlin
plugins {
    kotlin("jvm") // or kotlin("multiplatform")
    kotlin("plugin.serialization")
    id("de.quati.ogen") version "0.19.0"
}

dependencies {
    implementation("de.quati.ogen:core:0.19.0")
    implementation("de.quati.ogen:client-ktor:0.19.0") // Optional: only required for generated Ktor clients
    implementation("de.quati.ogen:server-spring:0.19.0") // Optional: only required for the Spring server with `apiResponse = true`
    implementation("de.quati:kotlin-util:2.6.1") // Provides `Option`, used by generated models for optional properties
}
```

The generated code also needs `kotlinx-serialization-json`. If your spec uses `format: uuid`, the generated code uses
`kotlin.uuid.Uuid`, which requires opting in to `kotlin.uuid.ExperimentalUuidApi`:

```kotlin
kotlin {
    compilerOptions {
        optIn.add("kotlin.uuid.ExperimentalUuidApi")
    }
}
```

## Configuration

Configure the generator using the `ogen` extension. `utilPackageName`, a spec (`specFile` or `specMerge`) and `model`
are required; everything else is optional. In the [playground](https://playground.ogen.quati.de) you can try the
options on your spec and copy the resulting block.

```kotlin
ogen {
    utilPackageName("com.example.api.gen.util")
    add(packageName = "com.example.api.gen") {
        specFile("$projectDir/specs/api.yaml")
        // Optional: Validator settings; without this block, the spec is validated with the defaults
        validator {
            naming {
                schema = NameConvention.PascalCase
                property = NameConvention.CamelCase
            }
            // Fail the build on any finding, except unused schemas
            rules(RuleSet.Strict) {
                unusedSchemas = Severity.Off
            }
        }

        // Optional: Annotate the models and the Spring controller parameters with Jakarta Bean Validation constraints
        beanValidation = true

        // Required: Generate models
        model {
            // Map OpenAPI types to existing Kotlin/Java classes
            typeMapping(
                type = "string+date-time", clazz = "java.time.OffsetDateTime",
                serializerObject = "com.example.serializers.OffsetDateTimeSerializer"
            )
            // Map specific schemas to existing classes
            schemaMapping(schema = "UserId", clazz = "com.example.models.UserId")
        }

        // Optional: Generate Spring Boot server interfaces, see docs/spring-server.md
        serverSpringV4 {
            // Adds an OperationContext parameter (containing meta-info about the endpoint) to each generated function
            addOperationContext = true
            // If the operation has any security requirements, add the specified class as a parameter
            contextIfAnySecurity("com.example.api.AuthContext")
            // Return typed ApiResponse classes instead of ResponseEntity (requires de.quati.ogen:server-spring)
            apiResponse = true
        }

        // Optional: Generate Ktor Client, see docs/ktor-client.md
        clientKtor {}
    }
}
```

### Further Options

- **Multiple specs**: call `add` once per spec, each with its own package name.
- **Package names and postfixes**: by default, models go to `<packageName>.model` with the postfix `Dto`, the Spring
  server to `<packageName>.server` and the Ktor client to `<packageName>.client`, both with the postfix `Api`. Each of
  `model`, `serverSpringV4` and `clientKtor` can override this with `packageName` and `postfix`.
- **Type and schema mappings**: `typeMapping` takes `type` as `<type>` or `<type>+<format>` (e.g. `string+date-time`).
  `schemaMapping` takes a schema name; nested schemas are separated by dots. `serializerObject` is optional for both.
  In parameters, the Ktor client writes a class of `typeMapping` with `toString()`, and one of `schemaMapping` with the
  `toString()` of its property `value`, which it needs to have like the class ogen would generate.
- **Merging specs**: instead of `specFile`, `specMerge(path = "$projectDir/specs")` merges all specs in a directory.
  The merged spec's `info` is set with `mergedFileInfoTitle`, `mergedFileInfoVersion` and `mergedFileInfoDescription`,
  or taken from a base spec with `specMerge(path = ..., baseSpec = "$projectDir/specs/base.yaml")`.
- **Reading specs**: ogen reads OpenAPI 3.0, 3.1 and 3.2 in YAML or JSON with its own parser. `$ref`s to other
  files and URLs are resolved relative to the file they stand in. Swagger 2.0 is not supported; convert such a spec to
  OpenAPI 3 first (e.g. with [swagger2openapi](https://github.com/Mermade/oas-kit/tree/main/packages/swagger2openapi)).
- **Operation IDs**: for operations without an `operationId` (an empty one counts as none),
  `operationIdGenerator { info -> ... }` derives one from an `EndpointInfo` (`tag`, `path`, `relativePath`,
  `method`). If it returns `null` or an empty name, or isn't set, the name is derived from the path and method.
- **Validation**: every spec is validated before code is generated; errors fail the build. The `validator` block sets
  naming conventions and rule severities, per spec or in `ogen {}` for all specs. See [Validator](docs/validator.md).

### Shared Models

To share the models between modules, generate everything in one module, e.g. `:api`, and export the server and client
code that other modules compile. `:api` then holds only the models, and they are generated with one configuration
for all. A typical setup has three modules:

- `:api` (multiplatform or JVM): the models, for all of its targets. It exports the Spring server and the Ktor client.
- `:backend` (JVM, Spring Boot): compiles the exported server code against the models of `:api`.
- `:client` (multiplatform or JVM): compiles the exported client code, without Spring or Ktor ending up in `:api`.
  A multiplatform `:client` needs a multiplatform `:api` with its targets.

```kotlin
// api/build.gradle.kts
ogen {
    utilPackageName("com.example.api.gen.util")
    exportServerSpringV4 = true
    exportClientKtor = true
    add(packageName = "com.example.api.gen") {
        specFile("$rootDir/specs/api.yaml")
        model {}
        serverSpringV4 {}
        clientKtor {}
    }
}

// backend/build.gradle.kts, with implementation(project(":api"))
ogen {
    importServerSpringV4(project(":api"))
}

// client/build.gradle.kts, with implementation(project(":api")) (in commonMain if multiplatform)
ogen {
    importClientKtor(project(":api"))
}
```

- `exportServerSpringV4 = true` writes the Spring code of all specs, with the Spring server utils, to
  `build/generated/sources/ogen/export/serverSpringV4`, which `:api` doesn't compile; `exportClientKtor = true` does
  the same for the Ktor client. The models stay in `:api`. To split the server or client code by service, split
  `:api`.
- `importServerSpringV4(project(":api"))` and `importClientKtor(project(":api"))` add the exported code to the main
  source set (`commonMain` in a multiplatform module); the Spring server can only be imported into a JVM module. A
  module may import from several modules, and also generate code of its own with `add(...)`. The importing module
  needs the libraries the code uses (Spring, Ktor, `de.quati.ogen:client-ktor`), and the same ogen version as `:api`.
- Every module that generates code needs its own `utilPackageName`, also each `:api` of a split: the util classes of
  all of them end up in one application.
- All settings, server and client ones included, are made in `:api`.
- In a multiplatform module, `serverSpringV4` requires `exportServerSpringV4 = true`: Spring code doesn't compile in
  `commonMain`.

Exports only work between modules of the same Gradle build, not across included builds. If the models come from
another build or a published library instead, configure the same spec and package name in the other module with
`model { skipGeneration = true }`, so that its code refers to the shared models without generating them again. Every
setting that shapes the models must then be the same in both modules: type and schema mappings, `postfix`,
`beanValidation` and the `operationIdGenerator`.

## Documentation

- [Models](docs/models.md): property names, objects and `additionalProperties`, Bean Validation
- [Spring Boot Server](docs/spring-server.md): security context, typed responses, request bodies, the QUERY method
- [Ktor Client](docs/ktor-client.md): typed responses per status code, streamed responses, the raw request
- [Validator](docs/validator.md): naming conventions, all rules with their default severities, rule sets

## Tasks

The plugin registers the following tasks:

- `ogenGenerate`: Generates Kotlin code from the configured OpenAPI specifications into
  `build/generated/sources/ogen`, validating them first unless validation is turned off. This task is automatically
  hooked into the Kotlin compilation process. It runs on every build and is not compatible with the configuration
  cache.
- `ogenValidate`: Validates the OpenAPI specifications against the configured rules without generating code.

## Requirements

- JDK 21 or higher
- Kotlin 2.3 or higher

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to build, test and submit changes.

## License

This project is licensed under the [MIT License](LICENSE).
