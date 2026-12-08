package com.example

import com.example.data.db.ResidentEntity
import com.example.data.model.VisitorIntent
import com.example.service.IntentEntityParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentEntityParserTest {

  private val marta = ResidentEntity(
    id = 1L,
    name = "Marta López",
    roleLabel = "Mamá",
    phoneNumber = "+5355551111",
    voiceAliases = "Martita, señora Marta"
  )
  private val carlosPerez = ResidentEntity(
    id = 2L,
    name = "Carlos Pérez",
    roleLabel = "Papá",
    phoneNumber = "+5355552222",
    voiceAliases = "Carlitos"
  )
  private val carlosAlberto = ResidentEntity(
    id = 3L,
    name = "Carlos Alberto",
    roleLabel = "Hermano",
    phoneNumber = "+5355553333",
    voiceAliases = "Alberto"
  )

  private val residents = listOf(marta, carlosPerez, carlosAlberto)

  private fun assertAllVariants(intent: VisitorIntent, phrases: List<String>) {
    assertTrue("Expected at least 30 variants for $intent, got ${phrases.size}", phrases.size >= 30)
    phrases.forEach { text ->
      val parsed = IntentEntityParser.parse(text, emptyList(), residents)
      assertEquals("Failed on utterance: '$text'", intent, parsed.intent)
    }
  }

  @Test
  fun solicitarPersona_atLeast30VariantsIncludingCubanIdioms() {
    val variants = listOf(
      "Busco a Marta por favor",
      "Vengo a ver a Marta López",
      "Quiero ver a Martita",
      "Necesito hablar con Alberto",
      "Preguntando por señora Marta",
      "Necesito a Carlitos un momento",
      "Podría ver a Marta",
      "Tengo trato con Carlos Pérez",
      "Con permiso busco a Alberto",
      "Vengo por Marta López",
      "Es con Carlitos por el trabajo",
      "Disculpe, busco a Carlos Alberto",
      "Oiga, vengo a ver a señora Marta",
      "Buenas, hablar con Marta por favor",
      "Estoy preguntando por Carlitos",
      "Vengo a ver a Alberto",
      "Necesito hablar con Marta López",
      "Busco a Carlos Pérez de la casa",
      "Con permiso quiero ver a Carlitos",
      "Buenas tardes busco a Martita",
      "Vengo por Alberto un minutico",
      "Podría ver a Carlos Pérez",
      "Necesito a señora Marta afuera",
      "Es con Marta López el asunto",
      "Hola busco a Alberto por favor",
      "Quiero ver a Carlos Alberto hoy",
      "Disculpe vengo a ver a Carlitos",
      "Preguntando por Carlos Pérez",
      "Trato con Marta López",
      "Con permiso, busco a Carlitos"
    )
    assertAllVariants(VisitorIntent.SOLICITAR_PERSONA, variants)
  }

  @Test
  fun preguntarDisponibilidad_atLeast30Variants() {
    val variants = listOf(
      "Está en la casa Marta",
      "Se encuentra Carlos Pérez",
      "Está ahí Martita",
      "Vino ya Alberto",
      "Llegó ya Carlitos",
      "Está ocupado Carlos Pérez",
      "Está disponible Marta López",
      "Puede salir Alberto ahora",
      "Salió señora Marta",
      "Hay alguien en casa que atienda",
      "Está despierto Carlitos",
      "Todavía está Marta en casa",
      "Buenas, se encuentra alguien adentro",
      "Dígame si está en la casa Alberto",
      "Sabe si llegó ya Marta",
      "Podrá salir Carlitos",
      "Se encuentra señora Marta",
      "Está disponible Alberto hoy",
      "Vino ya Carlos Pérez del trabajo",
      "Está ahí alguien por favor",
      "Todavía está Carlitos aquí",
      "Está ocupado Alberto en este momento",
      "Se encuentra Martita por acá",
      "Salió Carlos Alberto temprano",
      "Está despierto ya Alberto",
      "Buenas, hay alguien en casa ahora",
      "Llego ya señora Marta",
      "Puede salir Marta un segundo",
      "Está en la casa Carlos Alberto",
      "Todavía está Carlos Pérez"
    )
    assertAllVariants(VisitorIntent.PREGUNTAR_DISPONIBILIDAD, variants)
  }

  @Test
  fun entregaPaquete_atLeast30VariantsIncludingCubanIdioms() {
    val variants = listOf(
      "Traigo un paquete para Marta",
      "Vengo con un paquetico para la casa",
      "Es una entrega de mensajería",
      "Traigo una encomienda",
      "Soy el mensajero del correo",
      "Vengo con un envío para Alberto",
      "Soy repartidor con un domicilio",
      "Les traigo un mandado",
      "Vengo a dejar un encargo",
      "Traigo algo para señora Marta",
      "Vengo a entregar una caja",
      "Traigo un sobre importante",
      "Es correspondencia de la oficina",
      "Traigo la factura de la luz",
      "Vengo a dejar un recibo",
      "Traigo una mercancía encargada",
      "Aquí tienen un bulto",
      "Llegó el pedido que hicieron",
      "Traigo la compra del mercado",
      "Vengo a entregar un paquete de tienda",
      "Un paquetico que me dieron para Martita",
      "Traigo un encargo de la bodega",
      "Soy el repartidor del domicilio",
      "Vengo a dejar una caja grande",
      "Traigo un sobre para Carlos Pérez",
      "Correo certificado para Alberto",
      "Pedido de comida a domicilio",
      "Traigo el recibo del agua",
      "Mensajería local con envío",
      "Vengo a dejar un mandado urgente no es emergencia pero es comida"
    )
    assertAllVariants(VisitorIntent.ENTREGA_PAQUETE, variants)
  }

  @Test
  fun dejarMensaje_atLeast30Variants() {
    val variants = listOf(
      "Quiero dejar un mensaje para Marta",
      "Vengo a dejarle un mensaje a Alberto",
      "Puedo dejar recado por favor",
      "Quiero dejarle un recado a Carlitos",
      "Tengo un recado para señora Marta",
      "Dile que pasé hoy temprano",
      "Dígale que vine por los papeles",
      "Avísale que vine a buscarlo",
      "Quiero dejar dicho que regreso mañana",
      "Anota ahí mi número de teléfono",
      "Apunta esto para Carlos Pérez",
      "Grábame un mensaje para Martita",
      "Quiero dejar nota en el buzón",
      "Mándale decir que ya pagué",
      "Dejo un mensaje para cuando llegue",
      "Por favor dígale que pasé a saludar",
      "Dile que lo espero en la esquina",
      "Quiero dejar un mensaje corto",
      "Anota ahí que vino el técnico",
      "Apunta esto por favor para Alberto",
      "Dejar recado para la familia",
      "Dejarle un mensaje a Carlos Alberto",
      "Mándale decir que todo salió bien",
      "Quiero dejar dicho a Marta",
      "Dejar nota para cuando regrese",
      "Grábame un mensaje de voz",
      "Avísale que vine con la llave",
      "Un recado para Carlos Pérez por favor",
      "Dígale que llamo luego",
      "Dejo un mensaje escrito aquí"
    )
    assertAllVariants(VisitorIntent.DEJAR_MENSAJE, variants)
  }

  @Test
  fun avisarAPersona_atLeast30Variants() {
    val variants = listOf(
      "Avísale a Marta que estoy afuera",
      "Dile a Alberto que ya llegué",
      "Dígale a señora Marta por favor",
      "Vengo a avisar a Carlitos",
      "Avise que llegué temprano",
      "Ya estoy aquí esperando en la puerta",
      "Ya llegué para la reunión",
      "Dile que soy el vecino de al lado",
      "Avísale que estoy afuera ahora",
      "Toca a Alberto en su cuarto",
      "Avisa adentro por favor",
      "Di que vine a verlos",
      "Avísale a Martita de mi llegada",
      "Dile a Carlos Pérez que bajé",
      "Dígale a Carlos Alberto que llegué",
      "Estoy aquí en el portal",
      "Ya llegué como acordamos",
      "Avisa adentro que hay gente",
      "Di que vine por la mañana",
      "Toca a Marta un momento",
      "Avísale que estoy aquí en el portón",
      "Dile que soy Luis su primo",
      "Dígale a Alberto si puede bajar",
      "Vengo a avisar a señora Marta",
      "Estoy aquí desde hace un ratico",
      "Ya llegué para recoger eso",
      "Avísale a Carlitos que estoy abajo",
      "Di que vine a traer las llaves",
      "Toca a señora Marta por favor",
      "Avisa adentro que llegamos ya"
    )
    assertAllVariants(VisitorIntent.AVISAR_A_PERSONA, variants)
  }

  @Test
  fun solicitarEspera_atLeast30Variants() {
    val variants = listOf(
      "Sí espero gracias",
      "Espero aquí afuera",
      "Aquí espero sentado",
      "Yo espero sin problema",
      "Está bien espero un ratico",
      "No hay problema por esperar",
      "Con calma que no llevo prisa",
      "Me quedo esperando un momento",
      "Aguanto un momento más",
      "Claro que sí aquí me quedo",
      "Dale yo espero afuera",
      "Sí como no, aquí aguardo",
      "Perfecto espero un minutico",
      "No tengo apuro hoy",
      "Sin problema espero aquí",
      "Espero afuera en la sombra",
      "Dale pues yo espero",
      "Claro que sí aguanto un momento",
      "Está bien espero hasta que salga",
      "Sí espero todo bien",
      "Aquí espero con calma",
      "No hay problema me quedo esperando",
      "Aguanto un momento aquí",
      "No tengo apuro ningún",
      "Sin problema, aquí espero",
      "Espero afuera tranquilamente",
      "Sí como no, yo espero",
      "Perfecto espero gracias",
      "Dale yo espero tranquilo",
      "Me quedo esperando en el portal"
    )
    assertAllVariants(VisitorIntent.SOLICITAR_ESPERA, variants)
  }

  @Test
  fun rechazarEspera_atLeast30Variants() {
    val variants = listOf(
      "No puedo esperar más",
      "Ya no espero gracias",
      "No espero porque voy tarde",
      "Estoy apurado ahora mismo",
      "Estoy apurao compadre",
      "Tengo prisa y debo irme",
      "Llevo prisa para el trabajo",
      "No me da tiempo a esperar",
      "Después paso con más calma",
      "Vengo más tarde si acaso",
      "Regreso luego por la tarde",
      "Paso otro día mejor",
      "Mejor después nos vemos",
      "Me tengo que ir ya",
      "No importa después vuelvo",
      "Disculpe pero no puedo esperar",
      "Voy saliendo porque tengo prisa",
      "Estoy apurao y sigo camino",
      "Ya no espero más rato",
      "Paso otro día cuando estén",
      "Me tengo que ir ahora",
      "No me da tiempo hoy",
      "Llevo prisa mejor después",
      "Regreso luego sin falta",
      "Vengo más tarde gracias",
      "No espero esta vez",
      "Estoy apurado lo siento",
      "No me puedo quedar mucho rato",
      "Después paso por acá",
      "No importa después regreso"
    )
    assertAllVariants(VisitorIntent.RECHAZAR_ESPERA, variants)
  }

  @Test
  fun despedida_atLeast30Variants() {
    val variants = listOf(
      "Adiós muchas gracias",
      "Hasta luego que esté bien",
      "Nos vemos mañana",
      "Chao nos vemos",
      "Me voy ya gracias",
      "Ya me voy cuídense",
      "Me retiro por hoy",
      "Muchas gracias hasta luego",
      "Que tenga buen día",
      "Que pasen buenas tardes",
      "Pasen buen día todos",
      "Buenas noches me retiro",
      "Listo gracias me voy",
      "Listo entonces gracias por todo",
      "Hasta luego familia",
      "Adiós señores",
      "Nos vemos pronto",
      "Chao gracias por atender",
      "Me voy entonces",
      "Ya me voy que tenga buen día",
      "Me retiro muy amable",
      "Que pasen buenas noches",
      "Pasen buen día cuídense",
      "Listo gracias adiós",
      "Listo entonces gracias hasta luego",
      "Muchas gracias nos vemos",
      "Chao que estén muy bien",
      "Buenas noches me retiro ya",
      "Adiós hasta luego",
      "Me voy por hoy muchas gracias"
    )
    assertAllVariants(VisitorIntent.DESPEDIDA, variants)
  }

  @Test
  fun saludo_atLeast30VariantsIncludingCubanIdioms() {
    val variants = listOf(
      "Hola qué tal",
      "Buenos días",
      "Buenas tardes",
      "Buenas noches",
      "Buenas",
      "Con permiso",
      "Permiso por favor",
      "Oiga por favor",
      "Disculpe un momento",
      "Saludos a todos",
      "Qué bolá",
      "Cómo andan por acá",
      "Alguien ahí",
      "Hay alguien",
      "Hola buenas",
      "Buenos días por la mañana",
      "Buenas tardes familia",
      "Buenas noches vecino",
      "Hola cómo andan",
      "Con permiso buenas",
      "Qué bolá mi gente",
      "Saludos buenos días",
      "Oiga disculpe",
      "Hay alguien por favor",
      "Alguien ahí adentro",
      "Hola saludos",
      "Permiso buenas tardes",
      "Disculpe buenas",
      "Buenas cómo andan",
      "Hola buenas noches"
    )
    assertAllVariants(VisitorIntent.SALUDO, variants)
  }

  @Test
  fun solicitarLlamada_atLeast30Variants() {
    val variants = listOf(
      "Llámalo por teléfono por favor",
      "Llámala un momentico",
      "Llámame a Marta",
      "Puede llamarlo ahora",
      "Puedes llamar a Alberto",
      "Quiero comunicarme con Carlos Pérez",
      "Comunícame con Martita",
      "Márcale al celular",
      "Pueden marcarle a señora Marta",
      "Ponme con Carlitos por favor",
      "Quiero hablar por teléfono con él",
      "Pásame la llamada por favor",
      "Hazle una llamada interna",
      "Tímbrale a Alberto al teléfono",
      "Puedes timbrarle a Marta",
      "Avísale por teléfono que estoy aquí",
      "Quiero conectar con Carlos Alberto",
      "Llámalo a su equipo",
      "Llámala al cuarto si puedes",
      "Llámame a señora Marta un segundo",
      "Puedes llamar a Carlitos",
      "Comunícame con Alberto ahora",
      "Márcale por LIBIAMA por favor",
      "Ponme con Marta López",
      "Pásame la llamada interna",
      "Tímbrale a Carlos Pérez",
      "Avísale por teléfono por favor",
      "Puede llamarlo al celular",
      "Conectar con Martita por teléfono",
      "Llamada interna para Alberto"
    )
    assertAllVariants(VisitorIntent.SOLICITAR_LLAMADA, variants)
  }


  @Test
  fun wakeWordAliasesAndCubanDoorGreetingsAreSalutations() {
    val variants = listOf(
      "LIBIAMA",
      "Libiana",
      "Libana",
      "LIBIAMA hola",
      "Hola señora",
      "Buenas señora",
      "Hola muchacho",
      "Buenas muchacho",
      "Buenos días",
      "Qué tal",
      "Hay alguien en casa"
    )
    variants.forEach { phrase ->
      assertEquals("Failed on wake word/greeting: '$phrase'", VisitorIntent.SALUDO,
        IntentEntityParser.parse(phrase, emptyList(), residents).intent)
    }
  }

  @Test
  fun negationsCasualMentionsAmbiguityAndZeroVisitorHallucination() {
    // 1. Negation guards
    val negUrg = IntentEntityParser.parse("No es urgente, solo quería dejar un recado para Marta", emptyList(), residents)
    assertEquals(VisitorIntent.DEJAR_MENSAJE, negUrg.intent)

    val negMsg = IntentEntityParser.parse("No quiero dejar mensaje, solo saludo buenas tardes", emptyList(), residents)
    assertEquals(VisitorIntent.SALUDO, negMsg.intent)

    val negCall = IntentEntityParser.parse("No lo llames ahora, solo dile que pasé", emptyList(), residents)
    assertEquals(VisitorIntent.DEJAR_MENSAJE, negCall.intent)

    // 2. Casual sender mention ("de parte de Carlos") must NOT confuse who is requested ("Marta")
    val casual = IntentEntityParser.parse("Vengo de parte de Carlos buscando a Marta", emptyList(), residents)
    assertEquals(1L, casual.requestedResident?.id)

    // 3. Ambiguous resident ("Carlos" matches both Carlos Pérez & Carlos Alberto) must NOT silently pick one
    val ambiguous = IntentEntityParser.parse("Busco a Carlos por favor", emptyList(), residents)
    assertTrue(ambiguous.needsResidentClarification)
    assertNull(ambiguous.requestedResident)
    assertEquals(2, ambiguous.ambiguousResidents.size)

    // 4. Never fabricate a visitor name when none was stated
    val anonymous = IntentEntityParser.parse("Traigo un paquete para Marta", emptyList(), residents)
    assertNull(anonymous.visitorName)
  }
}
