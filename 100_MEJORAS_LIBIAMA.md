# LIBIAMA — 100 mejoras priorizadas

Este documento convierte la revisión del código actual en 100 mejoras concretas, sin cambiar el objetivo del producto: Galaxy J4 como centro doméstico, Redmi A2 y Redmi 10A como acompañantes, recepción automática, conversación en español, funcionamiento local, audios humanos y controles sencillos.

**Importante:** este listado es un plan de trabajo verificable, no una afirmación de que las 100 mejoras ya estén implementadas. Las marcadas como **APLICADO EN RAMA** corresponden a cambios de código realizados en `libiama-100-mejoras`. Las marcadas **PENDIENTE** requieren implementación y pruebas adicionales.

## A. Voz y conversación continua (1–10)

1. **APLICADO EN RAMA** — Priorizar el servicio normal de reconocimiento de Android antes de cargar Vosk.
2. **PENDIENTE** — Comprobar la disponibilidad real del reconocimiento local en cada teléfono y en español.
3. **PENDIENTE** — Mostrar claramente si el proveedor Android necesita Internet; nunca asumir que `EXTRA_PREFER_OFFLINE` garantiza modo offline.
4. **APLICADO EN RAMA** — Usar Vosk solo como alternativa bajo demanda cuando el servicio Android falla y hay memoria suficiente.
5. **APLICADO EN RAMA** — Elevar a 45 segundos la duración de seguridad predeterminada de cada turno, eliminando el corte predeterminado de 10 segundos.
6. **APLICADO EN RAMA** — Permitir hasta 90 segundos como límite de seguridad configurable, sin convertirlo en una cuenta atrás que interrumpa cada frase.
7. **APLICADO EN RAMA** — Dar al reconocedor 2,6 segundos de silencio para cerrar naturalmente un turno, en lugar de cortar mientras la persona hace una pausa breve.
8. **APLICADO EN RAMA** — Liberar el micrófono de AudioRecord antes de iniciar SpeechRecognizer y dar tiempo a que el dispositivo lo libere.
9. **APLICADO EN RAMA** — Usar el idioma español genérico `es` en la solicitud principal, en vez de fijar exclusivamente español de España.
10. **APLICADO EN RAMA** — Reconocer LIBIAMA, Libiana y Libana como variantes de activación en el clasificador de saludos.

## B. Detección de golpes y puerta (11–20)

11. **APLICADO EN RAMA** — Reducir el umbral inicial excesivo para captar golpes suaves, manteniendo el control por sensibilidad.
12. **PENDIENTE** — Añadir calibración guiada del ruido ambiental durante la instalación.
13. **PENDIENTE** — Incluir tres niveles fáciles: sensible, equilibrado y menos sensible.
14. **PENDIENTE** — Detectar patrones de uno, dos y varios golpes sin crear visitas duplicadas.
15. **PENDIENTE** — Separar golpes de puerta, pasos, voces, televisión, música, viento y manipulación del teléfono.
16. **PENDIENTE** — Añadir una prueba de golpes desde la propia pantalla de recepción.
17. **PENDIENTE** — Mostrar el nivel de sonido en vivo con una explicación simple, sin exigir que el usuario ajuste parámetros técnicos.
18. **PENDIENTE** — Añadir un periodo de enfriamiento configurable y visible después de cada visita.
19. **PENDIENTE** — Permitir probar la detección con la puerta cerrada y a distintas distancias.
20. **PENDIENTE** — Registrar falsos positivos y detecciones fallidas para mejorar la calibración sin almacenar conversaciones.

## C. Recepción y diálogo automático (21–30)

21. **PENDIENTE** — Al detectar golpes, reproducir automáticamente la bienvenida adecuada al horario y modo de casa.
22. **APLICADO EN RAMA (parcial)** — La detección de voz inicia una bienvenida humana y el clasificador reconoce variantes como hola, buenas, buenos días, hola señora y hola muchacho. Todavía falta una grabación diferenciada por saludo.
23. **APLICADO EN RAMA (parcial)** — LIBIAMA, Libiana y Libana se clasifican como saludos cuando llegan al reconocedor; todavía falta un detector de palabra de activación que no pierda la primera sílaba.
24. **PENDIENTE** — Mantener un episodio único de visita y añadir cada turno a la misma conversación.
25. **APLICADO EN RAMA (parcial)** — Se encadena el siguiente turno después de la bienvenida y de las preguntas de aclaración; falta verificar y ampliar el encadenamiento de todos los caminos de diálogo.
26. **PENDIENTE** — Mantener el contexto: persona solicitada, motivo, entrega, espera y mensaje ya mencionado.
27. **PENDIENTE** — Preguntar solo por el dato que falte; no volver a preguntar el nombre si ya se entendió.
28. **PENDIENTE** — Si no entiende, pedir que repitan con una frase corta y un audio humano distinto.
29. **PENDIENTE** — Terminar la visita tras despedida, cancelación clara o ausencia de respuesta durante el tiempo de espera configurado.
30. **APLICADO EN RAMA** — Añadido un simulador de frases en Recepción que muestra intención, familiar y respuesta sugerida sin abrir el micrófono, reproducir audios ni enviar avisos reales. Falta ampliar a escenarios ramificados de varios pasos.

## D. Audios y respuestas habladas (31–40)

31. **PENDIENTE** — Inventariar las 21 situaciones y asociar cada una a su audio humano exacto.
32. **PENDIENTE** — Añadir audios humanos iniciales para todas las situaciones que actualmente no tienen recurso.
33. **PENDIENTE** — Verificar procedencia, licencia y permiso de redistribución de cada audio inicial.
34. **PENDIENTE** — No usar TTS, voces sintéticas, tonos ni pitidos como sustituto de una respuesta hablada.
35. **PENDIENTE** — Permitir sustituir individualmente cada audio inicial por una grabación personal.
36. **PENDIENTE** — Si una grabación personal se elimina o daña, volver automáticamente al audio humano inicial de esa misma situación.
37. **PENDIENTE** — Permitir varias versiones de saludo, bienvenida, espera, repetición y despedida.
38. **PENDIENTE** — Añadir previsualización, volumen de prueba y selección de altavoz del teléfono o Bluetooth.
39. **PENDIENTE** — Evitar que LIBIAMA escuche su propia reproducción como si fuera un visitante.
40. **PENDIENTE** — Mostrar qué situaciones tienen audio inicial, audio personal, varias versiones o audio pendiente.

## E. Interfaz y facilidad de uso (41–50)

41. **PENDIENTE** — Convertir Inicio en un panel simple con estado del hogar, recepción y conexión de teléfonos.
42. **PENDIENTE** — Crear un control grande y claro para activar/pausar el modo de recepción.
43. **APLICADO EN RAMA (parcial)** — Simplificar los mensajes principales de Recepción y ocultar el nombre técnico del motor; falta revisar el resto de pantallas.
44. **APLICADO EN RAMA (parcial)** — Ocultar el ajuste de sensibilidad tras un control desplegable; falta reorganizar los demás módulos.
45. **PENDIENTE** — Reducir formularios manuales; completar automáticamente nombre, familiar y motivo cuando el audio los permita.
46. **PENDIENTE** — Dejar la entrada manual solo como corrección o alternativa, nunca como requisito normal.
47. **PENDIENTE** — Añadir un asistente inicial que configure el papel de cada teléfono.
48. **APLICADO EN RAMA (parcial)** — La pantalla Recepción muestra estados sencillos de conversación/recepción; falta unificar permisos y estados en toda la app.
49. **PENDIENTE** — Unificar botones, etiquetas, iconos y mensajes entre Recepción, Audios y Ajustes.
50. **PENDIENTE** — Optimizar diseño para pantallas pequeñas y dispositivos de baja memoria.

## F. Notificaciones y buzón (51–60)

51. **PENDIENTE** — Separar avisos de visita, urgencia, entrega, recado, llamada y estado técnico.
52. **PENDIENTE** — Añadir identificador único por episodio para impedir notificaciones duplicadas.
53. **PENDIENTE** — Guardar primero cada evento en la bandeja local y después intentar notificar.
54. **PENDIENTE** — Diferenciar creado, enviado, recibido, mostrado, leído y atendido.
55. **PENDIENTE** — Abrir desde cada aviso la visita o mensaje exacto, no solamente Inicio.
56. **PENDIENTE** — Permitir responder con acciones rápidas: avisar, llamar, estoy llegando, no estoy disponible y guardar recado.
57. **PENDIENTE** — Mantener mensajes pendientes cuando el Wi-Fi se desconecta y reenviarlos con deduplicación.
58. **PENDIENTE** — Ocultar datos sensibles en pantalla bloqueada según la preferencia del usuario.
59. **PENDIENTE** — Evitar que un permiso denegado se interprete como notificación entregada.
60. **PENDIENTE** — Añadir filtros simples de pendientes, leídos, urgentes y visitas recientes.

## G. Llamadas y comunicación (61–70)

61. **PENDIENTE** — Mantener llamadas internas separadas de llamadas celulares y SMS.
62. **PENDIENTE** — Mostrar claramente quién llama, desde qué dispositivo y por qué motivo.
63. **PENDIENTE** — Añadir estados de llamada: llamando, conectando, activa, silenciada, reconectando y finalizada.
64. **PENDIENTE** — Mejorar el búfer de jitter para adaptarse a variaciones reales de Wi-Fi.
65. **PENDIENTE** — Probar PLC, cancelación de eco y supresión de ruido en los tres teléfonos.
66. **PENDIENTE** — Reintentar una reconexión breve sin crear dos llamadas simultáneas.
67. **PENDIENTE** — Añadir controles grandes para aceptar, rechazar, colgar, silenciar y altavoz.
68. **PENDIENTE** — Usar notificación alternativa si Android no permite pantalla completa.
69. **PENDIENTE** — Mantener SMS como respaldo de aviso cuando corresponda, nunca como llamada de voz.
70. **PENDIENTE** — No iniciar llamadas automáticamente en situaciones ambiguas; pedir confirmación cuando la intención no sea inequívoca.

## H. Dispositivos, batería y rendimiento (71–80)

71. **PENDIENTE** — Configurar el Galaxy J4 como Hub y los Redmi como acompañantes durante el emparejamiento.
72. **PENDIENTE** — Detectar automáticamente capacidades reales de cada dispositivo y ocultar opciones incompatibles.
73. **APLICADO EN RAMA** — Android se intenta antes que Vosk; el modelo Vosk solo se carga bajo demanda como respaldo.
74. **PENDIENTE** — Liberar modelos, grabadores, reproductores y buffers cuando no se utilicen.
75. **PENDIENTE** — Reducir frecuencia de actualización de UI cuando la pantalla está apagada.
76. **PENDIENTE** — Evitar ciclos de escaneo Wi-Fi/Bluetooth innecesarios.
77. **PENDIENTE** — Mostrar batería, conexión y último contacto de cada teléfono sin mostrar ubicación precisa.
78. **PENDIENTE** — Recuperar los servicios tras reinicio solo si el usuario activó previamente el modo Hub y Android lo permite.
79. **PENDIENTE** — Adaptar el comportamiento a restricciones de batería y segundo plano de cada fabricante.
80. **PENDIENTE** — Añadir modo de bajo consumo para el Galaxy J4 con detección y funciones esenciales.

## I. Privacidad y seguridad (81–90)

81. **PENDIENTE** — Mostrar un indicador visible y persistente cuando el micrófono está activo.
82. **PENDIENTE** — Añadir pausa inmediata y horarios de privacidad fáciles de configurar.
83. **PENDIENTE** — No guardar audio ambiental continuo ni transcripciones de conversaciones ajenas.
84. **PENDIENTE** — Solicitar consentimiento explícito antes de grabar un mensaje de voz de un visitante.
85. **PENDIENTE** — Cifrar los mensajes y llamadas entre dispositivos emparejados.
86. **PENDIENTE** — Proteger el emparejamiento y revocar teléfonos autorizados desde Ajustes.
87. **PENDIENTE** — Añadir protección anti-repetición de mensajes de red y expiración de comandos.
88. **PENDIENTE** — No revelar ubicación precisa ni movimientos de familiares.
89. **PENDIENTE** — Permitir borrar visitas, mensajes, audios y perfiles experimentales.
90. **PENDIENTE** — Mantener la identificación MFCC opcional, desactivada por defecto y sin porcentajes engañosos.

## J. Datos, pruebas y recuperación (91–100)

91. **APLICADO EN RAMA (parcial)** — Añadida prueba unitaria para alias de activación y saludos cubanos; falta ejecutar la suite y ampliar cobertura.
92. **APLICADO EN RAMA (parcial)** — Añadida cobertura de variantes cubanas de saludo; falta ampliar ruido, contracciones y nombres parecidos.
93. **PENDIENTE** — Crear pruebas de máquina de estados para una visita completa de principio a fin.
94. **PENDIENTE** — Crear pruebas de detección de golpes con muestras sintéticas y validación física.
95. **PENDIENTE** — Verificar migraciones Room sin perder visitas, audios ni dispositivos.
96. **PENDIENTE** — Evitar que un mismo evento de golpe y voz dispare dos episodios distintos.
97. **PENDIENTE** — Añadir registro de errores útil, sin almacenar audio ni datos sensibles innecesarios.
98. **PENDIENTE** — Probar permisos denegados, reinicio, pérdida de red, llamada entrante y batería baja.
99. **PENDIENTE** — Ejecutar compilación y pruebas automatizadas en cada etapa; no afirmar éxito sin resultados.
100. **PENDIENTE** — Validar físicamente en Galaxy J4, Redmi A2 y Redmi 10A antes de declarar LIBIAMA lista.

## Cambios de código ya aplicados en esta rama

- El reconocimiento Android ahora se intenta antes de cargar Vosk, y la pantalla Ajustes lo presenta como motor principal.
- Vosk queda como alternativa bajo demanda cuando el servicio Android falla y existe memoria suficiente.
- El turno predeterminado pasa de 10 a 45 segundos y el techo de seguridad admite hasta 90 segundos.
- El cierre por silencio se amplía a 2,6 segundos para no cortar pausas breves.
- La solicitud de idioma utiliza español genérico.
- Se mejora la liberación de AudioRecord antes de abrir SpeechRecognizer.
- Se reducen umbrales de detección acústica para ayudar a captar golpes más suaves; necesita calibración física para descartar falsos positivos.
- Se amplían las variantes de saludo y las formas de llamar a LIBIAMA.
- Se añade un simulador de conversación de prueba, sin efectos reales ni acceso al micrófono.
- La detección de voz también reproduce una bienvenida humana antes de abrir el siguiente turno de reconocimiento.
- Se simplifica Recepción: se oculta la cuenta atrás técnica y el control avanzado de sensibilidad queda plegado.

## Pendientes que requieren recursos externos o pruebas reales

- El repositorio contiene actualmente seis recursos WAV, no 21 audios humanos diferenciados. No se inventarán ni se añadirán grabaciones sin verificar su procedencia y licencia.
- No se puede garantizar reconocimiento offline del servicio Android hasta probar cada teléfono y su paquete de idioma.
- No se puede validar la sensibilidad real de golpes, eco, ruido ni consumo de batería sin ejecutar la aplicación en los dispositivos.
- Esta rama no debe fusionarse con `main` hasta compilar y superar las pruebas correspondientes.

---

# Plan obligatorio adicional — Propietarios, Bluetooth y presencia del hogar

Esta sección amplía las 100 mejoras. Son requisitos de producto; no deben marcarse como terminados hasta implementar, compilar y probar en los tres teléfonos.

## K. Propietarios y datos persistentes (101–110)

101. **PENDIENTE — Perfil de propietario principal:** guardar nombre, alias, teléfono, rol, preferencias, dispositivo principal vinculado y permisos. No confundir un propietario con un visitante ni con un dispositivo.
102. **PENDIENTE — Varios propietarios:** permitir más de un propietario y distinguir propietario, familiar autorizado, acompañante y administrador del Hub.
103. **PENDIENTE — Configuración inicial guiada:** al instalar, preguntar quién configura LIBIAMA, qué teléfono es el J4 Hub y cuáles son los teléfonos acompañantes.
104. **PENDIENTE — Persistencia local real:** guardar propietarios y vínculos en Room/DataStore; restaurar el estado después de cerrar o reiniciar la app.
105. **PENDIENTE — Copia de seguridad protegida:** exportación/restauración cifrada de perfiles, reglas y preferencias, sin incluir secretos en texto plano.
106. **PENDIENTE — Edición y eliminación:** permitir corregir datos, cambiar propietario principal, transferir el Hub y borrar por completo un perfil.
107. **PENDIENTE — Identidad estable:** asignar a cada instalación un identificador aleatorio propio; no usar solo el nombre del teléfono ni la dirección MAC como identidad.
108. **PENDIENTE — Relación propietario-dispositivo:** vincular explícitamente uno o varios dispositivos autorizados a cada propietario y permitir revocar un vínculo.
109. **PENDIENTE — Estados de presencia separados:** distinguir “detectado cerca”, “conectado a la red local”, “confirmado en casa”, “sin señal” y “estado desconocido”.
110. **PENDIENTE — Protección de datos:** minimizar números y datos personales, pedir autorización al vincular un teléfono y evitar mostrar datos privados en dispositivos no autorizados.

## L. Bluetooth: detectar, anunciarse y reconectar (111–122)

111. **APLICADO EN RAMA (base inicial):** Se añadió `BluetoothLePresenceManager` con escaneo BLE filtrado por UUID LIBIAMA y reporte de RSSI/última detección. Aún falta autenticar cada anuncio y persistir vínculos de propietarios. — Escaneo BLE real: implementar Bluetooth Low Energy (BLE) mediante BluetoothLeScanner para localizar anuncios de las instalaciones LIBIAMA cercanas. El escaneo clásico startDiscovery() que existe ahora no sustituye BLE.
112. **APLICADO EN RAMA (base inicial):** El Hub inicia anuncios BLE de bajo consumo con UUID de servicio y sin publicar el nombre ni datos personales. Aún falta GATT y autenticación bidireccional. — Anuncio BLE propio: implementar BluetoothLeAdvertiser para que el J4 y los teléfonos acompañantes puedan anunciar que LIBIAMA está disponible, cuando el hardware y Android lo permitan.
113. **PENDIENTE — Servicio y característica GATT:** definir un servicio BLE LIBIAMA con identificador de instalación, versión de protocolo, capacidades y desafío de autenticación; no publicar nombre, teléfono ni datos del propietario en el anuncio.
114. **PENDIENTE — Escaneo y anuncio simultáneos:** coordinar ambos modos sin bloquear el micrófono, agotar la batería ni dejar el adaptador en un ciclo de reinicio.
115. **PENDIENTE — Servicio en segundo plano:** integrar BLE con el servicio en primer plano y los tipos/permisos Android adecuados; mostrar estado y explicar cuándo el sistema operativo limita la ejecución.
116. **PENDIENTE — Permisos por versión:** gestionar BLUETOOTH_SCAN, BLUETOOTH_CONNECT y BLUETOOTH_ADVERTISE desde Android 12; para Android 11 o inferior, gestionar permisos y requisitos de ubicación aplicables al escaneo.
117. **PENDIENTE — Emparejamiento seguro:** vincular con código/QR o confirmación en ambos teléfonos y establecer claves por dispositivo; no confiar en que un dispositivo cercano es propietario solo por anunciar BLE.
118. **PENDIENTE — Reconexión y caducidad:** actualizar último contacto, evitar duplicados y marcar un dispositivo como no detectado después de un intervalo configurable y varias comprobaciones fallidas.
119. **PENDIENTE — Compatibilidad y fallback:** si un modelo no admite anuncio BLE simultáneo o Android lo restringe, usar descubrimiento por Wi-Fi local/NSD cuando exista; indicar la limitación sin simular que BLE funciona.
120. **PENDIENTE — Estado de Bluetooth visible:** mostrar Bluetooth apagado, permiso pendiente, escaneando, anunciando, teléfono detectado, vinculado y error, con acciones de recuperación.
121. **PENDIENTE — Pruebas reales BLE:** verificar J4, Redmi A2 y Redmi 10A en primer plano, pantalla apagada, ahorro de batería, reinicio y pérdida de alcance.
122. **PENDIENTE — Privacidad BLE:** usar identificadores rotatorios o tokens temporales autenticados; no rastrear teléfonos ajenos ni almacenar historiales de proximidad innecesarios.

## M. Presencia fiable y automatizaciones del hogar (123–132)

123. **PENDIENTE — Presencia por evidencias:** combinar BLE autenticado, conexión Wi-Fi local y confirmación voluntaria; no declarar “está en casa” por un simple escaneo aislado.
124. **PENDIENTE — Confianza explicable:** guardar qué señal justificó el estado y la hora de la última confirmación; evitar porcentajes inventados.
125. **PENDIENTE — Antifalsos positivos:** filtrar señales intermitentes, teléfonos que pasan por fuera de la vivienda y dispositivos con nombre parecido.
126. **PENDIENTE — Propietario presente:** marcar “hay un propietario confirmado en casa” solo si al menos un dispositivo vinculado y autenticado cumple las reglas de presencia.
127. **PENDIENTE — Nadie confirmado:** si no hay señales suficientes, usar “no se pudo confirmar presencia”, no afirmar automáticamente que la casa está vacía.
128. **PENDIENTE — Llegada y salida:** generar un único evento de llegada/salida con histéresis y periodo de gracia, evitando notificaciones repetidas.
129. **PENDIENTE — Modos automáticos:** permitir reglas configurables para EN_CASA, AUSENTE y NOCTURNO basadas en presencia confirmada, horario y decisión manual.
130. **PENDIENTE — Reglas por propietario:** respetar horarios, preferencias de aviso, permisos y estado de disponibilidad de cada propietario.
131. **PENDIENTE — Panel de presencia:** mostrar quién está confirmado, qué dispositivo lo confirma, última vez detectado y si la información está desactualizada; sin mapa ni ubicación precisa.
132. **PENDIENTE — Pruebas de escenarios:** probar llegada, salida, Bluetooth apagado, Wi-Fi caído, batería agotada, teléfono reiniciado y dos propietarios presentes.

## N. Requisitos transversales que bloquean una versión estable (133–140)

133. **BLOQUEANTE — Migraciones de base de datos:** retirar fallbackToDestructiveMigration(dropAllTables = true) antes de producción. Actualmente una migración ausente puede borrar propietarios, visitas, audios y dispositivos. Crear migraciones Room verificadas y copias de seguridad.
134. **BLOQUEANTE — Autenticación de red:** revisar el tratamiento de paquetes PING: ahora se permite procesar PING sin autenticación. La detección de dispositivos debe autenticar el vínculo antes de marcarlos autorizados o presentes.
135. **BLOQUEANTE — Identidad, no nombre:** no vincular propietarios por coincidencia de nombre del dispositivo ni por dirección Bluetooth/IP que pueda cambiar; usar ID de instalación y credencial revocable.
136. **BLOQUEANTE — Estado persistente de dispositivo:** guardar tipo de transporte, último anuncio BLE, última conexión autenticada, última señal y motivo de pérdida.
137. **BLOQUEANTE — Revisión de permisos y batería:** probar permisos denegados y restricciones de segundo plano en Android 8–14; no prometer detección permanente si el fabricante o el sistema la suspenden.
138. **BLOQUEANTE — Servicio Hub recuperable:** revisar arranque tras reinicio, notificación persistente, cierre inesperado, actualización de app y recuperación sin iniciar dos servicios duplicados.
139. **BLOQUEANTE — Pruebas automatizadas:** añadir pruebas de repositorios, migraciones, autenticación, presencia, BLE y máquina de estados antes de dar por válida la función.
140. **BLOQUEANTE — Validación física:** no declarar terminada la presencia automática hasta probar con los tres modelos reales, con pantalla apagada y a distintas distancias dentro y fuera de la vivienda.

## Orden recomendado de ejecución

1. **Primero: proteger los datos.** Migraciones Room, perfiles de propietario y vínculos estables.
2. **Segundo: identidad y seguridad.** Emparejamiento autenticado, revocación y rechazo de paquetes no autenticados.
3. **Tercero: BLE real.** Escaneo, anuncio, GATT, permisos por versión y servicio de segundo plano.
4. **Cuarto: presencia.** Reglas de confirmación, caducidad, histéresis y estados visibles.
5. **Quinto: automatizaciones.** Modos de casa y avisos basados en presencia confirmada.
6. **Sexto: pruebas y optimización.** J4 como Hub de bajo consumo; Redmi A2 y Redmi 10A como acompañantes.

**Criterio de aceptación:** si el teléfono no está vinculado y autenticado, LIBIAMA no debe identificar a su dueño ni cambiar su presencia a “en casa”. Si Bluetooth está apagado o el sistema limita el escaneo/anuncio, debe mostrar el estado real y recurrir a Wi-Fi local si está disponible. Nunca debe inventar una presencia ni borrar los datos guardados por una migración fallida.
