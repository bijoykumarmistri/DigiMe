package com.bijoy.digime.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.bijoy.digime.data.local.dao.AppRuleDao
import com.bijoy.digime.data.local.dao.ChatMessageDao
import com.bijoy.digime.data.local.dao.ContactOverrideDao
import com.bijoy.digime.data.local.dao.ContactRuleDao
import com.bijoy.digime.data.local.dao.ConversationMemoryDao
import com.bijoy.digime.data.local.dao.PersonaFactDao
import com.bijoy.digime.data.local.dao.ReplyLogDao
import com.bijoy.digime.data.local.entity.AppRuleEntity
import com.bijoy.digime.data.local.entity.ChatMessageEntity
import com.bijoy.digime.data.local.entity.ContactOverrideEntity
import com.bijoy.digime.data.local.entity.ContactRuleEntity
import com.bijoy.digime.data.local.entity.ConversationMemoryEntity
import com.bijoy.digime.data.local.entity.PersonaFactEntity
import com.bijoy.digime.data.local.entity.ReplyLogEntity

@Database(
    entities = [
        ChatMessageEntity::class,
        ReplyLogEntity::class,
        ContactRuleEntity::class,
        PersonaFactEntity::class,
        ContactOverrideEntity::class,
        ConversationMemoryEntity::class,
        AppRuleEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun replyLogDao(): ReplyLogDao
    abstract fun contactRuleDao(): ContactRuleDao
    abstract fun personaFactDao(): PersonaFactDao
    abstract fun contactOverrideDao(): ContactOverrideDao
    abstract fun conversationMemoryDao(): ConversationMemoryDao
    abstract fun appRuleDao(): AppRuleDao

    companion object {
        private const val DATABASE_NAME = "digime_app.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
