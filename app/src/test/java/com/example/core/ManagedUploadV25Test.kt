package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagedUploadV25Test {
    @Test fun cancellationCannotEraseAnAlreadyPublishedPost() {
        val t=1_000_000L
        assertEquals(ManagedResetPlan.CLEAR,ManagedUploadPolicy.resetPlan(false,null,null,t))
        assertEquals(ManagedResetPlan.LOCK_CANCEL,ManagedUploadPolicy.resetPlan(true,"draft",null,t))
        assertEquals(ManagedResetPlan.KEEP_PUBLISHED,ManagedUploadPolicy.resetPlan(true,"active",null,t))
        assertEquals(ManagedResetPlan.REMOVE,ManagedUploadPolicy.resetPlan(true,"deleting",null,t))
        assertEquals(ManagedResetPlan.INVALID,ManagedUploadPolicy.resetPlan(true,"unknown",null,t))
    }
    @Test fun cancelledDraftWaitsForGraceAndRejectsClockSkew() {
        val t=1_000_000L
        assertEquals(ManagedResetPlan.WAIT,ManagedUploadPolicy.resetPlan(true,"cancelling",null,t))
        assertEquals(ManagedResetPlan.WAIT,ManagedUploadPolicy.resetPlan(true,"cancelling",t,t-1))
        assertEquals(ManagedResetPlan.WAIT,ManagedUploadPolicy.resetPlan(true,"cancelling",t,t+179_999))
        assertEquals(ManagedResetPlan.REMOVE,ManagedUploadPolicy.resetPlan(true,"cancelling",t,t+180_000))
    }
    @Test fun pendingDraftRequiresOriginalPreparedMedia() {
        assertTrue(ManagedUploadPolicy.canRetryWithPreparedBytes("",false))
        assertTrue(ManagedUploadPolicy.canRetryWithPreparedBytes("draft",true))
        assertFalse(ManagedUploadPolicy.canRetryWithPreparedBytes("draft",false))
    }
}
