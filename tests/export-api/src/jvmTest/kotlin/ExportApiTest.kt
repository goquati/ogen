import io.kotest.assertions.throwables.shouldThrow
import kotlin.test.Test

/** The exported code is compiled by the importing modules only, never into this module's artifacts (#176). */
class ExportApiTest {
    private fun load(name: String) = Class.forName(name, false, javaClass.classLoader)

    @Test
    fun `models are compiled here`() {
        load("de.quati.ogen.export.gen.billing.model.InvoiceModel")
        load("de.quati.ogen.export.gen.orders.model.OrderDto")
    }

    @Test
    fun `server and client code are not`() {
        for (name in listOf(
            "de.quati.ogen.export.gen.billing.server.InvoicesApi",
            "de.quati.ogen.export.gen.util.server.spring.OgenWebFluxConversionConfig",
            "de.quati.ogen.export.gen.billing.client.InvoicesApi",
            "de.quati.ogen.export.gen.orders.client.OrdersApi",
        )) shouldThrow<ClassNotFoundException> { load(name) }
    }
}
