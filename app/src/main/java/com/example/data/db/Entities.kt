package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.AudioClipCategory
import com.example.data.model.AudioSituation
import com.example.data.model.AutomationAction
import com.example.data.model.AutomationTrigger
import com.example.data.model.AvailabilityStatus
import com.example.data.model.CommPreference
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.FamilyRole
import com.example.data.model.InternalCallState
import com.example.data.model.PresenceState
import com.example.data.model.SmsActionType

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
  val avgPitchHz: Float,
  val spectralCentroid: Float,
  val rmsEnergy: Float,
  val sampleCount: Int = 1,
  val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "phrase_triggers")
data class PhraseTriggerEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val phrase: String,
  val intentGroup: String = "SOLICITUD_VISITA",
  val targetResidentId: Long? = null,
  val situation: AudioSituation = AudioSituation.BIENVENIDA_VISITA,
  val isEnabled: Boolean = true
)

@Entity(tableName = "audio_clips")
data class AudioClipEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val category: AudioClipCategory,
  val situation: AudioSituation = AudioSituation.BIENVENIDA_VISITA,
  val filePath: String? = null,
  val rawResName: String? = null,
  val isFallback: Boolean = false,
  val priorityOrder: Int = 0,
  val durationSeconds: Int = 2,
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
  val lastSeenMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_device_messages")
data class PendingDeviceMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val targetDeviceName: String,
  val targetIp: String,
  val targetPort: Int,
  val packetType: String,
  val title: String,
  val body: String,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val delivered: Boolean = false
)

@Entity(tableName = "call_records")
data class CallRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val callId: String,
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
  val visitorName: String,
  val requestedResidentName: String,
  val noteText: String,
  val audioFilePath: String? = null,
  val durationSeconds: Int = 0,
  val recordingConsentGiven: Boolean = false,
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
  val timestampMillis: Long = System.currentTimeMillis()
)
