package com.bijoy.digime.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bijoy.digime.domain.model.ContactListType

@Entity(
    tableName = "contact_rules",
    indices = [Index(value = ["contactKey", "listType"], unique = true)]
)
data class ContactRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val contactKey: String,
    val displayName: String,
    val listType: String = ContactListType.BLACKLIST.name,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
