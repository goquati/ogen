import de.quati.ogen.plugin.intern.oas.OasParser
import de.quati.ogen.plugin.intern.oas.load.ResourceLoader
import de.quati.ogen.plugin.intern.validation.ValidatedSpec
import de.quati.ogen.plugin.intern.validation.oneOfWithPropertiesWarnings
import de.quati.ogen.plugin.intern.validation.unsupportedOperationWarnings
import de.quati.ogen.plugin.intern.validation.unusedSchemaWarnings
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals

class TestRecommendationChecks {
    private fun spec(yaml: String): ValidatedSpec {
        val result = OasParser.parse(URI("mem:/spec.yaml"), ResourceLoader { ResourceLoader.Resource.Text(yaml, "spec.yaml") })
        return ValidatedSpec(result.openApi ?: error(result.errors.toString()), result.sourceVersion!!, result.bundle)
    }

    private val header = "openapi: 3.1.0\ninfo: {title: t, version: '1'}\n"

    @Test
    fun `schemas no operation uses`() {
        val spec = spec(
            header + """
            paths:
              /pets:
                get:
                  responses:
                    '200':
                      description: ok
                      content:
                        application/json:
                          schema: {${'$'}ref: '#/components/schemas/Pet'}
            components:
              schemas:
                Pet: {properties: {owner: {${'$'}ref: '#/components/schemas/Owner'}}}
                Owner: {type: object}
                Cat: {allOf: [{${'$'}ref: '#/components/schemas/Pet'}]}
                Dog: {allOf: [{${'$'}ref: '#/components/schemas/Pet'}], properties: {collar: {${'$'}ref: '#/components/schemas/Collar'}}}
                Collar: {type: object}
                Orphan: {type: object}
                OrphanChild: {allOf: [{${'$'}ref: '#/components/schemas/Orphan'}]}
            """.trimIndent()
        )
        assertEquals(
            listOf("schema 'Orphan' is not used by any operation", "schema 'OrphanChild' is not used by any operation"),
            unusedSchemaWarnings(spec),
        )
    }

    // In 3.0 the migration moves a nullable `allOf` into `anyOf: [{allOf: …}, {type: 'null'}]`; its references are
    // still local there, also when one nullable `allOf` lies in another (#157).
    @Test
    fun `schemas behind a nullable allOf in 3_0 are used`() {
        val spec = spec(
            "openapi: 3.0.3\ninfo: {title: t, version: '1'}\n" + """
            paths:
              /u:
                get:
                  responses:
                    '200':
                      description: ok
                      content:
                        application/json:
                          schema: {${'$'}ref: '#/components/schemas/U'}
            components:
              schemas:
                U:
                  type: object
                  properties:
                    status: {allOf: [{${'$'}ref: '#/components/schemas/S'}], nullable: true}
                    nested:
                      nullable: true
                      allOf:
                        - properties:
                            inner: {allOf: [{${'$'}ref: '#/components/schemas/Inner'}], nullable: true}
                        - {${'$'}ref: '#/components/schemas/Outer'}
                S: {type: string, enum: [a, b]}
                Inner: {type: object}
                Outer: {type: object}
                Orphan: {type: object}
            """.trimIndent()
        )
        assertEquals(listOf("schema 'Orphan' is not used by any operation"), unusedSchemaWarnings(spec))
    }

    // A kept schema counts as used, and so do the schemas it refers to; only `true`, also quoted, keeps one.
    @Test
    fun `schemas kept with x-ogen-keep`() {
        for (version in listOf("3.0.3", "3.1.0")) {
            val spec = spec(
                "openapi: $version\ninfo: {title: t, version: '1'}\npaths: {}\n" + """
                components:
                  schemas:
                    ProblemType: {type: string, enum: [not-found], x-ogen-keep: true}
                    Problem: {properties: {detail: {${'$'}ref: '#/components/schemas/Detail'}}, x-ogen-keep: true}
                    Detail: {type: object}
                    NotKept: {type: object, x-ogen-keep: false}
                    KeptAsString: {type: object, x-ogen-keep: "true"}
                """.trimIndent()
            )
            assertEquals(listOf("schema 'NotKept' is not used by any operation"), unusedSchemaWarnings(spec), version)
        }
    }

    // Every keyword that holds a schema counts, also below a kept schema.
    @Test
    fun `schemas referenced through any schema keyword`() {
        fun ref(name: String) = "{\$ref: '#/components/schemas/$name'}"
        val spec = spec(
            header + """
            paths:
              /tags:
                get:
                  responses:
                    '200':
                      description: ok
                      content:
                        application/json:
                          schema:
                            type: object
                            propertyNames: ${ref("TagKey")}
                            if: ${ref("If")}
                            then: ${ref("Then")}
                            else: ${ref("Else")}
                            dependentSchemas: {a: ${ref("Dependent")}}
                            unevaluatedProperties: ${ref("UnevaluatedProperties")}
                            properties:
                              payload: {type: string, contentMediaType: application/json, contentSchema: ${ref("Content")}}
                              animal:
                                oneOf: [${ref("Cat")}]
                                discriminator:
                                  propertyName: kind
                                  mapping: {dog: '#/components/schemas/Dog', bird: Bird}
                                  defaultMapping: '#/components/schemas/Fish'
            components:
              schemas:
                TagKey: {type: string}
                If: {type: object}
                Then: {type: object}
                Else: {type: object}
                Dependent: {type: object}
                UnevaluatedProperties: {type: string}
                Content: {type: object}
                Cat: {type: object}
                Dog: {type: object}
                Bird: {type: object}
                Fish: {type: object}
                Kept: {type: array, contains: ${ref("Contains")}, unevaluatedItems: ${ref("UnevaluatedItems")}, x-ogen-keep: true}
                Contains: {type: string}
                UnevaluatedItems: {type: string}
                Orphan: {type: object}
            """.trimIndent()
        )
        assertEquals(listOf("schema 'Orphan' is not used by any operation"), unusedSchemaWarnings(spec))
    }

    // Webhooks, callbacks and path items that refer to components/pathItems use schemas too.
    @Test
    fun `schemas used by webhooks, callbacks and referenced path items`() {
        fun body(name: String) =
            "{requestBody: {content: {application/json: {schema: {\$ref: '#/components/schemas/$name'}}}}, responses: {'200': {description: ok}}}"
        val spec = spec(
            header + """
            paths:
              /pets:
                post:
                  responses: {'200': {description: ok}}
                  callbacks:
                    inline: {'{${'$'}request.body#/url}': {post: ${body("InlineCallback")}}}
                    referenced: {${'$'}ref: '#/components/callbacks/Referenced'}
              /shared: {${'$'}ref: '#/components/pathItems/Shared'}
            webhooks:
              newPet: {post: ${body("Webhook")}}
            components:
              callbacks:
                Referenced: {'{${'$'}request.body#/url}': {post: ${body("ReferencedCallback")}}}
              pathItems:
                Shared: {post: ${body("SharedPathItem")}}
              schemas:
                InlineCallback: {type: object}
                ReferencedCallback: {type: object}
                SharedPathItem: {type: object}
                Webhook: {type: object}
                Orphan: {type: object}
            """.trimIndent()
        )
        assertEquals(listOf("schema 'Orphan' is not used by any operation"), unusedSchemaWarnings(spec))
    }

    @Test
    fun `properties next to oneOf`() {
        val spec = spec(
            header + """
            components:
              schemas:
                Mixed: {properties: {a: {type: string}}, oneOf: [{type: object}]}
                WithDiscriminatorProperty: {properties: {discriminator: {type: string}}, oneOf: [{type: object}]}
                AnyOf: {properties: {a: {type: string}}, anyOf: [{type: object}]}
            """.trimIndent()
        )
        assertEquals(
            listOf("schema 'Mixed' defines properties next to oneOf, which other tools may read differently"),
            oneOfWithPropertiesWarnings(spec),
        )
    }

    @Test
    fun `operations ogen does not generate`() {
        val spec = spec(
            "openapi: 3.2.0\ninfo: {title: t, version: '1'}\n" + """
            paths:
              /search:
                query: {responses: {'200': {description: ok}}}
                additionalOperations:
                  LINK: {responses: {'200': {description: ok}}}
            """.trimIndent()
        )
        assertEquals(
            listOf("operation '/search:LINK' is not generated: ogen does not support additionalOperations"),
            unsupportedOperationWarnings(spec),
        )
    }
}
