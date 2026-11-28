package party.maigo.music.core.data.server

import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerType

/** Fails with [IllegalArgumentException] when the stored type is unknown. */
internal fun ServerEntity.toDomain(): Server = Server(
    id = id,
    name = name,
    type = ServerType.valueOf(type),
    serverType = serverType,
    serverVersion = serverVersion,
    apiVersion = apiVersion,
    openSubsonic = openSubsonic
)

internal fun Server.toEntity(createdAt: Long): ServerEntity = ServerEntity(
    id = id,
    type = type.name,
    name = name,
    serverType = serverType,
    serverVersion = serverVersion,
    apiVersion = apiVersion,
    openSubsonic = openSubsonic,
    createdAt = createdAt
)
