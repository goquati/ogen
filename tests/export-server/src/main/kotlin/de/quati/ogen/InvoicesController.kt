package de.quati.ogen

import de.quati.ogen.export.gen.billing.model.FetchInvoiceLabelsResponse200BodyModel
import de.quati.ogen.export.gen.billing.model.InvoiceModel
import de.quati.ogen.export.gen.billing.model.IssueInvoiceRequestBodyModel
import de.quati.ogen.export.gen.billing.server.InvoicesApi
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import kotlin.time.Instant

@Service
class InvoicesController : InvoicesApi {
    override suspend fun issueInvoice(issueInvoiceRequestBodyModel: IssueInvoiceRequestBodyModel) =
        ResponseEntity.status(HttpStatus.CREATED).body(
            InvoiceModel(
                id = "inv-1",
                customerId = issueInvoiceRequestBodyModel.customerId,
                items = issueInvoiceRequestBodyModel.items,
                createdAt = Instant.parse("2026-01-02T03:04:05Z"),
            )
        )

    override suspend fun fetchInvoiceLabels(invoiceId: String, labels: List<String>?) =
        ResponseEntity.ok(FetchInvoiceLabelsResponse200BodyModel(invoiceId = invoiceId, labels = labels.orEmpty()))
}
