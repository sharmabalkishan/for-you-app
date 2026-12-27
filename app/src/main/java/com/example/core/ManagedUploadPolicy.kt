package com.example.core

/** Cancellation is a separate irreversible marker transition, never a best-effort delete of a live draft. */
enum class ManagedResetResult { CLEARED, ALREADY_PUBLISHED, CLEANUP_PENDING }
enum class ManagedResetPlan { CLEAR, KEEP_PUBLISHED, LOCK_CANCEL, WAIT, REMOVE, INVALID }

object ManagedUploadPolicy {
    const val CLEANUP_GRACE_MS = 180_000L
    fun resetPlan(exists:Boolean,state:String?,cancelledAtMillis:Long?,nowMillis:Long):ManagedResetPlan = when {
        !exists -> ManagedResetPlan.CLEAR
        state=="active" -> ManagedResetPlan.KEEP_PUBLISHED
        state=="draft" -> ManagedResetPlan.LOCK_CANCEL
        state=="deleting" -> ManagedResetPlan.REMOVE
        state=="cancelling" -> if(cancelledAtMillis!=null && nowMillis>=cancelledAtMillis &&
            nowMillis-cancelledAtMillis>=CLEANUP_GRACE_MS) ManagedResetPlan.REMOVE else ManagedResetPlan.WAIT
        else -> ManagedResetPlan.INVALID
    }
    /** After process recreation the prepared bytes may be gone. Check the stable marker before
     * rendering again; a still-pending draft requires explicit reset, not silent new media. */
    fun canRetryWithPreparedBytes(uploadId:String,preparedFilesPresent:Boolean):Boolean =
        uploadId.isBlank()||preparedFilesPresent
}
