package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.example.data.model.generateFriendCode
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import java.util.Locale
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun getAppFirestore(context: Context): FirebaseFirestore {
    val dbId = try {
        context.getString(R.string.firestore_database_id)
    } catch (_: Exception) {
        "(default)"
    }
    return if (dbId.isBlank() || dbId == "(default)") {
        FirebaseFirestore.getInstance()
    } else {
        FirebaseFirestore.getInstance(dbId)
    }
}

fun friendlyAuthError(error: Throwable): String {
    if (error is FirebaseNetworkException) {
        return "Network error. Please check your internet connection and try again."
    }
    if (error is FirebaseTooManyRequestsException) {
        return "Too many attempts. Please wait a moment and try again."
    }
    if (error is FirebaseAuthUserCollisionException) {
        return "An account already exists with this email. Try signing in instead."
    }
    if (error is FirebaseAuthWeakPasswordException) {
        return "Password is too weak. Please use at least 6 characters."
    }
    if (error is FirebaseAuthInvalidUserException) {
        return when (error.errorCode) {
            "ERROR_USER_DISABLED" -> "This account has been disabled. Please contact support."
            else -> "No account found with this email address."
        }
    }
    if (error is FirebaseAuthInvalidCredentialsException) {
        return when (error.errorCode) {
            "ERROR_INVALID_EMAIL" -> "Please enter a valid email address."
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" -> "Incorrect email or password. Please try again."
            else -> "Invalid email or password. Please check your details."
        }
    }
    if (error is FirebaseAuthException) {
        return when (error.errorCode) {
            "ERROR_EMAIL_ALREADY_IN_USE" -> "An account already exists with this email. Try signing in instead."
            "ERROR_OPERATION_NOT_ALLOWED" -> "Email/Password sign-in is not enabled yet in Firebase Console."
            "ERROR_INVALID_EMAIL" -> "Please enter a valid email address."
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" -> "Incorrect email or password. Please try again."
            "ERROR_USER_NOT_FOUND" -> "No account found with this email address."
            "ERROR_USER_DISABLED" -> "This account has been disabled. Please contact support."
            "ERROR_WEAK_PASSWORD" -> "Password must be at least 6 characters."
            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Please wait a moment and try again."
            "ERROR_MISSING_EMAIL" -> "Please enter your email address."
            else -> error.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Authentication failed (${error.errorCode}). Please try again."
        }
    }
    return error.localizedMessage ?: "Something went wrong. Please try again."
}

suspend fun signInWithEmail(
    email: String,
    password: String
): Result<Unit> = try {
    Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await()
    Result.success(Unit)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w("Auth", "Email sign-in failed: ${e.message}", e)
    Result.failure(Exception(friendlyAuthError(e)))
}

fun sendPasswordResetEmail(
    rawEmail: String,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit,
    onComplete: () -> Unit = {}
) {
    val normalizedEmail = rawEmail.trim().lowercase(Locale.ROOT)
    if (normalizedEmail.isEmpty()) {
        onError("Please enter your email address.")
        onComplete()
        return
    }
    FirebaseAuth.getInstance()
        .sendPasswordResetEmail(normalizedEmail)
        .addOnSuccessListener {
            Log.i("Auth", "Password reset email request succeeded for $normalizedEmail")
            onSuccess(normalizedEmail)
        }
        .addOnFailureListener { exception ->
            Log.w("Auth", "Password reset failed for $normalizedEmail: ${exception.message}", exception)
            onError(friendlyAuthError(exception))
        }
        .addOnCompleteListener { task ->
            if (!task.isSuccessful && task.exception != null) {
                Log.w("Auth", "Password reset task failed: ${task.exception?.javaClass?.simpleName}: ${task.exception?.message}")
            }
            onComplete()
        }
}

suspend fun signUpWithEmail(
    context: Context,
    fullName: String,
    username: String,
    email: String,
    password: String,
    referralCode: String = ""
): Result<Unit> {
    val cleanName = fullName.trim().take(80)
    val cleanUser = username.trim().lowercase().replace(Regex("[^a-z0-9._]"), "").take(40)
    val cleanEmail = email.trim().take(160)

    return try {
        val result = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
        val user = result.user ?: return Result.failure(Exception("Account created but session unavailable. Please sign in."))
        val uid = user.uid

        // Best-effort update of Firebase Auth display name
        try {
            user.updateProfile(
                UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()
            ).await()
        } catch (e: Exception) {
            Log.w("Auth", "Display name update skipped: ${e.message}")
        }

        val db = getAppFirestore(context)
        val friendCode = generateFriendCode()
        val cleanReferralCode = referralCode.trim().uppercase(Locale.ROOT).take(24)
        val referrerUid = if (cleanReferralCode.isNotBlank()) {
            try {
                val match = db.collection("directory")
                    .whereEqualTo("friendCode", cleanReferralCode)
                    .limit(1)
                    .get()
                    .await()
                    .documents
                    .firstOrNull()
                match?.getString("userId")?.takeIf { it.isNotBlank() && it != uid }
            } catch (lookupError: Exception) {
                Log.w("Auth", "Referral lookup skipped: ${lookupError.message}")
                null
            }
        } else null

        // Fields strictly compatible with current firestore.rules; referral fields are added only for a valid inviter.

        val userMap = hashMapOf<String, Any>(
            "userId" to uid,
            "fullName" to cleanName,
            "username" to cleanUser,
            "email" to cleanEmail,
            "gender" to "Girl",
            "friendCode" to friendCode,
            "photoUrl" to "",
            "bio" to "",
            "maritalStatus" to "Single",
            "location" to "",
            "dateOfBirth" to "",
            "privateProfile" to false,
            "notificationsEnabled" to true,
            "showOnline" to true,
            "showLastSeen" to true,
            "showReadReceipts" to true,
            "aiInitialized" to true,
            "profileCompleted" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        val dirMap = hashMapOf<String, Any>(
            "userId" to uid,
            "fullName" to cleanName,
            "username" to cleanUser,
            "usernameLower" to cleanUser.lowercase(),
            "fullNameLower" to cleanName.lowercase(),
            "gender" to "Girl",
            "friendCode" to friendCode,
            "photoUrl" to "",
            "bio" to "",
            "maritalStatus" to "Single",
            "location" to "",
            "online" to true,
            "privateProfile" to false,
            "postsCount" to 0L,
            "friendsCount" to 0L,
            "lastSeenAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        referrerUid?.let { inviterUid ->
            userMap["referredByUid"] = inviterUid
            userMap["referredByCode"] = cleanReferralCode
        }

        val batch = db.batch()
        batch.set(db.collection("users").document(uid), userMap)
        batch.set(db.collection("directory").document(uid), dirMap)
        referrerUid?.let { inviterUid ->
            batch.set(
                db.collection("referrals").document(uid),
                mapOf(
                    "referrerUid" to inviterUid,
                    "refereeUid" to uid,
                    "referralCode" to cleanReferralCode,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()

        // Initialize AI companions Sanvi & Jordan welcome chats (best-effort)
        try {
            val socialRepo = SocialRepository(db)
            socialRepo.initializeAiCompanions(uid, cleanName)
        } catch (e: Exception) {
            Log.w("Auth", "AI companion welcome init deferred: ${e.message}")
        }

        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Auth", "Email sign-up failed: ${e.message}", e)
        Result.failure(Exception(friendlyAuthError(e)))
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    // Single credential option per request for reliable API 36 bottom-sheet handling.
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {},
    scope: CoroutineScope
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to open sign-in without an active window.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Sign-in configuration missing (default_web_client_id).")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign-in failed. Please try again.")
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onComplete()
            }
        }
    }
}
