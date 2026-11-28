package party.maigo.music.core.model

/**
 * Secret connection details. Every field is masked in [toString] so they cannot leak into logs.
 */
class ServerCredentials(val baseUrl: String, val username: String, val password: String) {
    override fun equals(other: Any?): Boolean = other is ServerCredentials &&
        baseUrl == other.baseUrl &&
        username == other.username &&
        password == other.password

    override fun hashCode(): Int {
        var result = baseUrl.hashCode()
        result = 31 * result + username.hashCode()
        result = 31 * result + password.hashCode()
        return result
    }

    override fun toString(): String = "ServerCredentials(baseUrl=***, username=***, password=***)"
}
