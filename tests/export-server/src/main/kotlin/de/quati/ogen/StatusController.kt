package de.quati.ogen

import de.quati.ogen.exportserver.gen.model.StatusDto
import de.quati.ogen.exportserver.gen.server.StatusApi
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service

@Service
class StatusController : StatusApi {
    override suspend fun getStatus() = ResponseEntity.ok(StatusDto(state = StatusDto.StateDto.UP))
}
