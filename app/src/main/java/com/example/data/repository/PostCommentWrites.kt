package com.example.data.repository

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** Shared atomic persistence only; retains existing comment generation and contents. */
internal object PostCommentWrites {
    suspend fun create(db: FirebaseFirestore, post: DocumentReference, comment: DocumentReference, data: Map<String, Any>) {
        db.batch()
            .set(comment, data)
            .update(post, mapOf("commentsCount" to FieldValue.increment(1L),
                "commentMutationId" to comment.id, "updatedAt" to FieldValue.serverTimestamp()))
            .commit().await()
    }
}
