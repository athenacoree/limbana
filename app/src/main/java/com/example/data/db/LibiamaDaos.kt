package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.AudioSituation
import com.example.data.model.DeliveryState
import kotlinx.coroutines.flow.Flow

@Dao
interface ResidentDao {
  @Query("SELECT * FROM residents ORDER BY name ASC")
  fun observeAll(): Flow<List<ResidentEntity>>

  @Query("SELECT * FROM residents ORDER BY name ASC")
  suspend fun getAllOnce(): List<ResidentEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(resident: ResidentEntity): Long

  @Update
  suspend fun update(resident: ResidentEntity)

  @Query("DELETE FROM residents WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface VoiceProfileDao {
  @Query("SELECT * FROM voice_profiles ORDER BY createdAtMillis DESC")
  fun observeAll(): Flow<List<VoiceProfileEntity>>

  @Query("SELECT * FROM voice_profiles")
  suspend fun getAllOnce(): List<VoiceProfileEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(profile: VoiceProfileEntity): Long

  @Query("DELETE FROM voice_profiles WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface PhraseTriggerDao {
  @Query("SELECT * FROM phrase_triggers ORDER BY id DESC")
  fun observeAll(): Flow<List<PhraseTriggerEntity>>

  @Query("SELECT * FROM phrase_triggers WHERE isEnabled = 1")
  suspend fun getEnabledOnce(): List<PhraseTriggerEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(trigger: PhraseTriggerEntity): Long

  @Update
  suspend fun update(trigger: PhraseTriggerEntity)

  @Query("DELETE FROM phrase_triggers WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface AudioClipDao {
  @Query("SELECT * FROM audio_clips ORDER BY createdAtMillis DESC")
  fun observeAll(): Flow<List<AudioClipEntity>>

  @Query("SELECT * FROM audio_clips WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): AudioClipEntity?

  @Query("SELECT * FROM audio_clips WHERE situation = :situation ORDER BY priorityOrder ASC, createdAtMillis DESC")
  suspend fun getBySituation(situation: AudioSituation): List<AudioClipEntity>

  @Query("SELECT * FROM audio_clips WHERE isFallback = 1 AND isHumanRecording = 1 LIMIT 1")
  suspend fun getHumanFallbackOnce(): AudioClipEntity?

  @Query("SELECT * FROM audio_clips ORDER BY createdAtMillis DESC")
  suspend fun getAllOnce(): List<AudioClipEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(clip: AudioClipEntity): Long

  @Update
  suspend fun update(clip: AudioClipEntity)

  @Query("DELETE FROM audio_clips WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface SmsCodeRuleDao {
  @Query("SELECT * FROM sms_code_rules ORDER BY code ASC")
  fun observeAll(): Flow<List<SmsCodeRuleEntity>>

  @Query("SELECT * FROM sms_code_rules WHERE isEnabled = 1")
  suspend fun getEnabledOnce(): List<SmsCodeRuleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(rule: SmsCodeRuleEntity): Long

  @Update
  suspend fun update(rule: SmsCodeRuleEntity)

  @Query("DELETE FROM sms_code_rules WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface ConnectedDeviceDao {
  @Query("SELECT * FROM connected_devices ORDER BY isOnline DESC, lastSeenMillis DESC")
  fun observeAll(): Flow<List<ConnectedDeviceEntity>>

  @Query("SELECT * FROM connected_devices ORDER BY isOnline DESC")
  suspend fun getAllOnce(): List<ConnectedDeviceEntity>

  @Query("SELECT * FROM connected_devices WHERE deviceName = :name LIMIT 1")
  suspend fun findByName(name: String): ConnectedDeviceEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(device: ConnectedDeviceEntity): Long

  @Update
  suspend fun update(device: ConnectedDeviceEntity)

  @Query("DELETE FROM connected_devices WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface PendingDeviceMessageDao {
  @Query("SELECT * FROM pending_device_messages WHERE delivered = 0 AND deliveryState != 'CADUCADO' ORDER BY createdAtMillis ASC")
  fun observePending(): Flow<List<PendingDeviceMessageEntity>>

  @Query("SELECT * FROM pending_device_messages WHERE delivered = 0 AND deliveryState != 'CADUCADO' ORDER BY createdAtMillis ASC")
  suspend fun getPendingOnce(): List<PendingDeviceMessageEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(msg: PendingDeviceMessageEntity): Long

  @Update
  suspend fun update(msg: PendingDeviceMessageEntity)

  @Query("UPDATE pending_device_messages SET delivered = 1, deliveryState = :state WHERE id = :id")
  suspend fun markDelivered(id: Long, state: DeliveryState = DeliveryState.RECIBIDO_DISPOSITIVO)

  @Query("UPDATE pending_device_messages SET deliveryState = 'CADUCADO' WHERE delivered = 0 AND expiresAtMillis < :nowMillis")
  suspend fun expireOldMessages(nowMillis: Long)

  @Query("DELETE FROM pending_device_messages WHERE delivered = 1 OR deliveryState = 'CADUCADO'")
  suspend fun purgeFinished()
}

@Dao
interface CallRecordDao {
  @Query("SELECT * FROM call_records ORDER BY timestampMillis DESC LIMIT 80")
  fun observeRecent(): Flow<List<CallRecordEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(record: CallRecordEntity): Long

  @Query("DELETE FROM call_records")
  suspend fun clearAll()
}

@Dao
interface VisitorMessageDao {
  @Query("SELECT * FROM visitor_messages ORDER BY timestampMillis DESC")
  fun observeAll(): Flow<List<VisitorMessageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(msg: VisitorMessageEntity): Long

  @Update
  suspend fun update(msg: VisitorMessageEntity)

  @Query("UPDATE visitor_messages SET isRead = 1 WHERE id = :id")
  suspend fun markRead(id: Long)

  @Query("DELETE FROM visitor_messages WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface ReminderDao {
  @Query("SELECT * FROM reminders ORDER BY hour ASC, minute ASC")
  fun observeAll(): Flow<List<ReminderEntity>>

  @Query("SELECT * FROM reminders WHERE isActive = 1")
  suspend fun getActiveOnce(): List<ReminderEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(reminder: ReminderEntity): Long

  @Update
  suspend fun update(reminder: ReminderEntity)

  @Query("DELETE FROM reminders WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface AutomationRuleDao {
  @Query("SELECT * FROM automation_rules ORDER BY id DESC")
  fun observeAll(): Flow<List<AutomationRuleEntity>>

  @Query("SELECT * FROM automation_rules WHERE isEnabled = 1")
  suspend fun getEnabledOnce(): List<AutomationRuleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(rule: AutomationRuleEntity): Long

  @Update
  suspend fun update(rule: AutomationRuleEntity)

  @Query("UPDATE automation_rules SET executionCount = executionCount + 1 WHERE id = :id")
  suspend fun incrementExecution(id: Long)

  @Query("DELETE FROM automation_rules WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface EventLogDao {
  @Query("SELECT * FROM event_logs ORDER BY timestampMillis DESC LIMIT 250")
  fun observeRecent(): Flow<List<EventLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(log: EventLogEntity): Long

  @Query("DELETE FROM event_logs")
  suspend fun clearAll()
}

@Dao
interface VisitEpisodeDao {
  @Query("SELECT * FROM visit_episodes ORDER BY startedAtMillis DESC LIMIT 60")
  fun observeRecent(): Flow<List<VisitEpisodeEntity>>

  @Query("SELECT * FROM visit_episodes WHERE episodeId = :episodeId LIMIT 1")
  suspend fun getById(episodeId: String): VisitEpisodeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(episode: VisitEpisodeEntity)

  @Query("UPDATE visit_episodes SET state = 'VISIT_COMPLETED' WHERE state NOT IN ('VISIT_COMPLETED', 'CANCELLED', 'NEEDS_ATTENTION')")
  suspend fun closeOrphanedEpisodes()
}

@Dao
interface ConversationTurnDao {
  @Query("SELECT * FROM conversation_turns WHERE episodeId = :episodeId ORDER BY timestampMillis ASC")
  fun observeForEpisode(episodeId: String): Flow<List<ConversationTurnEntity>>

  @Query("SELECT * FROM conversation_turns WHERE episodeId = :episodeId ORDER BY timestampMillis ASC")
  suspend fun getForEpisodeOnce(episodeId: String): List<ConversationTurnEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(turn: ConversationTurnEntity): Long
}

@Dao
interface InternalNotificationDao {
  @Query("SELECT * FROM internal_notifications ORDER BY createdAtMillis DESC LIMIT 150")
  fun observeAll(): Flow<List<InternalNotificationEntity>>

  @Query("SELECT * FROM internal_notifications WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): InternalNotificationEntity?

  @Query("SELECT * FROM internal_notifications WHERE eventUuid = :uuid LIMIT 1")
  suspend fun getByUuid(uuid: String): InternalNotificationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: InternalNotificationEntity): Long

  @Update
  suspend fun update(item: InternalNotificationEntity)

  @Query("UPDATE internal_notifications SET isRead = 1, deliveryState = CASE WHEN deliveryState = 'CREADO' OR deliveryState = 'MOSTRADO_ANDROID' OR deliveryState = 'ENVIADO_LAN' OR deliveryState = 'RECIBIDO_DISPOSITIVO' THEN 'LEIDO' ELSE deliveryState END WHERE id = :id")
  suspend fun markRead(id: Long)

  @Query("UPDATE internal_notifications SET isRead = 1, isHandled = 1, deliveryState = 'ATENDIDO' WHERE id = :id")
  suspend fun markHandled(id: Long)

  @Query("UPDATE internal_notifications SET deliveryState = :state WHERE eventUuid = :uuid")
  suspend fun updateDeliveryByUuid(uuid: String, state: DeliveryState)

  @Query("DELETE FROM internal_notifications")
  suspend fun clearAll()
}
