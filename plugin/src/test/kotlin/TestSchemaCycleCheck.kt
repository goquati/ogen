import de.quati.ogen.plugin.intern.validation.schemaCycleErrors
import de.quati.ogen.plugin.intern.validation.undefinedRequiredPropertyErrors
import kotlin.test.Test
import kotlin.test.assertEquals

class TestSchemaCycleCheck {
    @Test
    fun testSchemaCycles() {
        assertErrors(
            "schema-cycles", ::schemaCycleErrors, listOf(
                "schema 'SelfExtending' includes itself via allOf: SelfExtending -> SelfExtending",
                "schema 'First' includes itself via allOf: First -> Second -> First",
                "schema 'SelfChoosing' includes itself via anyOf: SelfChoosing -> SelfChoosing",
                "schema 'OneOfSelf' includes itself via oneOf: OneOfSelf -> OneOfSelf",
                "schema 'Nested' includes itself via anyOf: Nested -> Nested",
                "schema 'Alias' includes itself via allOf: Alias -> Aliased -> Alias",
                "schema 'RefOne' includes itself via \$ref: RefOne -> RefTwo -> RefOne",
            )
        )
    }

    // Other checks that follow composition members must not loop on such a spec.
    @Test
    fun testOtherChecksStopAtCycles() {
        assertEquals(emptyList(), undefinedRequiredPropertyErrors(parsedSpec("schema-cycles")))
    }
}
