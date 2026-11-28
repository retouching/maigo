package party.maigo.music.core.data.server

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import party.maigo.music.core.model.ServerCredentials

/** Wire form of [ServerCredentials] kept in the `SecretStore`. Never logged. */
@Serializable
internal class StoredCredentials(val baseUrl: String, val username: String, val password: String) {
    fun toCredentials(): ServerCredentials = ServerCredentials(baseUrl, username, password)

    fun encode(): ByteArray = Json.encodeToString(serializer(), this).toByteArray(Charsets.UTF_8)

    override fun toString(): String = "StoredCredentials(***)"

    companion object {
        fun from(credentials: ServerCredentials) =
            StoredCredentials(credentials.baseUrl, credentials.username, credentials.password)

        fun decode(bytes: ByteArray): StoredCredentials =
            Json.decodeFromString(serializer(), bytes.toString(Charsets.UTF_8))
    }
}
