package party.maigo.music.core.network.opensubsonic

import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject

/**
 * Subsonic token authentication: `t = md5(password + salt)`, with a fresh random salt per request.
 */
class SubsonicAuth @Inject constructor() {
    private val random = SecureRandom()

    /** Token and salt to send as `t` and `s`. The password itself is never sent. */
    class Token(val token: String, val salt: String) {
        override fun toString(): String = "Token(***)"
    }

    fun newToken(password: String): Token {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes).toHex()
        return Token(token = token(password, salt), salt = salt)
    }

    fun token(password: String, salt: String): String =
        MessageDigest.getInstance("MD5").digest((password + salt).toByteArray(Charsets.UTF_8)).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private companion object {
        const val SALT_BYTES = 12
    }
}
