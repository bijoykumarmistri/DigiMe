package com.bijoy.digime.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "persona_facts")
data class PersonaFactEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val factKey: String,
    val factValue: String,
    val priority: Int = 0,
    val isEnabled: Boolean = true,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
