package com.example.data.repository

import com.example.data.db.AudioClipEntity
import com.example.data.db.AutomationRuleEntity
import com.example.data.db.CallRecordEntity
import com.example.data.db.ConnectedDeviceEntity
import com.example.data.db.ConversationTurnEntity
import com.example.data.db.EventLogEntity
import com.example.data.db.InternalNotificationEntity
import com.example.data.db.LibiamaDatabase
import com.example.data.db.PendingDeviceMessageEntity
import com.example.data.db.PhraseTriggerEntity
import com.example.data.db.ReminderEntity
import com.example.data.db.ResidentEntity
import com.example.data.db.SmsCodeRuleEntity
import com.example.data.db.VisitEpisodeEntity
import com.example.data.db.VisitorMessageEntity
import com.example.data.db.VoiceProfileEntity
import com.example.data.model.AudioClipCategory
import com.example.data.model.AudioSelectionMode
import com.example.data.model.AudioSituation
import com.example.data.model.AvailabilityStatus
import com.example.data.model.DeliveryState
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.PresenceState
import com.example.data.preferences.HubPreferencesRepository
import kotlinx.coroutines.flow.Flow

class LibiamaRepository(
  private val db: LibiamaDatabase,
  private val prefs: HubPreferencesRepository
) {
  val residents: Flow<List<ResidentEntity>> = db.residentDao().observeAll()
  val voiceProfiles: Flow<List<VoiceProfileEntity>> = db.voiceProfileDao().observeAll()
  val phraseTriggers: Flow<List<PhraseTriggerEntity>> = db.phraseTriggerDao().observeAll()
  val audioClips: Flow<List<AudioClipEntity>> = db.audioClipDao().observeAll()
  val smsRules: Flow<List<SmsCodeRuleEntity>> = db.smsCodeRuleDao().observeAll()
  val connectedDevices: Flow<List<ConnectedDeviceEntity>> = db.connectedDeviceDao().observeAll()
  val pendingMessages: Flow<List<PendingDeviceMessageEntity>> = db.pendingDeviceMessageDao().observePending()
  val callRecords: Flow<List<CallRecordEntity>> = db.callRecordDao().observeRecent()
  val visitorMessages: Flow<List<VisitorMessageEntity>> = db.visitorMessageDao().observeAll()
  val reminders: Flow<List<ReminderEntity>> = db.reminderDao().observeAll()
  val automations: Flow<List<AutomationRuleEntity>> = db.automationRuleDao().observeAll()
  val eventLogs: Flow<List<EventLogEntity>> = db.eventLogDao().observeRecent()
  val visitEpisodes: Flow<List<VisitEpisodeEntity>> = db.visitEpisodeDao().observeRecent()
  val internalNotifications: Flow<List<InternalNotificationEntity>> = db.internalNotificationDao().observeAll()

  suspend fun initializeSystemAssetsIfNeeded() {
    prefs.ensureAuthToken()
    val settings = prefs.getOnce()
    // Expire stale pending LAN messages & close any crashed in-flight episodes safely on startup
    db.pendingDeviceMessageDao().expireOldMessages(System.currentTimeMillis())
    db.visitEpisodeDao().closeOrphanedEpisodes()

    if (!settings.bundledAssetsInitialized) {
      val existing = db.audioClipDao().getAllOnce()
      if (existing.isEmpty()) {
        // Seed ONLY the internal call ringtone (not a spoken voice response).
        // Spoken reception situations require real human Spanish recordings or imported files (zero TTS, zero tone substitution).
        db.audioClipDao().insert(
          AudioClipEntity(
            title = "Timbre llamada interna",
            category = AudioClipCategory.ESPECIALES,
            situation = AudioSituation.LLAMADA_ENTRANTE,
            rawResName = "libiama_timbre_interno",
            isHumanRecording = false,
            durationSeconds = 2
          )
        )
      }
      prefs.markBundledAssetsInitialized()
      logEvent(
        EventCategory.SISTEMA,
        EventSeverity.INFO,
        "LIBIAMA iniciado",
        "Base local Room v3 lista. Graba o importa tus audios humanos en el módulo Audios."
      )
    }
  }

  suspend fun logEvent(
    category: EventCategory,
    severity: EventSeverity,
    title: String,
    detail: String,
    episodeId: String = ""
  ) {
    db.eventLogDao().insert(
      EventLogEntity(
        category = category,
        severity = severity,
        title = title,
        detail = detail,
        episodeId = episodeId,
        timestampMillis = System.currentTimeMillis()
      )
    )
  }

  suspend fun clearAllLogs() = db.eventLogDao().clearAll()

  // Visit Episodes & Conversation Turns
  suspend fun upsertEpisode(episode: VisitEpisodeEntity) = db.visitEpisodeDao().upsert(episode)
  suspend fun getEpisode(episodeId: String): VisitEpisodeEntity? = db.visitEpisodeDao().getById(episodeId)
  fun observeTurnsForEpisode(episodeId: String): Flow<List<ConversationTurnEntity>> =
    db.conversationTurnDao().observeForEpisode(episodeId)
  suspend fun addConversationTurn(turn: ConversationTurnEntity): Long = db.conversationTurnDao().insert(turn)

  // Internal Notification Tray (Persistent independently of Android notification bar)
  suspend fun insertInternalNotification(item: InternalNotificationEntity): Long = db.internalNotificationDao().insert(item)
  suspend fun updateInternalNotification(item: InternalNotificationEntity) = db.internalNotificationDao().update(item)
  suspend fun getInternalNotificationById(id: Long): InternalNotificationEntity? = db.internalNotificationDao().getById(id)
  suspend fun markNotificationRead(id: Long) = db.internalNotificationDao().markRead(id)
  suspend fun markNotificationHandled(id: Long) = db.internalNotificationDao().markHandled(id)
  suspend fun updateNotificationDeliveryByUuid(uuid: String, state: DeliveryState) =
    db.internalNotificationDao().updateDeliveryByUuid(uuid, state)
  suspend fun clearInternalNotifications() = db.internalNotificationDao().clearAll()

  // Residents
  suspend fun saveResident(resident: ResidentEntity): Long = db.residentDao().insert(resident)
  suspend fun updateResidentAvailability(resident: ResidentEntity, status: AvailabilityStatus) {
    db.residentDao().update(resident.copy(availability = status, lastSeenMillis = System.currentTimeMillis()))
    logEvent(EventCategory.PRESENCIA, EventSeverity.INFO, "Disponibilidad actualizada", "${resident.name}: ${status.label}")
  }

  suspend fun updateResidentPresence(residentId: Long, presence: PresenceState, confidence: Int) {
    val current = db.residentDao().getAllOnce().firstOrNull { it.id == residentId } ?: return
    db.residentDao().update(
      current.copy(
        presenceState = presence,
        presenceConfidence = confidence.coerceIn(0, 100),
        lastSeenMillis = System.currentTimeMillis()
      )
    )
  }

  suspend fun deleteResident(id: Long) = db.residentDao().deleteById(id)
  suspend fun getAllResidentsOnce(): List<ResidentEntity> = db.residentDao().getAllOnce()

  // Optional Experimental MFCC Voice Profiles
  suspend fun saveVoiceProfile(profile: VoiceProfileEntity): Long = db.voiceProfileDao().insert(profile)
  suspend fun getVoiceProfilesOnce(): List<VoiceProfileEntity> = db.voiceProfileDao().getAllOnce()
  suspend fun deleteVoiceProfile(id: Long) = db.voiceProfileDao().deleteById(id)

  // Phrases
  suspend fun savePhraseTrigger(trigger: PhraseTriggerEntity): Long = db.phraseTriggerDao().insert(trigger)
  suspend fun togglePhraseTrigger(trigger: PhraseTriggerEntity, enabled: Boolean) =
    db.phraseTriggerDao().update(trigger.copy(isEnabled = enabled))
  suspend fun deletePhraseTrigger(id: Long) = db.phraseTriggerDao().deleteById(id)
  suspend fun getEnabledPhrases(): List<PhraseTriggerEntity> = db.phraseTriggerDao().getEnabledOnce()

  // Human Audio Library & Situation Selection (NO TTS, NO TONE SUBSTITUTION FOR SPEECH)
  suspend fun saveAudioClip(clip: AudioClipEntity): Long = db.audioClipDao().insert(clip)
  suspend fun getAudioClip(id: Long): AudioClipEntity? = db.audioClipDao().getById(id)
  suspend fun getAllAudioClipsOnce(): List<AudioClipEntity> = db.audioClipDao().getAllOnce()
  suspend fun deleteAudioClip(id: Long) = db.audioClipDao().deleteById(id)

  private val sequentialIndexBySituation = mutableMapOf<AudioSituation, Int>()

  suspend fun resolveSpokenHumanAudio(
    situation: AudioSituation,
    mode: AudioSelectionMode
  ): AudioClipEntity? {
    val spokenCandidates = db.audioClipDao().getBySituation(situation).filter { it.isHumanRecording }
    if (spokenCandidates.isNotEmpty()) {
      val chosen = when (mode) {
        AudioSelectionMode.PRIORITY -> spokenCandidates.first()
        AudioSelectionMode.SEQUENTIAL -> {
          val idx = (sequentialIndexBySituation[situation] ?: 0) % spokenCandidates.size
          sequentialIndexBySituation[situation] = idx + 1
          spokenCandidates[idx]
        }
        AudioSelectionMode.RANDOM -> {
          // Avoid repeating the immediately previous recording when >1 exist
          if (spokenCandidates.size == 1) spokenCandidates.first()
          else {
            val mostRecent = spokenCandidates.maxByOrNull { it.lastPlayedMillis }
            val pool = spokenCandidates.filter { it.id != mostRecent?.id }.ifEmpty { spokenCandidates }
            pool.random()
          }
        }
      }
      db.audioClipDao().update(chosen.copy(lastPlayedMillis = System.currentTimeMillis()))
      return chosen
    }
    // Fall back ONLY to another explicitly marked human recording fallback (never synthetic or tone)
    val fallback = db.audioClipDao().getHumanFallbackOnce()
    if (fallback != null) {
      db.audioClipDao().update(fallback.copy(lastPlayedMillis = System.currentTimeMillis()))
    }
    return fallback
  }

  suspend fun setFallbackAudio(clipId: Long) {
    val all = db.audioClipDao().getAllOnce()
    all.forEach { clip ->
      if (clip.isFallback && clip.id != clipId) {
        db.audioClipDao().update(clip.copy(isFallback = false))
      } else if (clip.id == clipId && !clip.isFallback) {
        db.audioClipDao().update(clip.copy(isFallback = true))
      }
    }
  }

  // SMS Rules
  suspend fun saveSmsRule(rule: SmsCodeRuleEntity): Long = db.smsCodeRuleDao().insert(rule)
  suspend fun toggleSmsRule(rule: SmsCodeRuleEntity, enabled: Boolean) =
    db.smsCodeRuleDao().update(rule.copy(isEnabled = enabled))
  suspend fun deleteSmsRule(id: Long) = db.smsCodeRuleDao().deleteById(id)
  suspend fun getEnabledSmsRules(): List<SmsCodeRuleEntity> = db.smsCodeRuleDao().getEnabledOnce()

  // Devices & Pending Offline Queue
  suspend fun upsertDiscoveredDevice(
    name: String,
    model: String = "",
    androidVer: String = "",
    ramMb: Int = 0,
    transport: String,
    ipAddress: String = "",
    port: Int = 48921,
    udpAudioPort: Int = 48922,
    btAddress: String = "",
    isHub: Boolean = false,
    isAuthorized: Boolean = false,
    signalStrength: Int = 85,
    batteryPercent: Int = -1,
    isCharging: Boolean = false,
    supportsVoskOffline: Boolean = false
  ) {
    val existing = db.connectedDeviceDao().findByName(name)
    val entity = (existing ?: ConnectedDeviceEntity(deviceName = name, transport = transport)).copy(
      deviceModel = model.ifEmpty { existing?.deviceModel ?: "" },
      androidVersion = androidVer.ifEmpty { existing?.androidVersion ?: "" },
      ramMb = if (ramMb > 0) ramMb else existing?.ramMb ?: 0,
      transport = transport,
      ipAddress = ipAddress.ifEmpty { existing?.ipAddress ?: "" },
      port = if (port > 0) port else existing?.port ?: 48921,
      udpAudioPort = if (udpAudioPort > 0) udpAudioPort else existing?.udpAudioPort ?: 48922,
      bluetoothAddress = btAddress.ifEmpty { existing?.bluetoothAddress ?: "" },
      isHub = isHub || (existing?.isHub ?: false),
      isAuthorized = isAuthorized || (existing?.isAuthorized ?: false),
      isOnline = true,
      signalStrength = signalStrength,
      batteryPercent = if (batteryPercent >= 0) batteryPercent else existing?.batteryPercent ?: -1,
      isCharging = isCharging,
      supportsVoskOffline = supportsVoskOffline || (existing?.supportsVoskOffline ?: false),
      lastSeenMillis = System.currentTimeMillis()
    )
    db.connectedDeviceDao().insert(entity)
  }

  suspend fun authorizeDevice(device: ConnectedDeviceEntity, authorized: Boolean) {
    db.connectedDeviceDao().update(device.copy(isAuthorized = authorized))
  }

  suspend fun markDeviceOffline(deviceId: Long) {
    val dev = db.connectedDeviceDao().getAllOnce().firstOrNull { it.id == deviceId } ?: return
    db.connectedDeviceDao().update(dev.copy(isOnline = false))
  }

  suspend fun deleteDevice(id: Long) = db.connectedDeviceDao().deleteById(id)
  suspend fun getAllDevicesOnce(): List<ConnectedDeviceEntity> = db.connectedDeviceDao().getAllOnce()

  suspend fun enqueuePendingMessage(msg: PendingDeviceMessageEntity): Long {
    // Deduplicate active queued alerts with the same target + title + episode
    val existing = db.pendingDeviceMessageDao().getPendingOnce().firstOrNull {
      it.targetIp == msg.targetIp && it.title == msg.title && it.episodeId == msg.episodeId
    }
    return if (existing != null) existing.id else db.pendingDeviceMessageDao().insert(msg)
  }

  suspend fun getPendingMessagesOnce(): List<PendingDeviceMessageEntity> {
    db.pendingDeviceMessageDao().expireOldMessages(System.currentTimeMillis())
    return db.pendingDeviceMessageDao().getPendingOnce()
  }

  suspend fun incrementPendingRetry(msg: PendingDeviceMessageEntity) {
    val nextRetry = msg.retryCount + 1
    if (nextRetry >= 5) {
      db.pendingDeviceMessageDao().update(msg.copy(retryCount = nextRetry, deliveryState = DeliveryState.CADUCADO))
    } else {
      db.pendingDeviceMessageDao().update(msg.copy(retryCount = nextRetry))
    }
  }

  suspend fun markPendingDelivered(id: Long) = db.pendingDeviceMessageDao().markDelivered(id, DeliveryState.RECIBIDO_DISPOSITIVO)

  // Call History
  suspend fun saveCallRecord(record: CallRecordEntity): Long = db.callRecordDao().insert(record)
  suspend fun clearCallRecords() = db.callRecordDao().clearAll()

  // Visitor Mailbox
  suspend fun saveVisitorMessage(msg: VisitorMessageEntity): Long {
    val id = db.visitorMessageDao().insert(msg)
    logEvent(EventCategory.BUZON, EventSeverity.INFO, "Registro en buzón", "${msg.visitorName} -> ${msg.requestedResidentName}", msg.episodeId)
    return id
  }
  suspend fun updateVisitorMessage(msg: VisitorMessageEntity) = db.visitorMessageDao().update(msg)
  suspend fun markVisitorMessageRead(id: Long) = db.visitorMessageDao().markRead(id)
  suspend fun deleteVisitorMessage(id: Long) = db.visitorMessageDao().deleteById(id)

  // Reminders
  suspend fun saveReminder(reminder: ReminderEntity): Long = db.reminderDao().insert(reminder)
  suspend fun toggleReminder(reminder: ReminderEntity, active: Boolean) =
    db.reminderDao().update(reminder.copy(isActive = active))
  suspend fun updateReminder(reminder: ReminderEntity) = db.reminderDao().update(reminder)
  suspend fun getActiveRemindersOnce(): List<ReminderEntity> = db.reminderDao().getActiveOnce()
  suspend fun deleteReminder(id: Long) = db.reminderDao().deleteById(id)

  // Automations
  suspend fun saveAutomation(rule: AutomationRuleEntity): Long = db.automationRuleDao().insert(rule)
  suspend fun toggleAutomation(rule: AutomationRuleEntity, enabled: Boolean) =
    db.automationRuleDao().update(rule.copy(isEnabled = enabled))
  suspend fun incrementAutomationCount(id: Long) = db.automationRuleDao().incrementExecution(id)
  suspend fun getEnabledAutomationsOnce(): List<AutomationRuleEntity> = db.automationRuleDao().getEnabledOnce()
  suspend fun deleteAutomation(id: Long) = db.automationRuleDao().deleteById(id)
}
