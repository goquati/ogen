import kotlinx.serialization.json.ClassDiscriminatorMode
import de.quati.ogen.oas.schemas.gen.model.RecursiveExtrasDto
import de.quati.ogen.oas.schemas.gen.model.OneOfExtras3Dto
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.SerializationException
import de.quati.ogen.oas.schemas.gen.model.OneOfExtrasDto
import de.quati.ogen.oas.schemas.gen.model.OneOfExtras2Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfExtras1Dto
import de.quati.ogen.oas.schemas.gen.model.PatternPropertiesObjectDto
import de.quati.ogen.oas.schemas.gen.model.RequiredAdditionalPropertyDto
import de.quati.ogen.oas.schemas.gen.model.RequiredObjectAdditionalPropertyDto
import de.quati.ogen.oas.schemas.gen.model.RequiredOpenAdditionalPropertyDto
import de.quati.ogen.oas.schemas.gen.model.SameKotlinNameDto
import de.quati.ogen.oas.schemas.gen.model.SameKotlinNameUnionDto
import de.quati.ogen.oas.schemas.gen.model.SameKotlinNameVariantDto
import de.quati.ogen.oas.schemas.gen.model.AdditionalPropertiesInlineObjectDto
import de.quati.ogen.oas.schemas.gen.model.AdditionalPropertiesOpenObjectDto
import de.quati.kotlin.util.toOption
import de.quati.ogen.UserId
import de.quati.ogen.oas.schemas.gen.model.AllOfMixed1Dto
import de.quati.ogen.oas.schemas.gen.model.AllOfMixed2Dto
import de.quati.ogen.oas.schemas.gen.model.AllOfRef1Dto
import de.quati.ogen.oas.schemas.gen.model.AllOfRef2Dto
import de.quati.ogen.oas.schemas.gen.model.AllOfRefDto
import de.quati.ogen.oas.schemas.gen.model.AnyOfMixed1Dto
import de.quati.ogen.oas.schemas.gen.model.AnyOfMixed2Dto
import de.quati.ogen.oas.schemas.gen.model.AnyOfPrimitiveDto
import de.quati.ogen.oas.schemas.gen.model.AnyOfRefDto
import de.quati.ogen.oas.schemas.gen.model.ArrayOfUnionsDto
import de.quati.ogen.oas.schemas.gen.model.NullableNameDto
import de.quati.ogen.oas.schemas.gen.model.NullableObjectDto
import de.quati.ogen.oas.schemas.gen.model.RefsToNullableSchemasDto
import de.quati.ogen.oas.schemas.gen.model.AliasTargetDto
import de.quati.ogen.oas.schemas.gen.model.RefsToAliasesDto
import de.quati.ogen.oas.schemas.gen.model.ArrayNullableMappedDto
import de.quati.ogen.oas.schemas.gen.model.ArrayNullablePrimitiveDto
import de.quati.ogen.oas.schemas.gen.model.MapNullableMappedDto
import de.quati.ogen.oas.schemas.gen.model.MapNullablePrimitiveDto
import de.quati.ogen.oas.schemas.gen.model.NullableItemsAndValuesDto
import de.quati.ogen.oas.schemas.gen.model.AdditionalPropertiesAnyObjectDto
import de.quati.ogen.oas.schemas.gen.model.AdditionalPropertiesClosedObjectDto
import de.quati.ogen.oas.schemas.gen.model.AdditionalPropertiesObjectDto
import de.quati.ogen.oas.schemas.gen.model.ContentKindDto
import de.quati.ogen.oas.schemas.gen.model.LocaleDto
import de.quati.ogen.oas.schemas.gen.model.MapInnerObjectDto
import de.quati.ogen.oas.schemas.gen.model.MapPrimitiveDto
import de.quati.ogen.oas.schemas.gen.model.MapRefDto
import de.quati.ogen.oas.schemas.gen.model.NestedUnionDto
import de.quati.ogen.oas.schemas.gen.model.OneOfBareMapping1Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfBareMapping2Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfBareMappingDto
import de.quati.ogen.oas.schemas.gen.model.OneOfDiscriminator1Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfDiscriminator2Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfDiscriminatorDto
import de.quati.ogen.oas.schemas.gen.model.OneOfMapping1Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfMapping2Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfMappingDto
import de.quati.ogen.oas.schemas.gen.model.OneOfPartialMapping1Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfPartialMapping2Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfPartialMappingDto
import de.quati.ogen.oas.schemas.gen.model.OneOfTagOnly1Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfTagOnly2Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfTagOnlyDto
import de.quati.ogen.oas.schemas.gen.model.OneOfAliasDto
import de.quati.ogen.oas.schemas.gen.model.OneOfAliasTargetMapping1Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfAliasTargetMapping2Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfAliasTargetMappingDto
import de.quati.ogen.oas.schemas.gen.model.OneOfAlias1Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfAlias2Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfAliasMappingDto
import de.quati.ogen.oas.schemas.gen.model.OneOfAliasMapping1Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfAliasMapping2Dto
import de.quati.ogen.oas.schemas.gen.model.OneOfMixedDto
import de.quati.ogen.oas.schemas.gen.model.OneOfPrimitiveDto
import de.quati.ogen.oas.schemas.gen.model.PunctuatedNamesDto
import de.quati.ogen.oas.schemas.gen.model.RecursiveObjectDto
import de.quati.ogen.oas.schemas.gen.model.RoleDto
import de.quati.ogen.oas.schemas.gen.model.TenantDto
import de.quati.ogen.oas.schemas.gen.model.TenantIdDto
import de.quati.ogen.oas.schemas.gen.model.UserDto
import de.quati.ogen.oas.schemas.gen.model.UserNameDto
import io.kotest.matchers.shouldBe
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.uuid.Uuid

class ModelsV31Test {
    companion object {
        private val json = Json {
            encodeDefaults = false      // omit Undefined (defaults)
            explicitNulls = true        // keep "field": null when Some(null)
        }

        private inline fun <reified T> T.test(expectedString: String? = null) {
            val str = json.encodeToString<T>(this)
            val obj = json.decodeFromString<T>(str)
            obj shouldBe this
            if (expectedString != null)
                str shouldBe expectedString
        }
    }

    @Test
    fun `test UserDto`() {
        UserDto(
            id = UserId("a501c1ca-c20d-4dac-90d4-57905ead8e2f"),
            name = null,
            email = "",
            height = 1.80.toBigDecimal(),
            weight = null,
            verified = true,
            locale = LocaleDto.EN,
            friends = listOf()
        ).test("""{"id":"a501c1ca-c20d-4dac-90d4-57905ead8e2f","name":null,"email":"","height":"1.8","weight":null,"verified":true,"locale":"en","friends":[]}""")
        UserDto(
            id = UserId("c826e9b3-77b6-4f09-b75f-9ab51b4a90d2"),
            name = UserNameDto("FooBar"),
            email = "foobar@example.com",
            height = 1.73.toBigDecimal(),
            weight = 3.14.toBigDecimal(),
            verified = true,
            locale = LocaleDto.DE,
            friends = listOf(
                UserId("16cbd7b5-955f-4757-bf65-dde3e640e8b7"),
                UserId("652f479c-f823-467d-a56c-c6674afcf37d"),
            )
        ).test("""{"id":"c826e9b3-77b6-4f09-b75f-9ab51b4a90d2","name":"FooBar","email":"foobar@example.com","height":"1.73","weight":"3.14","verified":true,"locale":"de","friends":["16cbd7b5-955f-4757-bf65-dde3e640e8b7","652f479c-f823-467d-a56c-c6674afcf37d"]}""")
    }

    @Test
    fun `test enums`() {
        LocaleDto.EN.test(expectedString = "\"en\"")
        LocaleDto.DE.test(expectedString = "\"de\"")

        RoleDto.MEMBER.test(expectedString = "\"member\"")
        RoleDto.ADMIN.test(expectedString = "\"admin\"")
    }

    @Test
    fun `test UserDto nullable fields`() {
        UserDto(
            id = UserId("c826e9b3-77b6-4f09-b75f-9ab51b4a90d2"),
            name = null, // nullable property
            email = "foobar@example.com",
            height = java.math.BigDecimal("1.73"),
            weight = null, // nullable property
            verified = true,
            locale = LocaleDto.DE,
            friends = listOf()
        ).test("""{"id":"c826e9b3-77b6-4f09-b75f-9ab51b4a90d2","name":null,"email":"foobar@example.com","height":"1.73","weight":null,"verified":true,"locale":"de","friends":[]}""")
    }

    @Test
    fun `test Tenant with inner objects members`() {
        TenantDto(
            id = TenantIdDto(Uuid.parse("af09a05a-aeb8-4d9a-b57b-2e1d578aedff")),
            createdAt = OffsetDateTime.ofInstant(
                Instant.ofEpochSecond(123_456_789),
                ZoneId.of("Europe/Berlin")
            ),
            parentId = null,
            name = null,
            members = listOf()
        ).test("""{"id":"af09a05a-aeb8-4d9a-b57b-2e1d578aedff","createdAt":"1973-11-29T22:33:09+01:00","parentId":null,"name":null,"members":[]}""")
        TenantDto(
            id = TenantIdDto(Uuid.parse("0aa3b372-3ae5-4e5c-92c0-9217be60d4cc")),
            createdAt = OffsetDateTime.ofInstant(
                Instant.ofEpochSecond(123_456_789 * 47),
                ZoneId.of("America/New_York")
            ),
            parentId = null,
            name = null,
            members = listOf(
                TenantDto.MembersItemDto(
                    id = UserId("0aa3b372-3ae5-4e5c-92c0-9217be60d4cc"),
                    name = UserNameDto("FooBar"),
                    email = "foo@bar.com",
                    roles = listOf(RoleDto.ADMIN, RoleDto.MEMBER)
                ),
                TenantDto.MembersItemDto(
                    id = UserId("59ba3ff4-b2f7-456d-b80d-5149087c62f1"),
                    name = null,
                    email = "hello@world.com",
                    roles = listOf()
                ),
            )
        ).test("""{"id":"0aa3b372-3ae5-4e5c-92c0-9217be60d4cc","createdAt":"2017-10-08T18:29:47-04:00","parentId":null,"name":null,"members":[{"id":"0aa3b372-3ae5-4e5c-92c0-9217be60d4cc","name":"FooBar","email":"foo@bar.com","roles":["admin","member"]},{"id":"59ba3ff4-b2f7-456d-b80d-5149087c62f1","name":null,"email":"hello@world.com","roles":[]}]}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test oneOf with discriminator`() {
        OneOfDiscriminator1Dto().test(expectedString = """{}""") // TODO ok?
        OneOfDiscriminator2Dto().test(expectedString = """{}""") // TODO ok?
        (OneOfDiscriminator1Dto() as OneOfDiscriminatorDto).test(expectedString = """{"objectType":"OneOfDiscriminator1"}""")
        (OneOfDiscriminator2Dto() as OneOfDiscriminatorDto).test(expectedString = """{"objectType":"OneOfDiscriminator2"}""")

        OneOfDiscriminator1Dto(bar = "hello".toOption()).test(expectedString = """{"bar":"hello"}""") // TODO ok?
        OneOfDiscriminator2Dto(foo = "world".toOption()).test(expectedString = """{"foo":"world"}""") // TODO ok?
        (OneOfDiscriminator1Dto(bar = "abc".toOption()) as OneOfDiscriminatorDto).test(expectedString = """{"objectType":"OneOfDiscriminator1","bar":"abc"}""")
        (OneOfDiscriminator2Dto(foo = "def".toOption()) as OneOfDiscriminatorDto).test(expectedString = """{"objectType":"OneOfDiscriminator2","foo":"def"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test oneOf with discriminator and mapping`() {
        OneOfMapping1Dto().test(expectedString = """{}""") // TODO ok?
        OneOfMapping2Dto().test(expectedString = """{}""") // TODO ok?
        (OneOfMapping1Dto() as OneOfMappingDto).test(expectedString = """{"objectType":"obj1"}""")
        (OneOfMapping2Dto() as OneOfMappingDto).test(expectedString = """{"objectType":"obj2"}""")

        OneOfMapping1Dto(bar = "hello".toOption()).test(expectedString = """{"bar":"hello"}""") // TODO ok?
        OneOfMapping2Dto(foo = "world".toOption()).test(expectedString = """{"foo":"world"}""") // TODO ok?
        (OneOfMapping1Dto(bar = "abc".toOption()) as OneOfMappingDto).test(expectedString = """{"objectType":"obj1","bar":"abc"}""")
        (OneOfMapping2Dto(foo = "def".toOption()) as OneOfMappingDto).test(expectedString = """{"objectType":"obj2","foo":"def"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test oneOf with discriminator mapping by schema name`() {
        (OneOfBareMapping1Dto(bar = "abc") as OneOfBareMappingDto).test(expectedString = """{"objectType":"bare1","bar":"abc"}""")
        (OneOfBareMapping2Dto(foo = "def") as OneOfBareMappingDto).test(expectedString = """{"objectType":"bare2","foo":"def"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test oneOf with partial discriminator mapping`() {
        (OneOfPartialMapping1Dto(bar = "abc") as OneOfPartialMappingDto).test(expectedString = """{"objectType":"part1","bar":"abc"}""")
        (OneOfPartialMapping2Dto(foo = "def") as OneOfPartialMappingDto).test(expectedString = """{"objectType":"OneOfPartialMapping2","foo":"def"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test oneOf with discriminator mapping to the target of an alias variant`() {
        (OneOfAliasTargetMapping1Dto(bar = "abc") as OneOfAliasTargetMappingDto).test(expectedString = """{"objectType":"target1","bar":"abc"}""")
        (OneOfAliasTargetMapping2Dto(foo = "def") as OneOfAliasTargetMappingDto).test(expectedString = """{"objectType":"target2","foo":"def"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test oneOf with tag-only variant`() {
        (OneOfTagOnly1Dto as OneOfTagOnlyDto).test(expectedString = """{"objectType":"tag1"}""")
        (OneOfTagOnly2Dto(foo = "x") as OneOfTagOnlyDto).test(expectedString = """{"objectType":"tag2","foo":"x"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test allOf with ref`() {
        AllOfRef1Dto(
            bar1 = "abc", bar2 = null,
        ).test(expectedString = """{"bar1":"abc","bar2":null}""")
        AllOfRef1Dto(
            bar1 = "abc", bar2 = "def",
            bar3 = "asd".toOption(), bar4 = "fgh".toOption(),
        ).test(expectedString = """{"bar1":"abc","bar2":"def","bar3":"asd","bar4":"fgh"}""")

        AllOfRef2Dto(
            foo1 = "ghi", foo2 = null,
        ).test(expectedString = """{"foo1":"ghi","foo2":null}""")
        AllOfRef2Dto(
            foo1 = "ghi", foo2 = "klm",
            foo3 = "nop".toOption(), foo4 = null.toOption(),
        ).test(expectedString = """{"foo1":"ghi","foo2":"klm","foo3":"nop","foo4":null}""")

        AllOfRefDto(
            bar1 = "abc", bar2 = null,
            foo1 = "ghi", foo2 = null,
        ).test(expectedString = """{"bar1":"abc","bar2":null,"foo1":"ghi","foo2":null}""")
        AllOfRefDto(
            bar1 = "abc", bar2 = "def",
            bar3 = "asd".toOption(), bar4 = "fgh".toOption(),
            foo1 = "ghi", foo2 = "klm",
            foo3 = "nop".toOption(), foo4 = null.toOption(),
        ).test(expectedString = """{"bar1":"abc","bar2":"def","bar3":"asd","bar4":"fgh","foo1":"ghi","foo2":"klm","foo3":"nop","foo4":null}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test allOf with mixed 1`() {
        AllOfMixed1Dto(
            bar1 = "abc", bar2 = null,
            quati1 = "foo"
        ).test(expectedString = """{"bar1":"abc","bar2":null,"quati1":"foo"}""")
        AllOfMixed1Dto(
            bar1 = "abc", bar2 = "def",
            bar3 = "asd".toOption(), bar4 = "fgh".toOption(),
            quati1 = "ghi", quati2 = "klm".toOption(),
        ).test(expectedString = """{"bar1":"abc","bar2":"def","bar3":"asd","bar4":"fgh","quati1":"ghi","quati2":"klm"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test allOf with mixed 2`() {
        AllOfMixed2Dto(
            bar1 = "abc", bar2 = null,
            foo1 = "ghi", foo2 = null,
            quati1 = "foo"
        ).test(expectedString = """{"bar1":"abc","bar2":null,"foo1":"ghi","foo2":null,"quati1":"foo"}""")
        AllOfMixed2Dto(
            bar1 = "abc", bar2 = "def",
            bar3 = "asd".toOption(), bar4 = "fgh".toOption(),
            foo1 = "ghi", foo2 = "klm",
            foo3 = "nop".toOption(), foo4 = null.toOption(),
            quati1 = "ghi", quati2 = "klm".toOption(),
        ).test(expectedString = """{"bar1":"abc","bar2":"def","bar3":"asd","bar4":"fgh","foo1":"ghi","foo2":"klm","foo3":"nop","foo4":null,"quati1":"ghi","quati2":"klm"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test anyOf with ref`() {
        AnyOfRefDto().test(expectedString = """{}""") // TODO actually not valid
        AnyOfRefDto(
            bar1 = "abc".toOption(), bar2 = "def".toOption(),
            bar3 = "asd".toOption(), bar4 = "fgh".toOption(),
            foo1 = "ghi".toOption(), foo2 = "klm".toOption(),
            foo3 = "nop".toOption(), foo4 = null.toOption(),
        ).test(expectedString = """{"bar1":"abc","bar2":"def","bar3":"asd","bar4":"fgh","foo1":"ghi","foo2":"klm","foo3":"nop","foo4":null}""")

        // Edge cases for anyOf: only one side
        AnyOfRefDto(
            bar1 = "abc".toOption(),
            bar2 = null.toOption()
        ).test(expectedString = """{"bar1":"abc","bar2":null}""")

        AnyOfRefDto(
            foo1 = "ghi".toOption(),
            foo2 = "klm".toOption()
        ).test(expectedString = """{"foo1":"ghi","foo2":"klm"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test anyOf with mixed 1`() {
        AnyOfMixed1Dto().test(expectedString = """{}""") // TODO actually not valid
        AnyOfMixed1Dto(
            bar1 = "abc".toOption(), bar2 = "def".toOption(),
            bar3 = "asd".toOption(), bar4 = "fgh".toOption(),
            quati1 = "ghi".toOption(), quati2 = "klm".toOption(),
        ).test(expectedString = """{"bar1":"abc","bar2":"def","bar3":"asd","bar4":"fgh","quati1":"ghi","quati2":"klm"}""")

        // Edge cases for anyOf mixed
        AnyOfMixed1Dto(
            quati1 = "only mixed".toOption()
        ).test(expectedString = """{"quati1":"only mixed"}""")
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test anyOf with mixed 2`() {
        AnyOfMixed2Dto().test(expectedString = """{}""") // TODO actually not valid
        AnyOfMixed2Dto(
            bar1 = "abc".toOption(), bar2 = "def".toOption(),
            bar3 = "asd".toOption(), bar4 = "fgh".toOption(),
            foo1 = "ghi".toOption(), foo2 = "klm".toOption(),
            foo3 = "nop".toOption(), foo4 = null.toOption(),
            quati1 = "ghi".toOption(), quati2 = "klm".toOption(),
        ).test(expectedString = """{"bar1":"abc","bar2":"def","bar3":"asd","bar4":"fgh","foo1":"ghi","foo2":"klm","foo3":"nop","foo4":null,"quati1":"ghi","quati2":"klm"}""")

        AnyOfMixed2Dto(
            bar1 = "val".toOption(),
            foo1 = "val".toOption(),
            quati1 = "val".toOption()
        ).test(expectedString = """{"bar1":"val","foo1":"val","quati1":"val"}""")
    }

    @Test
    fun `test oneOf primitive`() {
        OneOfPrimitiveDto(JsonPrimitive("hello")).test(expectedString = "\"hello\"")
        OneOfPrimitiveDto(JsonPrimitive(123)).test(expectedString = "123")
        OneOfPrimitiveDto(JsonPrimitive(true)).test(expectedString = "true")
    }

    @Test
    fun `test oneOf mixed`() {
        OneOfMixedDto(JsonPrimitive("hello")).test(expectedString = "\"hello\"")
        OneOfMixedDto(JsonPrimitive(123)).test(expectedString = "123")
        OneOfMixedDto(buildJsonObject {
            put("bar1", "abc")
            put("bar2", null as String?)
        }).test(expectedString = """{"bar1":"abc","bar2":null}""")
    }

    @Test
    fun `test anyOf primitive`() {
        AnyOfPrimitiveDto(JsonPrimitive("hello")).test(expectedString = "\"hello\"")
        AnyOfPrimitiveDto(JsonPrimitive(123)).test(expectedString = "123")
    }

    @Test
    fun `test nested union`() {
        NestedUnionDto(JsonPrimitive("hello")).test(expectedString = "\"hello\"")
        NestedUnionDto(JsonPrimitive(123)).test(expectedString = "123")
        NestedUnionDto(JsonPrimitive(false)).test(expectedString = "false")
    }

    @Test
    fun `test additional properties`() {
        // A class of the declared properties, the others in a map of the type of `additionalProperties`.
        AdditionalPropertiesObjectDto(
            knownProperty = "value".toOption(),
            additionalProperties = mapOf("extra1" to 1, "extra2" to 2),
        ).test(expectedString = """{"knownProperty":"value","extra1":1,"extra2":2}""")
        AdditionalPropertiesObjectDto().test(expectedString = """{}""")

        // A map, not a JsonElement: `additionalProperties: true` is the same as `{}`.
        AdditionalPropertiesAnyObjectDto(
            mapOf("foo" to JsonPrimitive("bar"), "baz" to JsonPrimitive(true), "num" to JsonPrimitive(42))
        ).test(expectedString = """{"foo":"bar","baz":true,"num":42}""")

        // A class: `additionalProperties: false` next to properties adds nothing a class doesn't have.
        AdditionalPropertiesClosedObjectDto(knownProperty = "value")
            .test(expectedString = """{"knownProperty":"value"}""")
    }

    @Test
    fun `test class with additional properties`() {
        // `true`: untyped values; the map is named so it doesn't clash with the property `additionalProperties`.
        AdditionalPropertiesOpenObjectDto(
            knownProperty = "k".toOption(),
            additionalProperties = 1.toOption(),
            additionalProperties_ = mapOf("a" to JsonPrimitive("x"), "b" to JsonNull),
        ).test(expectedString = """{"knownProperty":"k","additionalProperties":1,"a":"x","b":null}""")

        // An inline object schema becomes a nested class.
        AdditionalPropertiesInlineObjectDto(
            additionalProperties = mapOf("a" to AdditionalPropertiesInlineObjectDto.AdditionalPropertyDto(foo = "x")),
        ).test(expectedString = """{"a":{"foo":"x"}}""")

        // `patternProperties` share the map with `additionalProperties`.
        PatternPropertiesObjectDto(knownProperty = "k".toOption(), additionalProperties = mapOf("x-a" to "1"))
            .test(expectedString = """{"knownProperty":"k","x-a":"1"}""")
        assertFailsWith<SerializationException> {
            json.decodeFromString<PatternPropertiesObjectDto>("""{"x-a":1}""")
        }

        // A required key that properties don't declare is a property of its own, checked like any other (#121).
        RequiredAdditionalPropertyDto(tenant = "t", additionalProperties = mapOf("a" to "x"))
            .test(expectedString = """{"tenant":"t","a":"x"}""")
        assertFailsWith<SerializationException> {
            json.decodeFromString<RequiredAdditionalPropertyDto>("""{"id":"a"}""")
        }

        // With `true`, the key is untyped.
        RequiredOpenAdditionalPropertyDto(tenant = JsonPrimitive(1), additionalProperties = mapOf("a" to JsonNull))
            .test(expectedString = """{"tenant":1,"a":null}""")
        assertFailsWith<SerializationException> {
            json.decodeFromString<RequiredOpenAdditionalPropertyDto>("""{"a":1}""")
        }
        // With an object schema, the key has the class of the map's values.
        RequiredObjectAdditionalPropertyDto(
            tenant = RequiredObjectAdditionalPropertyDto.AdditionalPropertyDto(name = "t"),
            additionalProperties = mapOf("a" to RequiredObjectAdditionalPropertyDto.AdditionalPropertyDto(name = "x")),
        ).test(expectedString = """{"tenant":{"name":"t"},"a":{"name":"x"}}""")
        assertFailsWith<SerializationException> {
            json.decodeFromString<RequiredObjectAdditionalPropertyDto>("""{"a":{"name":"x"}}""")
        }

        // A declared key in the map would be written twice.
        assertFailsWith<SerializationException> {
            json.encodeToString(AdditionalPropertiesObjectDto(additionalProperties = mapOf("knownProperty" to 1)))
        }
    }

    @Test
    fun `test properties with the same Kotlin name`() {
        // The name that already is the Kotlin name keeps it; the others get `_` appended and keep their JSON name.
        SameKotlinNameDto(
            xTenant_ = "a",
            xTenant = 1.toOption(),
            xTenant__ = false,
            additionalProperties = mapOf("x-other" to true),
        ).test(expectedString = """{"x-tenant":"a","xTenant":1,"x_tenant":false,"x-other":true}""")
        assertFailsWith<SerializationException> {
            json.decodeFromString<SameKotlinNameDto>("""{"x-tenant":"a"}""")
        }

        // The discriminator has no property in the variant, so it takes no name.
        (SameKotlinNameVariantDto(objectType = "a".toOption()) as SameKotlinNameUnionDto)
            .test(expectedString = """{"objectType":"SameKotlinNameVariant","object-type":"a"}""")
    }

    @Test
    fun `test oneOf variants with additional properties`() {
        (OneOfExtras1Dto(foo = "f".toOption(), additionalProperties = mapOf("n" to 1)) as OneOfExtrasDto)
            .test(expectedString = """{"objectType":"OneOfExtras1","foo":"f","n":1}""")
        (OneOfExtras2Dto(additionalProperties = mapOf("n" to JsonPrimitive("x"))) as OneOfExtrasDto)
            .test(expectedString = """{"objectType":"OneOfExtras2","n":"x"}""")
        json.decodeFromString<OneOfExtrasDto>("""{"n":2,"objectType":"OneOfExtras1"}""") shouldBe
            OneOfExtras1Dto(additionalProperties = mapOf("n" to 2))
        // The discriminator is no additional property, also when the variant doesn't declare it.
        (OneOfExtras3Dto(foo = "f".toOption(), additionalProperties = mapOf("n" to 1)) as OneOfExtrasDto)
            .test(expectedString = """{"objectType":"OneOfExtras3","foo":"f","n":1}""")
    }

    @Test
    fun `test additional properties with discriminators in all objects`() {
        val json = Json(json) { classDiscriminatorMode = ClassDiscriminatorMode.ALL_JSON_OBJECTS }
        val value = AdditionalPropertiesObjectDto(knownProperty = "k".toOption(), additionalProperties = mapOf("n" to 1))
        val str = json.encodeToString(value)
        str shouldBe """{"type":"${AdditionalPropertiesObjectDto::class.qualifiedName}","knownProperty":"k","n":1}"""
        json.decodeFromString<AdditionalPropertiesObjectDto>(str) shouldBe value
        (OneOfExtras3Dto(foo = "f".toOption(), additionalProperties = mapOf("n" to 1)) as OneOfExtrasDto).let {
            val variant = json.encodeToString<OneOfExtrasDto>(it)
            variant shouldBe """{"objectType":"OneOfExtras3","foo":"f","n":1}"""
            json.decodeFromString<OneOfExtrasDto>(variant) shouldBe it
        }
    }

    @Test
    fun `test additional properties of the class itself`() {
        RecursiveExtrasDto(
            name = "root".toOption(),
            additionalProperties = mapOf("child" to RecursiveExtrasDto(name = "child".toOption())),
        ).test(expectedString = """{"name":"root","child":{"name":"child"}}""")
    }

    @Test
    fun `test class with additional properties from no object`() {
        for (input in listOf("\"abc\"", "[]", "1", "null"))
            assertFailsWith<SerializationException>(input) {
                json.decodeFromString<AdditionalPropertiesObjectDto>(input)
            }
    }

    @Test
    fun `test array of unions`() {
        ArrayOfUnionsDto(
            listOf(
                OneOfPrimitiveDto(JsonPrimitive("a")),
                OneOfPrimitiveDto(JsonPrimitive(1)),
                OneOfPrimitiveDto(JsonPrimitive(true))
            )
        ).test(expectedString = """["a",1,true]""")
    }

    @Test
    fun `test recursive object`() {
        RecursiveObjectDto(
            name = "child".toOption(),
            parent = RecursiveObjectDto(
                name = "parent".toOption()
            ).toOption()
        ).test(expectedString = """{"name":"child","parent":{"name":"parent"}}""")

        RecursiveObjectDto(
            name = "root".toOption(),
            parent = null.toOption()
        ).test(expectedString = """{"name":"root","parent":null}""")

        RecursiveObjectDto(
            name = "root".toOption(),
        ).test(expectedString = """{"name":"root"}""")
    }

    @Test
    fun `test map object with ref`() {
        MapRefDto(
            mapOf(
                "key1" to OneOfPrimitiveDto(JsonPrimitive("val1")),
                "key2" to OneOfPrimitiveDto(JsonPrimitive(42)),
                "key3" to OneOfPrimitiveDto(JsonPrimitive(true))
            )
        ).test(expectedString = """{"key1":"val1","key2":42,"key3":true}""")
    }

    @Test
    fun `test map object with primitive`() {
        MapPrimitiveDto(mapOf(
            "key1" to 47,
            "key2" to 3,
            "key3" to 0
        )).test(expectedString = """{"key1":47,"key2":3,"key3":0}""")
    }

    @Test
    fun `test map object with inner object`() {
        MapInnerObjectDto(mapOf(
            "key1" to MapInnerObjectDto.ValueDto(),
            "key2" to MapInnerObjectDto.ValueDto(
                foo = "gg".toOption(),
            ),
            "key3" to MapInnerObjectDto.ValueDto(
                foo = "xy".toOption(),
                bar = 42.toOption()
            ),
        )).test(expectedString = """{"key1":{},"key2":{"foo":"gg"},"key3":{"foo":"xy","bar":42}}""")
    }

    @Test
    fun `test enum values`() {
        LocaleDto.DE.value shouldBe "de"
        LocaleDto.EN.value shouldBe "en"

        RoleDto.ADMIN.value shouldBe "admin"
        RoleDto.MEMBER.value shouldBe "member"
    }

    @Test
    fun `test punctuated names`() {
        ContentKindDto.TEXT_PLAIN.test(expectedString = "\"text/plain\"")
        ContentKindDto.APPLICATION_JSON.test(expectedString = "\"application/json\"")

        PunctuatedNamesDto(
            bindingHostId = "host-1",
            routerExternal = true,
            kind = ContentKindDto.APPLICATION_JSON,
        ).test(expectedString = """{"binding:host_id":"host-1","router.external":true,"kind":"application/json"}""")
    }

    @Test
    fun `test map object with nullable primitive`() {
        MapNullablePrimitiveDto(mapOf(
            "key1" to 47,
            "key2" to null,
        )).test(expectedString = """{"key1":47,"key2":null}""")
    }

    @Test
    fun `test map object with nullable mapped type`() {
        MapNullableMappedDto(mapOf(
            "key1" to java.math.BigDecimal("1.5"),
            "key2" to null,
        )).test(expectedString = """{"key1":"1.5","key2":null}""")
    }

    @Test
    fun `test array of nullable primitives`() {
        ArrayNullablePrimitiveDto(listOf("a", null)).test(expectedString = """["a",null]""")
    }

    @Test
    fun `test array of nullable mapped type`() {
        ArrayNullableMappedDto(listOf(java.math.BigDecimal("2.5"), null))
            .test(expectedString = """["2.5",null]""")
    }

    @Test
    fun `test object with nullable items and values`() {
        NullableItemsAndValuesDto(
            tags = listOf("x", null),
            labels = mapOf("k" to null),
        ).test(expectedString = """{"tags":["x",null],"labels":{"k":null}}""")
    }

    @Test
    fun `test references to nullable schemas`() {
        RefsToNullableSchemasDto(
            name = NullableNameDto("a"),
            obj = NullableObjectDto(foo = "x".toOption()),
            names = listOf(NullableNameDto("b"), null),
            byKey = mapOf("k" to NullableObjectDto(), "n" to null),
        ).test(expectedString = """{"name":"a","obj":{"foo":"x"},"names":["b",null],"byKey":{"k":{},"n":null}}""")
        RefsToNullableSchemasDto(
            name = null,
            obj = null,
            names = listOf(),
            byKey = mapOf(),
        ).test(expectedString = """{"name":null,"obj":null,"names":[],"byKey":{}}""")
    }

    @Test
    fun `test references to schema aliases`() {
        RefsToAliasesDto(
            plain = AliasTargetDto(foo = "a"),
            nullable = AliasTargetDto(foo = "b"),
            chained = null,
            items = listOf(AliasTargetDto(foo = "c")),
        ).test(expectedString = """{"plain":{"foo":"a"},"nullable":{"foo":"b"},"chained":null,"items":[{"foo":"c"}]}""")
        RefsToAliasesDto(
            plain = AliasTargetDto(foo = "a"),
            nullable = null,
            chained = AliasTargetDto(foo = "b"),
            items = listOf(),
        ).test(expectedString = """{"plain":{"foo":"a"},"nullable":null,"chained":{"foo":"b"},"items":[]}""")
        assertFailsWith<ClassNotFoundException> {
            Class.forName("de.quati.ogen.oas.schemas.gen.model.PlainAliasDto")
        }
    }

    @Test
    @OptIn(ExperimentalSerializationApi::class)
    fun `test oneOf with discriminator and a variant referenced through an alias`() {
        (OneOfAlias1Dto(bar = "abc".toOption()) as OneOfAliasDto).test(expectedString = """{"objectType":"OneOfAlias1","bar":"abc"}""")
        (OneOfAlias2Dto(foo = "def".toOption()) as OneOfAliasDto).test(expectedString = """{"objectType":"OneOfAlias2Alias","foo":"def"}""")
        (OneOfAliasMapping1Dto(bar = "abc".toOption()) as OneOfAliasMappingDto).test(expectedString = """{"objectType":"obj1","bar":"abc"}""")
        (OneOfAliasMapping2Dto(foo = "def".toOption()) as OneOfAliasMappingDto).test(expectedString = """{"objectType":"obj2","foo":"def"}""")
    }
}
