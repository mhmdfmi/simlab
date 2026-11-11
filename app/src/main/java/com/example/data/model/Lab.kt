package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class Lab(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val capacity: Int = 36,
    val location: String = "Gedung TKJ Lt. 2",
    val isActive: Boolean = true,
    val picName: String = "",
    val picUserId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
