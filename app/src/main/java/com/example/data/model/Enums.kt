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
  NOCTURNO("Nocturno"),
  PERSONALIZADO("Personalizado")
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

enum class AudioSituation(
  val label: String,
  val suggestedScript: String,
  val defaultCategory: AudioClipCategory,
  val isSpokenReceptionPrompt: Boolean = true
) {
  SALUDO_INICIAL(
    "1. Saludo inicial",
    "Buenas, bienvenido. ¿En qué le podemos ayudar?",
    AudioClipCategory.SALUDOS
  ),
  PREGUNTAR_NECESIDAD(
    "2. Preguntar qué necesita",
    "Dígame qué necesita o a quién viene a ver.",
    AudioClipCategory.SALUDOS
  ),
  SOLICITAR_REPETICION(
    "3. Solicitar que repita",
    "Disculpe, ¿puede repetirlo un poco más despacio?",
    AudioClipCategory.ESPERA
  ),
  PREGUNTAR_A_QUIEN_BUSCA(
    "4. Preguntar a quién busca",
    "¿Con quién desea comunicarse de la casa?",
    AudioClipCategory.AVISOS_VISITA
  ),
  CONFIRMAR_NOMBRE(
    "5. Confirmar que se entendió el nombre",
    "Perfecto, ya localizo a esa persona un momento.",
    AudioClipCategory.AVISOS_VISITA
  ),
  FAMILIAR_NOTIFICADO(
    "6. Avisar que el familiar fue notificado",
    "Ya le avisamos por LIBIAMA, un momento por favor.",
    AudioClipCategory.AVISOS_VISITA
  ),
  FAMILIAR_OCUPADO(
    "7. Informar que está ocupado",
    "Ahora mismo está ocupado, pero ya recibió su aviso.",
    AudioClipCategory.DISPONIBILIDAD
  ),
  ESPERA_RESPUESTA(
    "8. Pedir que espere",
    "Por favor, espere un momento que enseguida le atienden.",
    AudioClipCategory.ESPERA
  ),
  NO_DISPONIBLE(
    "9. Informar que no está disponible",
    "En este momento no se encuentra disponible.",
    AudioClipCategory.DISPONIBILIDAD
  ),
  ENTREGA_PAQUETE(
    "10. Recibir entregas y paquetes",
    "Gracias, ya avisamos para recibir su entrega.",
    AudioClipCategory.AVISOS_VISITA
  ),
  INSTRUCCIONES_PAQUETE(
    "11. Solicitar instrucciones para paquete",
    "No hay quien reciba ahora; por favor deje indicaciones en el buzón.",
    AudioClipCategory.AVISOS_VISITA
  ),
  OFRECER_MENSAJE(
    "12. Ofrecer dejar un mensaje",
    "¿Desea dejar un mensaje escrito o grabado para la familia?",
    AudioClipCategory.PERSONALIZADOS
  ),
  MENSAJE_REGISTRADO(
    "13. Confirmar mensaje registrado",
    "Listo, su mensaje quedó registrado en el buzón.",
    AudioClipCategory.PERSONALIZADOS
  ),
  AVISO_PRIVACIDAD_GRABACION(
    "14. Aviso de privacidad antes de grabar",
    "Si desea grabar audio, confirme en pantalla para autorizar la grabación.",
    AudioClipCategory.ESPECIALES
  ),
  DESPEDIDA(
    "15. Despedida",
    "Gracias por su visita, hasta luego.",
    AudioClipCategory.DESPEDIDAS
  ),
  NOCTURNO(
    "16. Horario nocturno",
    "Buenas noches, la casa está en horario de descanso. Deje un recado si es necesario.",
    AudioClipCategory.NOCTURNAS
  ),
  EMERGENCIA(
    "17. Situación urgente",
    "Entendido, enviando aviso urgente a la familia de inmediato.",
    AudioClipCategory.ESPECIALES
  ),
  ERROR_RECONOCIMIENTO(
    "18. Error de reconocimiento",
    "Disculpe, no pude captar su voz en este momento. Puede usar las opciones en pantalla.",
    AudioClipCategory.ESPECIALES
  ),
  DISPOSITIVO_DESCONECTADO(
    "19. Dispositivo familiar desconectado",
    "El teléfono de esa persona está desconectado; enviaremos el aviso al reconectar.",
    AudioClipCategory.DISPONIBILIDAD
  ),
  PERDIDA_WIFI(
    "20. Pérdida de Wi-Fi",
    "Sin conexión Wi-Fi interna; su recado quedará guardado localmente en el centro.",
    AudioClipCategory.ESPECIALES
  ),
  CENTRO_NO_DISPONIBLE(
    "21. Centro temporalmente no disponible",
    "El asistente está ocupado en una llamada, intente nuevamente en un momento.",
    AudioClipCategory.ESPECIALES
  ),
  LLAMADA_ENTRANTE(
    "Timbre llamada interna",
    "Timbre o melodía para llamadas internas entrantes",
    AudioClipCategory.ESPECIALES,
    isSpokenReceptionPrompt = false
  )
}

enum class AudioSelectionMode(val label: String) {
  RANDOM("Aleatorio sin repetir"),
  SEQUENTIAL("Secuencial"),
  PRIORITY("Prioridad configurada")
}

enum class ReceptionEpisodeState(val label: String) {
  IDLE("En reposo"),
  VISIT_DETECTED("Visita detectada"),
  GREETING_PLAYING("Reproduciendo saludo"),
  LISTENING("Escuchando petición"),
  UNDERSTANDING("Analizando intención"),
  ASKING_CLARIFICATION("Pidiendo aclaración"),
  VISITOR_IDENTIFIED("Visitante identificado"),
  RESIDENT_RESOLVED("Familiar localizado"),
  NOTIFYING_RESIDENT("Enviando aviso"),
  WAITING_FOR_RESIDENT("Esperando respuesta"),
  MESSAGE_CAPTURE("Capturando mensaje"),
  MESSAGE_SAVED("Mensaje guardado"),
  VISIT_COMPLETED("Visita finalizada"),
  NEEDS_ATTENTION("Requiere revisión"),
  CANCELLED("Cancelado")
}

enum class VisitorIntent(val label: String) {
  SOLICITAR_PERSONA("Solicita persona"),
  PREGUNTAR_DISPONIBILIDAD("Consulta disponibilidad"),
  ENTREGA_PAQUETE("Entrega o paquete"),
  DEJAR_MENSAJE("Dejar mensaje"),
  AVISAR_A_PERSONA("Avisar llegada"),
  SOLICITAR_ESPERA("Acepta esperar"),
  RECHAZAR_ESPERA("No espera / se retira"),
  DESPEDIDA("Despedida"),
  SALUDO("Saludo"),
  REPETIR_PREGUNTA("Pide repetir"),
  SOLICITAR_LLAMADA("Solicita llamada interna"),
  URGENCIA("Situación urgente"),
  OTRO_MOTIVO("Otro motivo"),
  NO_ENTENDIDO("No entendido")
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
  MODO_PERSONALIZADO("Modo personalizado"),
  HORARIO("Horario programado"),
  DISPONIBILIDAD("Cambio de disponibilidad"),
  DISPOSITIVO_CONECTADO("Dispositivo conectado"),
  VISITA_DETECTADA("Visita detectada"),
  INTENCION_CLASIFICADA("Intención clasificada"),
  FAMILIAR_RESUELTO("Familiar resuelto"),
  AVISO_ENTREGADO("Aviso entregado"),
  PERSONA_NO_RESPONDE("Persona no responde"),
  MENSAJE_GUARDADO("Mensaje guardado"),
  VISITA_FINALIZADA("Visita finalizada"),
  CODIGO_SMS_RECIBIDO("Código SMS recibido")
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

enum class NotificationOrigin(val label: String) {
  RECEPCION("Recepción"),
  LLAMADA("Llamada"),
  SMS("SMS"),
  BLUETOOTH("Bluetooth"),
  WIFI("Wi-Fi"),
  AUTOMATIZACION("Automatización"),
  SISTEMA("Sistema")
}

enum class NotificationPriority(val label: String) {
  BAJA("Baja"),
  NORMAL("Normal"),
  ALTA("Alta"),
  URGENTE("Urgente")
}

enum class DeliveryState(val label: String) {
  CREADO("Creado localmente"),
  ENVIADO_LAN("Enviado por LAN"),
  RECIBIDO_DISPOSITIVO("Confirmado por dispositivo"),
  MOSTRADO_ANDROID("Mostrado en Android"),
  LEIDO("Leído"),
  ATENDIDO("Atendido"),
  FALLIDO("Fallido"),
  CADUCADO("Caducado")
}
