package com.example.data.model
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
@Keep @IgnoreExtraProperties
data class ManagedVideoUpload(@DocumentId val id:String="",val authorId:String="",val state:String="",val createdAt:Timestamp?=null,val mediaKinds:List<String> = emptyList(),val cancelledAt:Timestamp?=null)
