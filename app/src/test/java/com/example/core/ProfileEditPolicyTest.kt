package com.example.core

import com.example.data.repository.ProfileEdit
import com.example.data.repository.ProfileEditPolicy
import org.junit.Assert.*
import org.junit.Test

class ProfileEditPolicyTest {
    private val legacy = ProfileEdit("Alice", "OldHandle", "Girl", "", "Single", "", "",
        "https://example.com/avatar.jpg", emptyList(), "", "")

    @Test fun photoOnlyDoesNotClaimHandleOrIntroduceFields() {
        val patch = ProfileEditPolicy.patch(legacy, legacy.copy(photo="data:image/jpeg;base64,AA=="))
        assertEquals(setOf("photoUrl"), patch.common.keys)
        assertTrue(patch.userOnly.isEmpty())
        assertTrue(patch.directoryOnly.isEmpty())
        assertNull(patch.requestedHandle)
    }

    @Test fun unchangedProfileMakesNoWrites() {
        assertTrue(ProfileEditPolicy.patch(legacy, legacy).isEmpty)
    }

    @Test fun renameRetainsClaimAndDirectoryIndex() {
        val patch = ProfileEditPolicy.patch(legacy, legacy.copy(handle="new.name"))
        assertEquals("new.name", patch.requestedHandle)
        assertEquals("new.name", patch.common["username"])
        assertEquals("new.name", patch.directoryOnly["usernameLower"])
    }

    @Test fun privatePhoneAndBirthDateNeverEnterDirectory() {
        val patch = ProfileEditPolicy.patch(legacy, legacy.copy(whatsapp="+91 9876543210", dob="2002-01-01"))
        assertTrue(patch.common.isEmpty())
        assertTrue(patch.directoryOnly.isEmpty())
        assertEquals("919876543210", patch.userOnly["whatsappPhone"])
        assertEquals("2002-01-01", patch.userOnly["dateOfBirth"])
    }

    @Test fun invalidLegacyHandleDoesNotBlockPhotoChange() {
        val original = legacy.copy(handle="old handle!")
        val patch = ProfileEditPolicy.patch(original, original.copy(photo="data:image/jpeg;base64,AA=="))
        assertNull(patch.requestedHandle)
        assertEquals(setOf("photoUrl"), patch.common.keys)
    }

    @Test fun oversizedNewPhotoRejectedInsteadOfTruncated() {
        val result = runCatching { ProfileEditPolicy.patch(legacy, legacy.copy(photo="x".repeat(350_001))) }
        assertTrue(result.isFailure)
    }

    @Test fun sameLegacyLinkAndPhoneNotRevalidatedOnPhotoChange() {
        val original=legacy.copy(links=listOf("http://legacy.example"),whatsapp="legacy")
        val patch=ProfileEditPolicy.patch(original,original.copy(photo=""))
        assertEquals(mapOf("photoUrl" to ""),patch.common)
        assertTrue(patch.userOnly.isEmpty())
    }
}
