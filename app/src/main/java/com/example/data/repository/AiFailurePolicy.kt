package com.example.data.repository

/** Safe, bounded diagnostic labels. Never display raw provider errors, requests or tokens. */
internal enum class AiFailureKind(val code: String, val userMessage: String) {
    APP_CHECK("AI-ATTEST", "AI could not verify this app. Please check your internet and try again."),
    API_KEY("AI-KEY", "AI service key configuration was rejected. The app owner needs to fix it."),
    SERVICE("AI-SERVICE", "AI service setup was rejected. The app owner needs to check Firebase."),
    BILLING("AI-PLAN", "This AI request requires unavailable service access. No paid mode will be used."),
    QUOTA("AI-LIMIT", "Free AI limit reached. Try again later."),
    TIMEOUT("AI-TIMEOUT", "AI response timed out. Please try again."),
    MODEL("AI-MODEL", "The AI model is temporarily unavailable. Please try again."),
    PERMISSION("AI-AUTH", "AI service denied access. Please retry after app verification."),
    OTHER("AI-REPLY", "AI reply unavailable. Please try again shortly.");

    val canRefreshAuth: Boolean get() = this == APP_CHECK || this == PERMISSION
    val display: String get() = "$userMessage ($code)"
}
internal object AiFailurePolicy {
    private fun detail(error: Throwable): String =
        generateSequence(error) { it.cause?.takeUnless { cause -> cause === it } }
            .take(5).joinToString(" ") { it.message.orEmpty().take(2000) }.lowercase()

    fun requiresLimitedUse(error: Throwable): Boolean =
        detail(error).let { "replay protection" in it || "limited-use" in it || "limited use token" in it || "reused token" in it }

    fun classify(error: Throwable): AiFailureKind {
        val detail = detail(error)
        return when {
            "api_key" in detail || "api key" in detail -> AiFailureKind.API_KEY
            "billing" in detail || "paid tier" in detail -> AiFailureKind.BILLING
            "service_disabled" in detail || "service agent" in detail || "service account" in detail -> AiFailureKind.SERVICE
            "app check" in detail || "appcheck" in detail || "recaptcha" in detail || "attestation" in detail || "replay protection" in detail || "has been deactivated" in detail -> AiFailureKind.APP_CHECK
            "quota" in detail || Regex("\\b429\\b").containsMatchIn(detail) || "rate limit" in detail -> AiFailureKind.QUOTA
            "timed out" in detail || "deadline exceeded" in detail || "timeout" in detail -> AiFailureKind.TIMEOUT
            Regex("\\b(?:401|403)\\b").containsMatchIn(detail) || "permission_denied" in detail || "permission denied" in detail || "unauthenticated" in detail -> AiFailureKind.PERMISSION
            "model" in detail && ("not found" in detail || "unavailable" in detail || "not supported" in detail) -> AiFailureKind.MODEL
            else -> AiFailureKind.OTHER
        }
    }
}
internal class AiVerificationException(cause: Throwable? = null) : IllegalStateException("App Check attestation failed", cause)
