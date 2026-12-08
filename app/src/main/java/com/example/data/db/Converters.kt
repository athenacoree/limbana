package com.example.data.db

import androidx.room.TypeConverter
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

class LibiamaTypeConverters {
  @TypeConverter fun fromAvailability(v: AvailabilityStatus): String = v.name
  @TypeConverter fun toAvailability(v: String): AvailabilityStatus = runCatching { AvailabilityStatus.valueOf(v) }.getOrDefault(AvailabilityStatus.DISPONIBLE)

  @TypeConverter fun fromPresence(v: PresenceState): String = v.name
  @TypeConverter fun toPresence(v: String): PresenceState = runCatching { PresenceState.valueOf(v) }.getOrDefault(PresenceState.AUSENTE)

  @TypeConverter fun fromFamilyRole(v: FamilyRole): String = v.name
  @TypeConverter fun toFamilyRole(v: String): FamilyRole = runCatching { FamilyRole.valueOf(v) }.getOrDefault(FamilyRole.AUTHORIZED)

  @TypeConverter fun fromCommPref(v: CommPreference): String = v.name
  @TypeConverter fun toCommPref(v: String): CommPreference = runCatching { CommPreference.valueOf(v) }.getOrDefault(CommPreference.WIFI_CALL)

  @TypeConverter fun fromAudioCategory(v: AudioClipCategory): String = v.name
  @TypeConverter fun toAudioCategory(v: String): AudioClipCategory = runCatching { AudioClipCategory.valueOf(v) }.getOrDefault(AudioClipCategory.PERSONALIZADOS)

  @TypeConverter fun fromAudioSituation(v: AudioSituation?): String? = v?.name
  @TypeConverter fun toAudioSituation(v: String?): AudioSituation? = when (v) {
    null -> null
    "BIENVENIDA_VISITA" -> AudioSituation.SALUDO_INICIAL
    else -> runCatching { AudioSituation.valueOf(v) }.getOrDefault(AudioSituation.SALUDO_INICIAL)
  }

  @TypeConverter fun fromCallState(v: InternalCallState): String = v.name
  @TypeConverter fun toCallState(v: String): InternalCallState = runCatching { InternalCallState.valueOf(v) }.getOrDefault(InternalCallState.FINALIZADA)

  @TypeConverter fun fromSmsAction(v: SmsActionType): String = v.name
  @TypeConverter fun toSmsAction(v: String): SmsActionType = runCatching { SmsActionType.valueOf(v) }.getOrDefault(SmsActionType.PLAY_SITUATION_AUDIO)

  @TypeConverter fun fromAutoTrigger(v: AutomationTrigger): String = v.name
  @TypeConverter fun toAutoTrigger(v: String): AutomationTrigger = runCatching { AutomationTrigger.valueOf(v) }.getOrDefault(AutomationTrigger.VISITA_DETECTADA)

  @TypeConverter fun fromAutoAction(v: AutomationAction): String = v.name
  @TypeConverter fun toAutoAction(v: String): AutomationAction = runCatching { AutomationAction.valueOf(v) }.getOrDefault(AutomationAction.REPRODUCIR_AUDIO)

  @TypeConverter fun fromEventSeverity(v: EventSeverity): String = v.name
  @TypeConverter fun toEventSeverity(v: String): EventSeverity = runCatching { EventSeverity.valueOf(v) }.getOrDefault(EventSeverity.INFO)

  @TypeConverter fun fromEventCategory(v: EventCategory): String = v.name
  @TypeConverter fun toEventCategory(v: String): EventCategory = runCatching { EventCategory.valueOf(v) }.getOrDefault(EventCategory.SISTEMA)

  @TypeConverter fun fromEpisodeState(v: ReceptionEpisodeState): String = v.name
  @TypeConverter fun toEpisodeState(v: String): ReceptionEpisodeState = runCatching { ReceptionEpisodeState.valueOf(v) }.getOrDefault(ReceptionEpisodeState.IDLE)

  @TypeConverter fun fromVisitorIntent(v: VisitorIntent): String = v.name
  @TypeConverter fun toVisitorIntent(v: String): VisitorIntent = runCatching { VisitorIntent.valueOf(v) }.getOrDefault(VisitorIntent.NO_ENTENDIDO)

  @TypeConverter fun fromNotifOrigin(v: NotificationOrigin): String = v.name
  @TypeConverter fun toNotifOrigin(v: String): NotificationOrigin = runCatching { NotificationOrigin.valueOf(v) }.getOrDefault(NotificationOrigin.SISTEMA)

  @TypeConverter fun fromNotifPriority(v: NotificationPriority): String = v.name
  @TypeConverter fun toNotifPriority(v: String): NotificationPriority = runCatching { NotificationPriority.valueOf(v) }.getOrDefault(NotificationPriority.NORMAL)

  @TypeConverter fun fromDeliveryState(v: DeliveryState): String = v.name
  @TypeConverter fun toDeliveryState(v: String): DeliveryState = runCatching { DeliveryState.valueOf(v) }.getOrDefault(DeliveryState.CREADO)
}
