import de.quati.ogen.plugin.intern.tasks.Validator
import de.quati.ogen.plugin.intern.validation.brokenPathTemplateErrors
import de.quati.ogen.plugin.intern.validation.queryOrFragmentInPathErrors
import de.quati.ogen.plugin.intern.OgenException
import org.slf4j.event.Level
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TestPathTemplateCheck {
    @Test
    fun testBrokenPathTemplates() {
        assertErrors(
            "path-template-broken", ::brokenPathTemplateErrors, listOf(
                "path '/items/{}' has an empty variable",
                "path '/orders/{id' has an unclosed '{'",
                "path '/users/id}' has a '}' without a '{'",
            )
        )
    }

    @Test
    fun testNestedPathTemplate() {
        val logger = CapturingLogger()
        val e = assertFailsWith<OgenException> { Validator(logger).validate(validatorConfigs("path-template-nested")) }
        assertEquals(errorsMessage("path-template-nested", 1), e.message)
        assertContains(logger.at(Level.ERROR).map { it.trim() }, "path '/carts/{{id}}' has a variable inside a variable")
    }

    @Test
    fun testQueryAndFragmentInPaths() {
        assertErrors(
            "path-template-query", ::queryOrFragmentInPathErrors, listOf(
                "path '/items?limit=1' contains a query string; query parameters belong in 'parameters' with 'in: query'",
                "path '/items#top' contains a fragment, which never reaches the server",
                // One message per path; the query string comes first.
                "path '/pets?sort=name#top' contains a query string; query parameters belong in 'parameters' with 'in: query'",
            )
        )
    }

    @Test
    fun testValidPathTemplates() {
        assertPasses("path-template-valid", ::brokenPathTemplateErrors)
        assertPasses("path-template-valid", ::queryOrFragmentInPathErrors)
    }
}
