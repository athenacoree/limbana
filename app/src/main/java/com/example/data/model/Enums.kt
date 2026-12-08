package com.example.data.model

enum class DeviceRole(val label: String, val subtitle: String) {
  HUB_J4("Centro Principal (Galaxy J4)", "Recepción, micrófono, SIM y coordinación local"),
  CLIENT_NODE("Dispositivo Acompañante", "Recibe llamadas internas, avisos y comandos")
}

enum class ThemeMode(val label: String) {
  SYSTEM("Sistema"),
  DARK("Oscuro"),
  LIGHT("Claro")
}

enum class HomeMode(val label: String) {
  EN_CASA("En casa"),
  AUSENTE("Ausente"),
  NOCTURNO("Nocturno")
}

enum class FamilyRole(val label: String) {
  ADMIN("Administrador"),
  AUTHORIZED("Miembro autorizado")
}

enum class CommPreference(val label: String) {
  WIFI_CALL("Llamada Wi-Fi interna"),
  LAN_ALERT("Aviso red local"),
  SMS_SIGNAL("Señalización SMS"),
  AUTO_ESCALATE("Wi-Fi + respaldo SMS")
}

enum class AvailabilityStatus(val label: String) {
  DISPONIBLE("Disponible"),
  OCUPADO("Ocupado"),
  NO_MOLESTAR("No molestar"),
  FUERA_DE_CASA("Fuera de casa")
}

enum class PresenceState(val label: String) {
  EN_CASA_WIFI("En casa (Wi-Fi)"),
  CERCA_BLUETOOTH("Cerca (Bluetooth)"),
  POR_HORARIO("Según horario"),
  AUSENTE("Ausente")
}

enum class AudioOutputRoute(val label: String) {
  PHONE_SPEAKER("Altavoz del equipo"),
  EARPIECE("Auricular"),
  BLUETOOTH_SPEAKER("Altavoz Bluetooth")
}

enum class AudioClipCategory(val label: String) {
  SALUDOS("Saludos"),
  DESPEDIDAS("Despedidas"),
  DISPONIBILIDAD("Disponibilidad"),
  AVISOS_VISITA("Avisos de visitas"),
  ESPERA("Espera"),
  PERSONALIZADOS("Personalizados"),
  NOCTURNAS("Nocturnas"),
  ESPECIALES("Especiales")
}

enum class AudioSituation(val label: String) {
  BIENVENIDA_VISITA("Bienvenida de visita"),
  ESPERA_RESPUESTA("Espera de respuesta"),
  NO_DISPONIBLE("No disponible"),
  NOCTURNO("Horario nocturno"),
  DESPEDIDA("Despedida"),
  LLAMADA_ENTRANTE("Timbre llamada interna"),
  ENTREGA_PAQUETE("Paquetería / Mensajería"),
  EMERGENCIA("Situación especial")
}

enum class AudioSelectionMode(val label: String) {
  RANDOM("Aleatorio entre audios"),
  PRIORITY("Prioridad configurada")
}

enum class InternalCallState(val label: String) {
  IDLE("Inactiva"),
  LLAMANDO("Llamando..."),
  CONECTANDO("Conectando..."),
  CONECTADA("Conectada"),
  SIN_RESPUESTA("Sin respuesta"),
  RECHAZADA("Rechazada"),
  FINALIZADA("Finalizada"),
  DISPOSITIVO_DESCONECTADO("Dispositivo desconectado")
}

enum class SmsActionType(val label: String) {
  PLAY_SITUATION_AUDIO("Reproducir audio asignado"),
  NOTIFY_DEVICES("Notificar a dispositivos"),
  OPEN_INTERCOM("Solicitar llamada interna"),
  UPDATE_AVAILABILITY("Actualizar disponibilidad")
}

enum class AutomationTrigger(val label: String) {
  MODO_NOCTURNO("Modo nocturno"),
  MODO_AUSENTE("Modo ausente"),
  MODO_EN_CASA("Modo en casa"),
  HORARIO("Horario programado"),
  DISPONIBILIDAD("Cambio de disponibilidad"),
  DISPOSITIVO_CONECTADO("Dispositivo conectado"),
  VISITA_DETECTADA("Visita detectada"),
  PERSONA_NO_RESPONDE("Persona no responde")
}

enum class AutomationAction(val label: String) {
  REPRODUCIR_AUDIO("Reproducir audio grabado"),
  INICIAR_LLAMADA_INTERNA("Iniciar llamada interna"),
  NOTIFICAR_DISPOSITIVOS("Notificar dispositivos LAN"),
  ENVIAR_SENAL_SMS("Enviar señalización SMS"),
  CAMBIAR_MODO_HOGAR("Cambiar modo del hogar"),
  ENRUNAR_ALTAVOZ_BT("Usar altavoz Bluetooth")
}

enum class EventSeverity(val label: String) {
  INFO("Info"),
  ALERTA("Alerta"),
  ERROR("Error"),
  SEGURIDAD("Seguridad")
}

enum class EventCategory(val label: String) {
  RECEPCION("Recepción"),
  VOZ("Voz"),
  LLAMADA("Llamada"),
  SMS("SMS"),
  RED_LOCAL("Red local"),
  PRESENCIA("Presencia"),
  AUTOMATIZACION("Reglas"),
  BUZON("Buzón"),
  SISTEMA("Sistema")
}
