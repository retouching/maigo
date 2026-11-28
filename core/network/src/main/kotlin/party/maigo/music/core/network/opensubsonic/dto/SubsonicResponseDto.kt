package party.maigo.music.core.network.opensubsonic.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class SubsonicEnvelopeDto(@SerialName("subsonic-response") val response: SubsonicResponseDto)

@Serializable
internal data class SubsonicResponseDto(
    val status: String,
    val version: String? = null,
    val type: String? = null,
    val serverVersion: String? = null,
    val openSubsonic: Boolean = false,
    val error: SubsonicErrorDto? = null
)

@Serializable
internal data class SubsonicErrorDto(val code: Int, val message: String? = null)
