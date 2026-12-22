package de.quati.ogen.api

import de.quati.ogen.gen.model.DebugArrayParametersParamLevelsItemDto
import de.quati.ogen.gen.model.DebugLabelDto
import de.quati.ogen.gen.model.DebugLabelsDto
import de.quati.ogen.gen.model.DebugNoteDto
import de.quati.ogen.gen.model.DebugTraceIdDto
import de.quati.ogen.gen.model.LocaleDto
import de.quati.ogen.gen.model.TenantIdDto
import de.quati.ogen.gen.server.DebugApi
import org.springframework.http.codec.multipart.FilePart
import org.springframework.stereotype.Service

@Service
class DebugController : DebugApi {
    override suspend fun debugInfo(
        op: DebugApi.DebugInfoContext,
        debugSession: String?,
    ) = op.createResponse200 {
        addInputHeader(debugSession)
    }

    override suspend fun debugParameterNames(
        op: DebugApi.DebugParameterNamesContext,
        filterField: String,
        scopeProjectId: String?,
    ) = op.createResponse200 {
        addInputHeader(filterField, scopeProjectId)
    }

    override suspend fun debugNullableParameters(
        op: DebugApi.DebugNullableParametersContext,
        id: DebugTraceIdDto,
        traceId: DebugTraceIdDto?,
        note: String?,
    ) = op.createResponse200 {
        addInputHeader(id, traceId, note)
    }

    override suspend fun debugStringParameters(
        op: DebugApi.DebugStringParametersContext,
        label: DebugLabelDto,
        tags: List<String>,
    ) = op.createResponse200 {
        addInputHeader(label, tags.joinToString(","))
    }

    override suspend fun debugArrayParameters(
        op: DebugApi.DebugArrayParametersContext,
        ids: List<TenantIdDto>,
        tenants: List<TenantIdDto>?,
        locales: List<LocaleDto>?,
        levels: List<DebugArrayParametersParamLevelsItemDto>?,
        numbers: List<Int?>?,
        labels: DebugLabelsDto?,
        xLabels: List<DebugLabelDto>?,
    ) = op.createResponse200 {
        addInputHeader(
            ids.map { it.value }, tenants?.map { it.value }, locales?.map { it.name }, levels?.map { it.name },
            numbers, labels?.value?.map { it.value }, xLabels?.map { it.value },
        )
    }

    override suspend fun debugArrayStyles(
        op: DebugApi.DebugArrayStylesContext,
        dotted: List<String>,
        pipes: List<String>,
        spaces: List<String>,
    ) = op.createResponse200 {
        addInputHeader(dotted, pipes, spaces)
    }

    override suspend fun debugOptionalBinaryBody(
        op: DebugApi.DebugOptionalBinaryBodyContext,
        body: ByteArray?,
    ) = op.createResponse200 {
        addInputHeader(body?.size)
    }

    override suspend fun debugTextBody(
        op: DebugApi.DebugTextBodyContext,
        body: String?,
    ) = op.createResponse200 {
        addInputHeader(body)
    }

    override suspend fun debugJsonStringBody(
        op: DebugApi.DebugJsonStringBodyContext,
        debugLabelDto: DebugLabelDto,
    ) = op.createResponse200 {
        addInputHeader(debugLabelDto.value)
    }

    override suspend fun debugJsonInlineStringBody(
        op: DebugApi.DebugJsonInlineStringBodyContext,
        string: String?,
    ) = op.createResponse200 {
        addInputHeader(string)
    }

    override suspend fun debugOptionalJsonBody(
        op: DebugApi.DebugOptionalJsonBodyContext,
        debugNoteDto: DebugNoteDto?,
    ) = op.createResponse200 {
        addInputHeader(debugNoteDto?.text)
    }

    override suspend fun debugJsonCharsetBody(
        op: DebugApi.DebugJsonCharsetBodyContext,
        debugNoteDto: DebugNoteDto,
    ) = op.createResponse200 {
        addInputHeader(debugNoteDto.text)
    }

    override suspend fun debugOptionalMultipartBody(
        op: DebugApi.DebugOptionalMultipartBodyContext,
        is1: String?,
        `file`: FilePart?,
        note: String?,
        in1: String?,
        attachments: MutableList<FilePart>?,
    ) = op.createResponse200 {
        addInputHeader(file?.filename(), note, in1, attachments.orEmpty().joinToString(",") { it.filename() }, is1)
    }
}
