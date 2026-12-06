package com.bijoy.digime.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bijoy.digime.data.local.entity.ContactOverrideEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactOverrideDao {

    @Query("SELECT * FROM contact_overrides ORDER BY displayName ASC, contactIdentifier ASC")
    fun observeAll(): Flow<List<ContactOverrideEntity>>

    @Query("SELECT * FROM contact_overrides")
    suspend fun getAll(): List<ContactOverrideEntity>

    @Query(
        "SELECT * FROM contact_overrides " +
            "WHERE LOWER(contactIdentifier) = LOWER(:query) " +
            "OR LOWER(displayName) = LOWER(:query) LIMIT 1"
    )
    suspend fun findExact(query: String): ContactOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(override: ContactOverrideEntity): Long

    @Delete
    suspend fun delete(override: ContactOverrideEntity)
}
