package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
  entities = [
    ResidentEntity::class,
    VoiceProfileEntity::class,
    PhraseTriggerEntity::class,
    AudioClipEntity::class,
    SmsCodeRuleEntity::class,
    ConnectedDeviceEntity::class,
    PendingDeviceMessageEntity::class,
    CallRecordEntity::class,
    VisitorMessageEntity::class,
    ReminderEntity::class,
    AutomationRuleEntity::class,
    EventLogEntity::class,
    VisitEpisodeEntity::class,
    ConversationTurnEntity::class,
    InternalNotificationEntity::class
  ],
  version = 3,
  exportSchema = false
)
@TypeConverters(LibiamaTypeConverters::class)
abstract class LibiamaDatabase : RoomDatabase() {
  abstract fun residentDao(): ResidentDao
  abstract fun voiceProfileDao(): VoiceProfileDao
  abstract fun phraseTriggerDao(): PhraseTriggerDao
  abstract fun audioClipDao(): AudioClipDao
  abstract fun smsCodeRuleDao(): SmsCodeRuleDao
  abstract fun connectedDeviceDao(): ConnectedDeviceDao
  abstract fun pendingDeviceMessageDao(): PendingDeviceMessageDao
  abstract fun callRecordDao(): CallRecordDao
  abstract fun visitorMessageDao(): VisitorMessageDao
  abstract fun reminderDao(): ReminderDao
  abstract fun automationRuleDao(): AutomationRuleDao
  abstract fun eventLogDao(): EventLogDao
  abstract fun visitEpisodeDao(): VisitEpisodeDao
  abstract fun conversationTurnDao(): ConversationTurnDao
  abstract fun internalNotificationDao(): InternalNotificationDao

  companion object {
    @Volatile private var INSTANCE: LibiamaDatabase? = null

    fun getInstance(context: Context): LibiamaDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          LibiamaDatabase::class.java,
          "libiama_production.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
      }
    }
  }
}
