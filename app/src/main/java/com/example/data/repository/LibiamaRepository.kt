package com.example.data.repository

import com.example.data.db.AudioClipEntity
import com.example.data.db.AutomationRuleEntity
import com.example.data.db.CallRecordEntity
import com.example.data.db.ConnectedDeviceEntity
import com.example.data.db.EventLogEntity
import com.example.data.db.LibiamaDatabase
import com.example.data.db.PendingDeviceMessageEntity
import com.example.data.db.PhraseTriggerEntity
import com.example.data.db.ReminderEntity
import com.example.data.db.ResidentEntity
import com.example.data.db.SmsCodeRuleEntity
import com.example.data.db.VisitorMessageEntity
import com.example.data.db.VoiceProfileEntity
import com.example.data.model.AudioClipCategory
import com.example.data.model.AudioSelectionMode
import com.example.data.model.AudioSituation
import com.example.data.model.AvailabilityStatus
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

  suspend fun initializeSystemAssetsIfNeeded() {
    prefs.ensureAuthToken()
    val settings = prefs.getOnce()
    if (!settings.bundledAssetsInitialized) {
      // Seed ONLY real pre-bundled WAV audio files from res/raw (zero fake people/devices)
      val existing = db.audioClipDao().getAllOnce()
      if (existing.isEmpty()) {
        db.audioClipDao().insert(
          AudioClipEntity(
            title = "Señal de bienvenida",
            category = AudioClipCategory.SALUDOS,
            situation = AudioSituation.BIENVENIDA_VISITA,
            rawResName = "libiama_saludo",
            isFallback = true,
            durationSeconds = 2
          )
        )
        db.audioClipDao().insert(
          AudioClipEntity(
            title = "Tono de espera",
            category = AudioClipCategory.ESPERA,
            situation = AudioSituation.ESPERA_RESPUESTA,
            rawResName = "libiama_espera",
            durationSeconds = 1
          )
        )
        db.audioClipDao().insert(
          AudioClipEntity(
            title = "Aviso de visita en puerta",
            category = AudioClipCategory.AVISOS_VISITA,
            situation = AudioSituation.ENTREGA_PAQUETE,
            rawResName = "libiama_aviso_visita",
            durationSeconds = 1
          )
        )
        db.audioClipDao().insert(
          AudioClipEntity(
            title = "Tono nocturno discreto",
            category = AudioClipCategory.NOCTURNAS,
            situation = AudioSituation.NOCTURNO,
            rawResName = "libiama_nocturno",
            durationSeconds = 1
          )
        )
        db.audioClipDao().insert(
          AudioClipEntity(
            title = "Tono de despedida",
            category = AudioClipCategory.DESPEDIDAS,
            situation = AudioSituation.DESPEDIDA,
            rawResName = "libiama_despedida",
            durationSeconds = 1
          )
        )
        db.audioClipDao().insert(
          AudioClipEntity(
            title = "Timbre llamada interna",
            category = AudioClipCategory.ESPECIALES,
            situation = AudioSituation.LLAMADA_ENTRANTE,
            rawResName = "libiama_timbre_interno",
            durationSeconds = 2
          )
        )
      }
      prefs.markBundledAssetsInitialized()
      logEvent(
        EventCategory.SISTEMA,
        EventSeverity.INFO,
        "LIBIAMA listo para uso local",
        "Base Room inicializada con audios incorporados."
      )
    }
  }

  suspend fun logEvent(
    category: EventCategory,
    severity: EventSeverity,
    title: String,
    detail: String
  ) {
    db.eventLogDao().insert(
      EventLogEntity(
        category = category,
        severity = severity,
        title = title,
        detail = detail,
        timestampMillis = System.currentTimeMillis()
      )
    )
  }

  suspend fun clearAllLogs() = db.eventLogDao().clearAll()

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

  // Voice Profiles (separate from word recognition)
  suspend fun saveVoiceProfile(profile: VoiceProfileEntity): Long = db.voiceProfileDao().insert(profile)
  suspend fun getVoiceProfilesOnce(): List<VoiceProfileEntity> = db.voiceProfileDao().getAllOnce()
  suspend fun deleteVoiceProfile(id: Long) = db.voiceProfileDao().deleteById(id)

  // Phrases
  suspend fun savePhraseTrigger(trigger: PhraseTriggerEntity): Long = db.phraseTriggerDao().insert(trigger)
  suspend fun togglePhraseTrigger(trigger: PhraseTriggerEntity, enabled: Boolean) =
    db.phraseTriggerDao().update(trigger.copy(isEnabled = enabled))
  suspend fun deletePhraseTrigger(id: Long) = db.phraseTriggerDao().deleteById(id)
  suspend fun getEnabledPhrases(): List<PhraseTriggerEntity> = db.phraseTriggerDao().getEnabledOnce()

  // Audio Library & Situation Selection + Fallback
  suspend fun saveAudioClip(clip: AudioClipEntity): Long = db.audioClipDao().insert(clip)
  suspend fun getAudioClip(id: Long): AudioClipEntity? = db.audioClipDao().getById(id)
  suspend fun getAllAudioClipsOnce(): List<AudioClipEntity> = db.audioClipDao().getAllOnce()
  suspend fun deleteAudioClip(id: Long) = db.audioClipDao().deleteById(id)

  suspend fun resolveAudioForSituation(
    situation: AudioSituation,
    mode: AudioSelectionMode
  ): AudioClipEntity? {
    val candidates = db.audioClipDao().getBySituation(situation)
    if (candidates.isNotEmpty()) {
      return when (mode) {
        AudioSelectionMode.RANDOM -> candidates.random()
        AudioSelectionMode.PRIORITY -> candidates.first()
      }
    }
    return db.audioClipDao().getFallbackOnce() ?: db.audioClipDao().getAllOnce().firstOrNull()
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
    signalStrength: Int = 85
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

  suspend fun enqueuePendingMessage(msg: PendingDeviceMessageEntity) = db.pendingDeviceMessageDao().insert(msg)
  suspend fun getPendingMessagesOnce(): List<PendingDeviceMessageEntity> = db.pendingDeviceMessageDao().getPendingOnce()
  suspend fun markPendingDelivered(id: Long) = db.pendingDeviceMessageDao().markDelivered(id)

  // Call History
  suspend fun saveCallRecord(record: CallRecordEntity): Long = db.callRecordDao().insert(record)
  suspend fun clearCallRecords() = db.callRecordDao().clearAll()

  // Visitor Mailbox
  suspend fun saveVisitorMessage(msg: VisitorMessageEntity): Long {
    val id = db.visitorMessageDao().insert(msg)
    logEvent(EventCategory.BUZON, EventSeverity.INFO, "Nuevo mensaje de visita", "${msg.visitorName} para ${msg.requestedResidentName}")
    return id
  }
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
