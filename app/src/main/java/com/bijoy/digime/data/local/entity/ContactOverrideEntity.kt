package com.bijoy.digime.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "contact_overrides",
    indices = [Index(value = ["contactIdentifier"], unique = true)]
)
data class ContactOverrideEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val contactIdentifier: String,
    val displayName: String,
    val relationship: String = "",
    val toneOverride: String = "",
    val customInstruction: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)
