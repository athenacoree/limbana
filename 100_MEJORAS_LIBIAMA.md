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
