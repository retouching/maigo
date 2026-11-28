package party.maigo.music.core.common

/**
 * Strips credential query parameters (`u`, `p`, `t`, `s` and their long names) and `Authorization` or
 * `Cookie` headers from log lines before emission, plus any literal secret given by the provider.
 *
 * The production provider is empty: safety also rests on call sites never logging a message that can echo
 * a host, a username or a password (they log exception class names only).
 */
class SecretRedactor(private val literalSecretsProvider: () -> Collection<String> = { emptyList() }) {
    fun redact(input: String): String {
        var result = QUERY_SECRET_REGEX.replace(input, "$1$REDACTED")
        result = AUTH_HEADER_REGEX.replace(result, "$1$REDACTED")
        for (secret in literalSecretsProvider()) {
            if (secret.isNotEmpty()) {
                result = result.replace(secret, REDACTED)
            }
        }
        return result
    }

    private companion object {
        const val REDACTED = "[REDACTED]"
        val QUERY_SECRET_REGEX =
            Regex(
                """([?&](?:u|p|t|s|username|password|token|salt|apiKey)=)[^&\s]+""",
                RegexOption.IGNORE_CASE
            )
        val AUTH_HEADER_REGEX =
            Regex(
                """((?:Authorization|Cookie)\s*:\s*)[^\r\n]+""",
                RegexOption.IGNORE_CASE
            )
    }
}
