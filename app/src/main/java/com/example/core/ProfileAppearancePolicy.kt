package com.example.core

/** Device-local, per-account profile palette. No server profile fields are changed. */
enum class ProfileAppearancePolicy(
    val title: String,
    val background: Long,
    val ink: Long,
    val accent: Long,
    val tint: Long
) {
    ROSE("Rose", 0xFFFFFCF9, 0xFF2C2030, 0xFF873B58, 0xFFF6E8EC),
    OCEAN("Ocean", 0xFFF3FAFC, 0xFF183746, 0xFF1D6174, 0xFFDCEFF3),
    LAVENDER("Lavender", 0xFFF9F6FF, 0xFF302143, 0xFF68448F, 0xFFEAE1F7);

    companion object {
        fun fromStored(raw: String?): ProfileAppearancePolicy = entries.firstOrNull { it.name == raw } ?: ROSE
    }
}
