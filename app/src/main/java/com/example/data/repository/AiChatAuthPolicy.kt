package com.example.data.repository

internal class AiChatAttestationException(cause: Throwable) : IllegalStateException("App Check token unavailable", cause)

internal object AiChatAuthPolicy {
    private val authCode = Regex("\\b(?:401|403)\\b")
    private val quotaCode = Regex("\\b429\\b")
    private fun reasons(error: Throwable): String =
        generateSequence(error) { it.cause }.take(6).joinToString(" ") { it.message.orEmpty() }.lowercase()

    fun isRateLimited(error: Throwable): Boolean {
        val text = reasons(error)
        return quotaCode.containsMatchIn(text) || "quota" in text || "too many requests" in text ||
            "too many attempts" in text || "rate limit" in text || "resource_exhausted" in text
    }

    fun isAuthenticationFailure(error: Throwable): Boolean {
        val text = reasons(error)
        return authCode.containsMatchIn(text) || "app check" in text || "appcheck" in text ||
            "permission_denied" in text || "permission denied" in text || "unauthenticated" in text
    }

    fun category(error: Throwable): String = when {
        isRateLimited(error) -> "AI-429"
        error is AiChatAttestationException -> "AC-TOKEN"
        isAuthenticationFailure(error) -> "AI-403"
        else -> "AI-OTHER"
    }
}
