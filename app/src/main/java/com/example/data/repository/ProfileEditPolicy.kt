package com.example.data.repository

import com.example.core.ProfileLinks

/** Snapshot of an editable profile as shown to the owner, not a full user document. */
data class ProfileEdit(
    val name: String, val handle: String, val gender: String, val bio: String,
    val marital: String, val location: String, val dob: String, val photo: String,
    val links: List<String>, val whatsapp: String, val category: String
)

internal data class ProfileEditPatch(
    val common: Map<String, Any>,
    val userOnly: Map<String, Any>,
    val directoryOnly: Map<String, Any>,
    val requestedHandle: String?
) {
    val isEmpty get() = common.isEmpty() && userOnly.isEmpty() && directoryOnly.isEmpty()
}

/**
 * Only send fields the owner actually edited. This avoids adding newly introduced optional fields
 * on older profiles, and allows editing a photo without claiming or revalidating a legacy handle.
 */
internal object ProfileEditPolicy {
    fun patch(original: ProfileEdit, edited: ProfileEdit): ProfileEditPatch {
        val common = linkedMapOf<String, Any>()
        val userOnly = linkedMapOf<String, Any>()
        val directoryOnly = linkedMapOf<String, Any>()
        val oldHandle = original.handle
        val newHandle = ProfileLinks.handle(edited.handle)
        val rename = edited.handle != oldHandle && newHandle != oldHandle
        if (rename) {
            require(ProfileLinks.validHandle(newHandle)) { "Username: 2–40 letters, numbers, dots or underscores." }
            common["username"] = newHandle
            directoryOnly["usernameLower"] = newHandle
        }
        if (edited.name != original.name) {
            val name = edited.name.trim()
            require(name.length in 1..80) { "Enter a name, max 80 characters." }
            common["fullName"] = name
            directoryOnly["fullNameLower"] = name.lowercase()
        }
        if (edited.gender != original.gender) {
            require(edited.gender in listOf("Boy", "Girl")) { "Choose a gender." }
            common["gender"] = edited.gender
        }
        if (edited.bio != original.bio) common["bio"] = edited.bio.trim().take(300)
        if (edited.marital != original.marital) common["maritalStatus"] = edited.marital.trim().take(40).ifBlank { "Single" }
        if (edited.location != original.location) common["location"] = edited.location.trim().take(100)
        if (edited.dob != original.dob) userOnly["dateOfBirth"] = edited.dob.trim().take(30)
        if (edited.photo != original.photo) {
            require(edited.photo.length <= 350_000) { "Photo is too large. Choose another image." }
            common["photoUrl"] = edited.photo
        }
        if (edited.links != original.links) {
            val links = edited.links.map { ProfileLinks.safeLink(it) ?: error("Use valid https:// links.") }
            require(links.size <= 3) { "Add at most 3 website links." }
            common["links"] = links
        }
        if (edited.whatsapp != original.whatsapp) {
            val phone = ProfileLinks.phone(edited.whatsapp) ?: error("Enter WhatsApp number with country code, or https://wa.me/ link.")
            userOnly["whatsappPhone"] = phone
        }
        if (edited.category != original.category) common["category"] = edited.category.trim().take(60)
        return ProfileEditPatch(common, userOnly, directoryOnly, newHandle.takeIf { rename })
    }
}
