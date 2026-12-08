package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.AudioClipCategory
import com.example.data.model.AudioSituation
import com.example.data.model.AutomationAction
import com.example.data.model.AutomationTrigger
import com.example.data.model.AvailabilityStatus
import com.example.data.model.CommPreference
import com.example.data.model.DeliveryState
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.FamilyRole
import com.example.data.model.InternalCallState
import com.example.data.model.NotificationOrigin
import com.example.data.model.NotificationPriority
import com.example.data.model.PresenceState
import com.example.data.model.ReceptionEpisodeState
import com.example.data.model.SmsActionType
import com.example.data.model.VisitorIntent

@Entity(tableName = "residents")
data class ResidentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val roleLabel: String,
  val familyRole: FamilyRole = FamilyRole.AUTHORIZED,
  val photoPath: String? = null,
  val phoneNumber: String,
  val availability: AvailabilityStatus = AvailabilityStatus.DISPONIBLE,
  val commPreference: CommPreference = CommPreference.WIFI_CALL,
  val scheduleStartHour: Int = 8,
  val scheduleStartMinute: Int = 0,
  val scheduleEndHour: Int = 21,
  val scheduleEndMinute: Int = 0,
  val presenceState: PresenceState = PresenceState.AUSENTE,
  val presenceConfidence: Int = 0,
  val linkedDeviceName: String = "",
  val linkedDeviceAddress: String = "",
  val preferredAudioId: Long? = null,
  val voiceAliases: String = "",
  val individualRuleNote: String = "",
  val canAnswerCalls: Boolean = true,
  val canSendSmsCommands: Boolean = false,
  val lastSeenMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "voice_profiles")
data class VoiceProfileEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val residentId: Long,
  val residentName: String,
  val mfccMeanJson: String = "",
  val mfccVarJson: String = "",
  val rmsEnergy: Float = 0f,
  val sampleCount: Int = 1,
  val isExperimentalOptIn: Boolean = true,
  val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "phrase_triggers")
data class PhraseTriggerEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val phrase: String,
  val intentGroup: String = "SOLICITAR_PERSONA",
  val targetResidentId: Long? = null,
  val situation: AudioSituation = AudioSituation.SALUDO_INICIAL,
  val isEnabled: Boolean = true
)

@Entity(tableName = "audio_clips")
data class AudioClipEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val category: AudioClipCategory,
  val situation: AudioSituation = AudioSituation.SALUDO_INICIAL,
  val filePath: String? = null,
  val rawResName: String? = null,
  val isHumanRecording: Boolean = false,
  val isFallback: Boolean = false,
  val priorityOrder: Int = 0,
  val durationSeconds: Int = 2,
  val lastPlayedMillis: Long = 0L,
  val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "sms_code_rules")
data class SmsCodeRuleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val code: String,
  val title: String,
  val actionType: SmsActionType,
  val audioClipId: Long? = null,
  val messagePayload: String,
  val requireAuthorizedSender: Boolean = true,
  val isEnabled: Boolean = true
)

@Entity(tableName = "connected_devices")
data class ConnectedDeviceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val deviceName: String,
  val deviceModel: String = "",
  val androidVersion: String = "",
  val ramMb: Int = 0,
  val transport: String,
  val ipAddress: String = "",
  val port: Int = 48921,
  val udpAudioPort: Int = 48922,
  val bluetoothAddress: String = "",
  val isHub: Boolean = false,
  val isAuthorized: Boolean = false,
  val isOnline: Boolean = false,
  val signalStrength: Int = 0,
  val batteryPercent: Int = -1,
  val isCharging: Boolean = false,
  val supportsVoskOffline: Boolean = false,
  val lastSeenMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_device_messages")
data class PendingDeviceMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val messageUuid: String = "",
  val episodeId: String = "",
  val targetDeviceName: String,
  val targetIp: String,
  val targetPort: Int,
  val packetType: String,
  val title: String,
  val body: String,
  val deliveryState: DeliveryState = DeliveryState.CREADO,
  val retryCount: Int = 0,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val expiresAtMillis: Long = System.currentTimeMillis() + 12 * 3600_000L,
  val delivered: Boolean = false
)

@Entity(tableName = "call_records")
data class CallRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val callId: String,
  val episodeId: String = "",
  val visitorName: String,
  val requestedResidentName: String,
  val targetDeviceName: String,
  val reason: String,
  val finalState: InternalCallState,
  val durationSeconds: Int = 0,
  val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "visitor_messages")
data class VisitorMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val episodeId: String = "",
  val visitorName: String,
  val requestedResidentName: String,
  val intentName: String = "",
  val deliveryType: String = "",
  val noteText: String,
  val audioFilePath: String? = null,
  val durationSeconds: Int = 0,
  val recordingConsentGiven: Boolean = false,
  val fieldConfidenceNote: String = "Automático por voz",
  val timestampMillis: Long = System.currentTimeMillis(),
  val isRead: Boolean = false
)

@Entity(tableName = "reminders")
data class ReminderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val detail: String,
  val hour: Int,
  val minute: Int,
  val targetDeviceName: String,
  val audioClipId: Long? = null,
  val isActive: Boolean = true,
  val lastTriggeredDay: Int = -1
)

@Entity(tableName = "automation_rules")
data class AutomationRuleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val trigger: AutomationTrigger,
  val triggerParam: String,
  val action: AutomationAction,
  val actionParam: String,
  val audioClipId: Long? = null,
  val isEnabled: Boolean = true,
  val executionCount: Int = 0
)

@Entity(tableName = "event_logs")
data class EventLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val category: EventCategory,
  val severity: EventSeverity = EventSeverity.INFO,
  val title: String,
  val detail: String,
  val episodeId: String = "",
  val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "visit_episodes")
data class VisitEpisodeEntity(
  @PrimaryKey val episodeId: String,
  val startedAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
  val state: ReceptionEpisodeState = ReceptionEpisodeState.IDLE,
  val visitorName: String = "Visitante sin identificar",
  val visitorNameSource: String = "No indicado",
  val requestedResidentId: Long? = null,
  val requestedResidentName: String = "No indicado",
  val detectedIntent: VisitorIntent = VisitorIntent.SALUDO,
  val reasonSummary: String = "No indicado",
  val dictatedMessage: String = "",
  val deliveryType: String = "",
  val deliveryStatusLabel: String = "",
  val playedSituation: AudioSituation? = null,
  val playedClipTitle: String = "",
  val residentNotifyState: DeliveryState = DeliveryState.CREADO,
  val decisionTrace: String = "",
  val asrConfidence: Float = 0f,
  val intentConfidence: Float = 0f,
  val entityConfidence: Float = 0f,
  val knockCount: Int = 0,
  val needsAttention: Boolean = false
)

@Entity(tableName = "conversation_turns")
data class ConversationTurnEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val episodeId: String,
  val speakerRole: String, // VISITANTE | LIBIAMA | SISTEMA
  val rawTranscript: String,
  val detectedIntent: String = "",
  val resolvedEntity: String = "",
  val decisionReason: String = "",
  val audioSituationName: String = "",
  val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "internal_notifications")
data class InternalNotificationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val eventUuid: String,
  val origin: NotificationOrigin,
  val priority: NotificationPriority,
  val title: String,
  val body: String,
  val sensitiveBody: String = "",
  val targetResidentId: Long? = null,
  val targetDeviceName: String = "",
  val episodeId: String = "",
  val callId: String = "",
  val deliveryState: DeliveryState = DeliveryState.CREADO,
  val isRead: Boolean = false,
  val isHandled: Boolean = false,
  val androidBlockedOrMuted: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis()
)
