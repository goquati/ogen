import de.quati.ogen.plugin.intern.model.Component
import de.quati.ogen.plugin.intern.model.ComponentName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** How a `oneOf` with a discriminator mapping becomes a sealed interface, or stays untyped when its tags are unclear. */
class TestDiscriminatorMapping {
    private val schemas = validatorConfigs("discriminator-mapping").specs.single().toSpec().components.schemas

    private fun schema(name: String) = schemas.getValue(ComponentName.Schema.Root.parse(name))

    private fun tags(name: String) = assertIs<Component.Schema.SealedInterface>(schema(name)).schemas
        .mapValues { (_, ref) -> ref.name.toString() }

    @Test
    fun `a variant the mapping leaves out is tagged with its schema name`() {
        assertEquals(mapOf("a" to "A", "B" to "B"), tags("Partial"))
    }

    @Test
    fun `a mapping to the schema an alias variant stands for matches it`() {
        assertEquals(mapOf("a" to "A", "b" to "BAlias"), tags("MappedToAliasTarget"))
    }

    @Test
    fun `unclear tags leave the value untyped`() {
        listOf("Typo", "SeveralKeys", "TagClash", "VariantTwice").forEach {
            assertIs<Component.Schema.Unknown>(schema(it), it)
        }
    }
}
