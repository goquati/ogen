import de.quati.ogen.plugin.intern.model.Component
import de.quati.ogen.plugin.intern.model.ComponentName
import de.quati.ogen.plugin.intern.validation.untypedDiscriminatorWarnings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** How a `oneOf` with a discriminator mapping becomes a sealed interface, or stays untyped when its tags are unclear. */
class TestDiscriminatorMapping {
    private val spec = "discriminator-mapping"
    private val schemas = validatorConfigs(spec).specs.single().toSpec().components.schemas

    private fun schema(name: String) = schemas.getValue(ComponentName.Schema.Root.parse(name))

    private fun tags(name: String) = assertIs<Component.Schema.SealedInterface>(schema(name)).schemas
        .mapValues { (_, ref) -> ref.name.toString() }

    private fun property(schema: String, property: String) =
        assertIs<Component.Schema.Obj>(schema(schema)).properties.getValue(property)

    @Test
    fun `a variant the mapping leaves out is tagged with its schema name`() {
        assertEquals(mapOf("a" to "P1", "P2" to "P2"), tags("Partial"))
    }

    @Test
    fun `a mapping to the schema an alias variant stands for matches it`() {
        assertEquals(mapOf("a" to "M1", "b" to "M2Alias"), tags("MappedToAliasTarget"))
    }

    @Test
    fun `a mapping to the schema an anyOf alias stands for matches it`() {
        assertEquals(mapOf("N1" to "N1", "b" to "N2AnyOfAlias"), tags("MappedToAnyOfAliasTarget"))
    }

    @Test
    fun `the implicit tag is the schema name as written, not the Kotlin name`() {
        assertEquals(mapOf("a" to "R1", "snake_case_r" to "SnakeCaseR"), tags("RawNameTags"))
    }

    @Test
    fun `a percent-encoded reference matches the mapping by its decoded name`() {
        assertEquals(mapOf("a" to "E1", "b" to "E2"), tags("EncodedRef"))
    }

    @Test
    fun `unclear tags leave the value untyped`() {
        listOf("Typo", "SeveralKeys", "TagClash", "VariantTwice", "VariantTwiceThroughAllOf", "NoReference", "NullFirst",
            "WithProperties")
            .forEach { assertIs<Component.Schema.Unknown>(schema(it), it) }
    }

    @Test
    fun `oneOfs that give a schema different tags or properties all stay untyped`() {
        listOf("TaggedThroughAlias", "TaggedByName", "OtherProperty", "TaggedHamster").forEach {
            assertIs<Component.Schema.Unknown>(schema(it), it)
        }
        // An inline oneOf is an untyped property, not a sealed interface without classes.
        assertIs<Component.Schema.Unknown>(property("Holder", "conflicting"))
    }

    @Test
    fun `oneOfs that agree on a schema's tag stay typed, whatever oneOfs without code say`() {
        assertEquals(mapOf("fish" to "Fish", "Bird" to "Bird"), tags("SharedFirst"))
        assertEquals(mapOf("fish" to "FishAlias"), tags("SharedSecond"))
        val inline = assertIs<Component.Schema.Ref>(property("Holder", "inline"))
        assertIs<Component.Schema.SealedInterface>(schemas.getValue(inline.name))
    }

    @Test
    fun `the validator names why a oneOf with a discriminator is untyped`() {
        assertWarnings(
            spec, ::untypedDiscriminatorWarnings, listOf(
                "oneOf with discriminator in 'Typo' becomes an untyped value (JsonElement): " +
                    "mapping 'b' names 'Bb', which is no alternative",
                "oneOf with discriminator in 'SeveralKeys' becomes an untyped value (JsonElement): " +
                    "mapping keys 'a' and 'a2' both name schema 'A'",
                "oneOf with discriminator in 'TagClash' becomes an untyped value (JsonElement): " +
                    "alternatives 'A' and 'B' have the same tag 'B'",
                "oneOf with discriminator in 'VariantTwice' becomes an untyped value (JsonElement): " +
                    "alternatives 'B' and 'BAlias' are both schema 'B'",
                "oneOf with discriminator in 'VariantTwiceThroughAllOf' becomes an untyped value (JsonElement): " +
                    "alternatives 'B' and 'BAllOfAlias' are both schema 'B'",
                "oneOf with discriminator in 'NoReference' becomes an untyped value (JsonElement): " +
                    "alternative 1 is no reference",
                "oneOf with discriminator in 'NullFirst' becomes an untyped value (JsonElement): " +
                    "alternative 2 is no reference",
                "oneOf with discriminator in 'WithProperties' becomes an untyped value (JsonElement): it has properties",
                "oneOf with discriminator in 'TaggedThroughAlias' becomes an untyped value (JsonElement): " +
                    "schema 'Dog' is tagged 'DogAlias' (property 'kind') here, but 'Dog' (property 'kind') in 'TaggedByName'",
                "oneOf with discriminator in 'TaggedByName' becomes an untyped value (JsonElement): " +
                    "schema 'Dog' is tagged 'Dog' (property 'kind') here, but 'DogAlias' (property 'kind') in " +
                    "'TaggedThroughAlias'; schema 'Cat' is tagged 'Cat' (property 'kind') here, but 'Cat' " +
                    "(property 'type') in 'OtherProperty'",
                "oneOf with discriminator in 'OtherProperty' becomes an untyped value (JsonElement): " +
                    "schema 'Cat' is tagged 'Cat' (property 'type') here, but 'Cat' (property 'kind') in 'TaggedByName'",
                "oneOf with discriminator in 'Holder.conflicting' becomes an untyped value (JsonElement): " +
                    "schema 'Hamster' is tagged 'h' (property 'kind') here, but 'Hamster' (property 'kind') in " +
                    "'TaggedHamster'",
                "oneOf with discriminator in 'TaggedHamster' becomes an untyped value (JsonElement): " +
                    "schema 'Hamster' is tagged 'Hamster' (property 'kind') here, but 'h' (property 'kind') in " +
                    "'Holder.conflicting'",
            )
        )
    }
}
