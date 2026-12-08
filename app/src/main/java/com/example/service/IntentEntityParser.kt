package com.example.service

import com.example.data.db.PhraseTriggerEntity
import com.example.data.db.ResidentEntity
import com.example.data.model.AudioSituation
import com.example.data.model.VisitorIntent
import java.text.Normalizer

data class ParsedVisitorUtterance(
  val rawTranscript: String,
  val normalizedText: String,
  val intent: VisitorIntent,
  val intentConfidence: Float,
  val entityConfidence: Float,
  val requestedResident: ResidentEntity? = null,
  val ambiguousResidents: List<ResidentEntity> = emptyList(),
  val needsResidentClarification: Boolean = false,
  val visitorName: String? = null,
  val deliveryType: String? = null,
  val extractedMessageBody: String? = null,
  val matchedPhraseTrigger: PhraseTriggerEntity? = null,
  val suggestedSituation: AudioSituation = AudioSituation.SALUDO_INICIAL,
  val decisionReason: String = ""
)

/**
 * Pure Kotlin Spanish + Cuban/Caribbean NLU parser.
 * Classifies 14 VisitorIntents, detects negations, avoids false triggers on casual mentions,
 * flags ambiguous resident names without guessing, and never fabricates unknown visitor names.
 */
object IntentEntityParser {

  private val urgencyKeywords = listOf(
    "emergencia", "urgencia", "urgente", "auxilio", "socorro", "ayuda rapida",
    "llama una ambulancia", "ambulancia", "medico", "accidente", "incendio", "fuego",
    "se siente mal", "desmayo", "robo", "ladron", "policia", "grave",
    "es cosa seria", "apuro grande", "ahora mismo por favor"
  )

  private val packageKeywords = listOf(
    "paquete", "paquetico", "entrega", "encomienda", "mensajeria", "mensajero",
    "correo", "envio", "repartidor", "domicilio", "mandado", "encargo",
    "traigo algo", "traigo un", "traigo una", "le mandaron", "vengo a dejar",
    "vengo a entregar", "caja", "sobre", "correspondencia", "factura", "recibo",
    "mercancia", "bulto", "pedido", "compra"
  )

  private val callRequestKeywords = listOf(
    "llamalo", "llamala", "llamame a", "puede llamarlo", "puedes llamar a",
    "comunicarme con", "comunicame con", "marcale", "marcarle", "ponme con",
    "quiero hablar por telefono", "pasame la llamada", "llamada interna",
    "timbrale", "timbrarle", "avisale por telefono", "conectar con"
  )

  private val waitAcceptKeywords = listOf(
    "si espero", "espero aqui", "aqui espero", "yo espero", "esta bien espero",
    "no hay problema", "con calma", "me quedo esperando", "aguanto un momento",
    "claro que si", "dale yo espero", "si como no", "perfecto espero",
    "no tengo apuro", "no tengo prisa", "no llevo prisa", "sin problema", "espero afuera"
  )

  private val waitRejectKeywords = listOf(
    "no puedo esperar", "ya no espero", "no espero", "estoy apurado",
    "estoy apurao", "me da tiempo", "tengo mucha prisa",
    "despues paso", "vengo mas tarde", "regreso luego", "paso otro dia",
    "mejor despues", "me tengo que ir", "no importa despues"
  )

  private val goodbyeKeywords = listOf(
    "adios", "hasta luego", "nos vemos", "chao", "me voy", "ya me voy",
    "me retiro", "muchas gracias hasta luego", "que tenga buen dia",
    "que pasen buenas", "pasen buen dia", "buenas noches me retiro",
    "listo gracias me voy", "listo entonces gracias"
  )

  private val leaveMessageKeywords = listOf(
    "dejar un mensaje", "dejarle un mensaje", "dejar recado", "dejarle un recado",
    "un recado para", "dile que", "digale que", "avisale que vine",
    "quiero dejar dicho", "anota ahi", "apunta esto", "grabame un mensaje",
    "dejar nota", "mandale decir", "quiero dejar dicho", "dejo un mensaje"
  )

  private val repeatKeywords = listOf(
    "repite", "repiteme", "como dijo", "como dijiste", "no escuche",
    "no te oigo", "no entendi", "otra vez", "mas despacio", "mande", "que dijo",
    "puedes repetir", "no capte", "habla mas alto"
  )

  private val availabilityKeywords = listOf(
    "esta en la casa", "se encuentra", "esta ahi", "vino ya", "llego ya",
    "esta ocupado", "esta disponible", "puede salir", "podra salir", "salio",
    "hay alguien en casa", "esta despierto", "todavia esta"
  )

  private val askPersonKeywords = listOf(
    "busco a", "vengo a ver a", "vengo por", "quiero ver a", "hablar con",
    "preguntando por", "necesito a", "esta ", "se encuentra ", "podria ver a",
    "trato con", "es con ", "con permiso busco a"
  )

  private val notifyArrivalKeywords = listOf(
    "avisale a", "dile a", "digale a", "avisar a", "que llegue",
    "estoy aqui", "ya llegue", "dile que soy", "avisale que estoy",
    "toca a ", "avisa adentro", "di que vine"
  )

  private val greetingKeywords = listOf(
    "hola", "hola senora", "hola senor", "hola muchacho", "hola joven",
    "buenos dias", "buen dia", "buenas tardes", "buenas noches", "buenas",
    "buenas senora", "buenas senor", "buenas muchacho", "buenas familia",
    "que tal", "como esta", "como estan", "con permiso", "permiso", "oiga",
    "disculpe", "saludos", "que bola", "como andan", "alguien ahi",
    "hay alguien", "hay alguien en casa", "se puede", "me escucha",
    "quien esta ahi", "estoy en la puerta", "vengo a ver a alguien",
    "libiama", "libiana", "libana", "libiama hola", "libiana hola", "libana hola"
  )

  private val deliveryTypeMap = mapOf(
    "paquete" to "Paquete",
    "paquetico" to "Paquete",
    "caja" to "Caja / bulto",
    "sobre" to "Sobre / documento",
    "documento" to "Documento",
    "factura" to "Factura / recibo",
    "recibo" to "Recibo",
    "comida" to "Comida / domicilio",
    "domicilio" to "Domicilio",
    "compra" to "Compra",
    "mandado" to "Mandado / encargo",
    "encargo" to "Encargo",
    "correo" to "Correo",
    "pedido" to "Pedido"
  )

  fun parse(
    transcript: String,
    phrases: List<PhraseTriggerEntity>,
    residents: List<ResidentEntity>
  ): ParsedVisitorUtterance {
    val norm = normalize(transcript)
    if (norm.isBlank()) {
      return ParsedVisitorUtterance(
        rawTranscript = transcript,
        normalizedText = "",
        intent = VisitorIntent.NO_ENTENDIDO,
        intentConfidence = 0f,
        entityConfidence = 0f,
        suggestedSituation = AudioSituation.SOLICITAR_REPETICION,
        decisionReason = "Transcripción vacía o inaudible"
      )
    }

    val visitorName = extractVisitorName(transcript, norm)
    val deliveryType = deliveryTypeMap.entries.firstOrNull { containsWholeWordOrPhrase(norm, it.key) }?.value

    // Custom user-configured PhraseTriggers
    val customHit = phrases.firstOrNull { trigger ->
      trigger.isEnabled && normalize(trigger.phrase).let { p -> p.length >= 3 && norm.contains(p) }
    }

    // Resident resolution with casual mention check ("de parte de X", "me mandó X") and ambiguity guard
    val (resolvedResident, ambiguousList, entityConf, entityReason) = resolveResidentEntity(norm, residents, customHit)

    val negatedUrgency = containsNegatedPhrase(norm, listOf("no es urgente", "no es emergencia", "sin apuro", "nada urgente"))
    val negatedPrisa = containsNegatedPhrase(norm, listOf("no tengo prisa", "no llevo prisa"))
    val negatedWait = containsPhraseAny(norm, waitRejectKeywords) ||
      (!negatedPrisa && (containsPhraseAny(norm, listOf("tengo prisa", "llevo prisa", "no me da tiempo")))) ||
      containsNegatedPhrase(norm, listOf("no espero", "no puedo esperar", "no me puedo quedar"))
    val negatedMessage = containsNegatedPhrase(norm, listOf("no quiero dejar mensaje", "no dejo recado", "sin mensaje"))
    val negatedCall = containsNegatedPhrase(norm, listOf("no lo llames", "no la llames", "no hace falta llamar", "no necesito llamada"))

    var detectedIntent: VisitorIntent
    var intentConf: Float
    var situation: AudioSituation
    var reason: String

    when {
      !negatedUrgency && containsPhraseAny(norm, urgencyKeywords) -> {
        detectedIntent = VisitorIntent.URGENCIA
        intentConf = 0.94f
        situation = AudioSituation.EMERGENCIA
        reason = "Palabras de urgencia detectadas"
      }
      customHit != null -> {
        detectedIntent = mapLegacyIntentGroup(customHit.intentGroup)
        intentConf = 0.90f
        situation = customHit.situation
        reason = "Frase configurada: \"${customHit.phrase}\""
      }
      containsPhraseAny(norm, repeatKeywords) -> {
        detectedIntent = VisitorIntent.REPETIR_PREGUNTA
        intentConf = 0.88f
        situation = AudioSituation.PREGUNTAR_NECESIDAD
        reason = "Visitante pide repetir o aclarar"
      }
      negatedWait -> {
        detectedIntent = VisitorIntent.RECHAZAR_ESPERA
        intentConf = 0.87f
        situation = AudioSituation.OFRECER_MENSAJE
        reason = "Visitante indica que no puede esperar"
      }
      containsPhraseAny(norm, goodbyeKeywords) -> {
        detectedIntent = VisitorIntent.DESPEDIDA
        intentConf = 0.89f
        situation = AudioSituation.DESPEDIDA
        reason = "Frase de despedida"
      }
      containsPhraseAny(norm, listOf("dile que soy", "avisale que estoy", "digale que llegue")) -> {
        detectedIntent = VisitorIntent.AVISAR_A_PERSONA
        intentConf = 0.85f
        situation = if (resolvedResident != null) AudioSituation.FAMILIAR_NOTIFICADO else AudioSituation.PREGUNTAR_A_QUIEN_BUSCA
        reason = "Visitante pide avisar de su llegada"
      }
      !negatedMessage && containsPhraseAny(norm, leaveMessageKeywords) -> {
        detectedIntent = VisitorIntent.DEJAR_MENSAJE
        intentConf = 0.86f
        situation = AudioSituation.MENSAJE_REGISTRADO
        reason = "Solicitud de dejar mensaje o recado"
      }
      containsPhraseAny(norm, packageKeywords) -> {
        detectedIntent = VisitorIntent.ENTREGA_PAQUETE
        intentConf = 0.88f
        situation = AudioSituation.ENTREGA_PAQUETE
        reason = "Entrega, encargo o paquete detectado"
      }
      !negatedCall && containsPhraseAny(norm, callRequestKeywords) -> {
        detectedIntent = VisitorIntent.SOLICITAR_LLAMADA
        intentConf = 0.86f
        situation = if (resolvedResident != null) AudioSituation.CONFIRMAR_NOMBRE else AudioSituation.PREGUNTAR_A_QUIEN_BUSCA
        reason = "Visitante solicita llamada interna"
      }
      containsPhraseAny(norm, waitAcceptKeywords) -> {
        detectedIntent = VisitorIntent.SOLICITAR_ESPERA
        intentConf = 0.84f
        situation = AudioSituation.ESPERA_RESPUESTA
        reason = "Visitante confirma que puede esperar"
      }
      containsPhraseAny(norm, notifyArrivalKeywords) -> {
        detectedIntent = VisitorIntent.AVISAR_A_PERSONA
        intentConf = 0.84f
        situation = if (resolvedResident != null) AudioSituation.FAMILIAR_NOTIFICADO else AudioSituation.PREGUNTAR_A_QUIEN_BUSCA
        reason = "Visitante pide avisar de su llegada"
      }
      containsPhraseAny(norm, availabilityKeywords) -> {
        detectedIntent = VisitorIntent.PREGUNTAR_DISPONIBILIDAD
        intentConf = 0.82f
        situation = if (resolvedResident != null) AudioSituation.CONFIRMAR_NOMBRE else AudioSituation.PREGUNTAR_A_QUIEN_BUSCA
        reason = "Consulta sobre presencia o disponibilidad"
      }
      containsPhraseAny(norm, askPersonKeywords) || resolvedResident != null || ambiguousList.isNotEmpty() -> {
        detectedIntent = VisitorIntent.SOLICITAR_PERSONA
        intentConf = if (resolvedResident != null) 0.85f else 0.72f
        situation = when {
          ambiguousList.size > 1 -> AudioSituation.PREGUNTAR_A_QUIEN_BUSCA
          resolvedResident != null -> AudioSituation.CONFIRMAR_NOMBRE
          else -> AudioSituation.PREGUNTAR_A_QUIEN_BUSCA
        }
        reason = entityReason.ifBlank { "Solicitud de persona en la casa" }
      }
      containsPhraseAny(norm, greetingKeywords) -> {
        detectedIntent = VisitorIntent.SALUDO
        intentConf = 0.80f
        situation = AudioSituation.PREGUNTAR_NECESIDAD
        reason = "Saludo inicial del visitante"
      }
      norm.split(" ").count { it.length >= 2 } >= 3 -> {
        detectedIntent = VisitorIntent.OTRO_MOTIVO
        intentConf = 0.52f
        situation = AudioSituation.OFRECER_MENSAJE
        reason = "Motivo libre capturado sin intención predefinida exacta"
      }
      else -> {
        detectedIntent = VisitorIntent.NO_ENTENDIDO
        intentConf = 0.25f
        situation = AudioSituation.SOLICITAR_REPETICION
        reason = "Frase corta o ambigua"
      }
    }

    val messageBody = if (detectedIntent == VisitorIntent.DEJAR_MENSAJE || detectedIntent == VisitorIntent.OTRO_MOTIVO) {
      transcript.trim()
    } else null

    return ParsedVisitorUtterance(
      rawTranscript = transcript,
      normalizedText = norm,
      intent = detectedIntent,
      intentConfidence = intentConf,
      entityConfidence = entityConf,
      requestedResident = resolvedResident,
      ambiguousResidents = ambiguousList,
      needsResidentClarification = ambiguousList.size > 1,
      visitorName = visitorName,
      deliveryType = deliveryType,
      extractedMessageBody = messageBody,
      matchedPhraseTrigger = customHit,
      suggestedSituation = situation,
      decisionReason = listOfNotNull(reason, entityReason.takeIf { it.isNotBlank() }).joinToString(" • ")
    )
  }

  private data class ResidentResolution(
    val resident: ResidentEntity?,
    val ambiguous: List<ResidentEntity>,
    val confidence: Float,
    val reason: String
  )

  private fun resolveResidentEntity(
    norm: String,
    residents: List<ResidentEntity>,
    customHit: PhraseTriggerEntity?
  ): ResidentResolution {
    if (residents.isEmpty()) {
      return ResidentResolution(null, emptyList(), 0f, "")
    }

    // Check if the only name mention appears right after sender/visitor markers ("de parte de Carlos", "me mando Carlos")
    val senderMentionPrefix = Regex("(?:de parte de|me mando|manda|envia|soy|me llamo)\\s+([a-zñ]{3,20})")
    val senderMatchedTokens = senderMentionPrefix.findAll(norm).map { it.groupValues[1] }.toSet()

    val scored = mutableListOf<Pair<ResidentEntity, Float>>()
    for (res in residents) {
      val fullName = normalize(res.name)
      val firstName = fullName.split(" ").firstOrNull().orEmpty()
      val aliases = res.voiceAliases.split(",").map { normalize(it) }.filter { it.length >= 3 }

      var score = 0f
      if (fullName.length >= 3 && containsWholeWordOrPhrase(norm, fullName)) {
        score = 0.96f
      } else if (aliases.any { containsWholeWordOrPhrase(norm, it) }) {
        score = 0.90f
      } else if (firstName.length >= 3 && containsWholeWordOrPhrase(norm, firstName)) {
        // Ignore if this firstName only appeared in a casual sender/visitor intro ("de parte de Carlos")
        // unless another solicitation phrase explicitly asks for that same name
        val askedForFirstName = listOf("busco a $firstName", "para $firstName", "ver a $firstName", "hablar con $firstName", "dile a $firstName", "avisale a $firstName", "esta $firstName", "llamame a $firstName")
          .any { norm.contains(it) }
        if (firstName !in senderMatchedTokens || askedForFirstName) {
          score = 0.78f
        }
      }

      if (score > 0f) scored.add(res to score)
    }

    if (scored.isEmpty()) {
      val phraseTarget = customHit?.targetResidentId?.let { id -> residents.firstOrNull { it.id == id } }
      return if (phraseTarget != null) {
        ResidentResolution(phraseTarget, emptyList(), 0.85f, "Residente vinculado a frase")
      } else {
        ResidentResolution(null, emptyList(), 0f, "")
      }
    }

    val sorted = scored.sortedByDescending { it.second }
    val topScore = sorted.first().second
    val tiedTop = sorted.filter { (topScore - it.second) <= 0.08f }.map { it.first }

    return if (tiedTop.size > 1) {
      ResidentResolution(
        resident = null,
        ambiguous = tiedTop,
        confidence = 0.42f,
        reason = "Coincidencia ambigua entre: ${tiedTop.joinToString(", ") { it.name }}"
      )
    } else {
      val winner = sorted.first().first
      ResidentResolution(
        resident = winner,
        ambiguous = emptyList(),
        confidence = topScore,
        reason = "Residente identificado: ${winner.name}"
      )
    }
  }

  private fun extractVisitorName(rawTranscript: String, norm: String): String? {
    val patterns = listOf(
      Regex("(?:yo\\s+)?soy\\s+([a-záéíóúñ]+(?:\\s+[a-záéíóúñ]+)?)", RegexOption.IGNORE_CASE),
      Regex("me\\s+llamo\\s+([a-záéíóúñ]+(?:\\s+[a-záéíóúñ]+)?)", RegexOption.IGNORE_CASE),
      Regex("mi\\s+nombre\\s+es\\s+([a-záéíóúñ]+(?:\\s+[a-záéíóúñ]+)?)", RegexOption.IGNORE_CASE),
      Regex("dile\\s+que\\s+(?:es|vino)\\s+([a-záéíóúñ]+)", RegexOption.IGNORE_CASE)
    )
    val stopWords = setOf(
      "el", "la", "un", "una", "mensajero", "repartidor", "vecino", "amigo",
      "yo", "aqui", "quien", "nada", "solo", "urgente", "visita"
    )
    val trailingStopWords = setOf(
      "y", "e", "o", "de", "del", "para", "por", "con", "que", "vengo", "traigo",
      "busco", "necesito", "quiero", "tengo", "su", "mi", "el", "la", "un", "una"
    )
    for (regex in patterns) {
      val match = regex.find(rawTranscript) ?: continue
      val candidate = match.groupValues[1].trim()
      val words = candidate.split(Regex("\\s+")).filter { it.isNotBlank() }
      val firstWord = normalize(words.firstOrNull().orEmpty())
      if (firstWord.length >= 3 && firstWord !in stopWords) {
        val cleanWords = buildList {
          add(words.first())
          val second = words.getOrNull(1)
          if (second != null && normalize(second).length >= 3 && normalize(second) !in trailingStopWords) {
            add(second)
          }
        }
        return cleanWords.joinToString(" ") { w ->
          w.replaceFirstChar { it.uppercase() }
        }
      }
    }
    return null
  }

  private fun containsPhraseAny(norm: String, phrases: List<String>): Boolean =
    phrases.any { phrase -> containsWholeWordOrPhrase(norm, phrase) }

  private fun containsWholeWordOrPhrase(norm: String, phrase: String): Boolean {
    val clean = phrase.trim()
    if (clean.isEmpty()) return false
    val escaped = Regex.escape(clean)
    return Regex("(^|\\s)$escaped(\\s|$|,|\\.|\\?|!)").containsMatchIn(norm)
  }

  private fun containsNegatedPhrase(norm: String, negatedPatterns: List<String>): Boolean =
    negatedPatterns.any { norm.contains(it) }

  private fun mapLegacyIntentGroup(group: String): VisitorIntent {
    return runCatching { VisitorIntent.valueOf(group.uppercase()) }.getOrElse {
      when {
        group.contains("PAQUETE") -> VisitorIntent.ENTREGA_PAQUETE
        group.contains("URGENCIA") -> VisitorIntent.URGENCIA
        group.contains("DESPEDIDA") -> VisitorIntent.DESPEDIDA
        group.contains("LLAMADA") -> VisitorIntent.SOLICITAR_LLAMADA
        group.contains("MENSAJE") -> VisitorIntent.DEJAR_MENSAJE
        group.contains("ESPERA") -> VisitorIntent.SOLICITAR_ESPERA
        else -> VisitorIntent.SOLICITAR_PERSONA
      }
    }
  }

  fun normalize(text: String): String {
    val decomposed = Normalizer.normalize(text.lowercase().trim(), Normalizer.Form.NFD)
    return decomposed
      .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
      .replace(Regex("[^a-z0-9ñ\\s]"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
  }
}
