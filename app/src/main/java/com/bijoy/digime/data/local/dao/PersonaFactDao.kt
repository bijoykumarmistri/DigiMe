package com.bijoy.digime.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bijoy.digime.data.local.entity.PersonaFactEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonaFactDao {

    @Query("SELECT * FROM persona_facts ORDER BY priority DESC, updatedAtMillis DESC")
    fun observeAllFacts(): Flow<List<PersonaFactEntity>>

    @Query("SELECT * FROM persona_facts WHERE isEnabled = 1 ORDER BY priority DESC")
    suspend fun getEnabledFacts(): List<PersonaFactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(fact: PersonaFactEntity): Long

    @Delete
    suspend fun delete(fact: PersonaFactEntity)
}
