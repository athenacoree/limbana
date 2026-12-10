# LIBIAMA — Especificación funcional y plan de evolución

> **Documento maestro para Google AI Studio.** Este README describe qué debe ser LIBIAMA, qué partes del proyecto actual deben conservarse, qué debe corregirse y cómo deben comportarse sus funciones. La implementación del código y la compilación corresponden a Google AI Studio. No convertir este documento en una simple maqueta visual.

## 0. Objetivo del proyecto

LIBIAMA es un asistente doméstico y sistema de recepción inteligente, principalmente local, que conecta tres teléfonos Android:

- **Samsung Galaxy J4:** centro principal de la vivienda. Mantiene la recepción, las reglas, la biblioteca local de audios y la coordinación de dispositivos.
- **Xiaomi Redmi A2:** dispositivo acompañante de un integrante de la familia.
- **Xiaomi Redmi 10A:** segundo dispositivo acompañante.

El J4 debe poder trabajar por sí solo. Los Redmi amplían la comunicación y permiten recibir avisos y llamadas internas. La red Wi-Fi local debe ser el medio principal de comunicación; Internet es opcional. El J4 puede utilizar su SIM para enviar o recibir SMS cuando esté configurado.

La aplicación es para uso privado en estos dispositivos, no un producto que se esté preparando para distribución masiva. Priorizar funcionamiento real, estabilidad, sencillez, consumo moderado y facilidad de uso. No dedicar el proyecto a implementar una infraestructura empresarial innecesaria, pero conservar una autenticación sencilla entre los teléfonos para evitar órdenes accidentales.

## 1. Estado actual observado en el repositorio

El proyecto ya contiene una base Android en Kotlin y Jetpack Compose, Room, DataStore, servicios, pantallas y varios motores. No empezar desde cero ni eliminar funciones que ya funcionen.

Componentes existentes que deben revisarse y reutilizarse cuando sea razonable:

- `MainActivity.kt`: navegación y estructura general de la interfaz.
- `LibiamaViewModel.kt`: estado y acciones de UI.
- `LibiamaRepository.kt`, Room y DataStore: persistencia local.
- `LibiamaHubCoordinator.kt`: coordinación de eventos y automatizaciones.
- `AudioKnockMonitor.kt`: detección acústica de golpes.
- `VoicePhraseEngine.kt`: reconocimiento de frases y clasificación de intenciones.
- `SpeakerProfileEngine.kt`: prototipo actual de comparación de perfiles acústicos.
- `AudioLibraryEngine.kt`: reproducción y administración de audios.
- `LocalWifiMeshManager.kt`: descubrimiento y señalización por LAN.
- `LocalCallAudioStreamer.kt`: prototipo de transmisión de audio.
- `LibiamaCallManager.kt`: estados y flujo actual de llamadas internas.
- `TelephonySmsController.kt` y `SmsBroadcastReceiver.kt`: SMS.
- `DeviceCapabilityProfiler.kt`: detección de capacidades del dispositivo.
- Las pantallas actuales de Inicio, Recepción, Comunicación, Personas, Audios, Automatizaciones, Dispositivos, Actividad y Ajustes.

### Problemas concretos que deben corregirse

1. La navegación muestra cuatro destinos principales y además una hoja de todos los módulos, accesos rápidos en Inicio y accesos a las mismas funciones desde otras pantallas. Se siente fragmentada y repetitiva.
2. Inicio contiene demasiadas tarjetas, accesos y estados que también aparecen en Recepción, Personas y Dispositivos.
3. Comunicación, Personas y Dispositivos ofrecen acciones de llamada o mensajería que se solapan. Debe existir un único flujo de comunicación, con accesos contextuales desde las demás pantallas.
4. Ajustes mezcla apariencia, identidad del dispositivo, SMS, pruebas manuales y permisos en una sola pantalla extensa. Reagrupar por categorías y ocultar herramientas técnicas en Diagnóstico.
5. Recepción mezcla operación diaria con herramientas de prueba de frases. El visitante y el buzón deben ser protagonistas; los evaluadores manuales van a Diagnóstico.
6. `VoicePhraseEngine` utiliza `SpeechRecognizer.createSpeechRecognizer()`, idioma fijo `es-MX` y `EXTRA_PREFER_OFFLINE`. Esto no garantiza reconocimiento local. Debe comprobarse disponibilidad real de reconocimiento en el dispositivo.
7. `DeviceCapabilityProfiler` llama `isRecognitionAvailable()` y lo presenta como motor de voz disponible; separar reconocimiento del sistema y reconocimiento realmente disponible en el dispositivo.
8. `SpeakerProfileEngine` compara principalmente estimaciones de tono y brillo acústico. No es una identificación fiable de hablante. Sustituir o rediseñar esta parte; no mostrar porcentajes que parezcan una certeza biométrica.
9. La detección de golpes usa umbrales de energía y transitorios. Debe calibrarse contra ruido ambiental, música, puertas, televisión y golpes reales.
10. La detección de golpes, reconocimiento de voz y captura de muestras de hablante no deben competir por el micrófono. Crear un único coordinador de captura de audio que distribuya segmentos a los detectores.
11. Las llamadas actuales se muestran como una superposición dentro de la actividad. No hay un `ConnectionService` de Telecom declarado en el manifiesto. La llamada no está integrada con el ciclo de llamadas del sistema Android.
12. `LocalCallAudioStreamer` envía PCM mono de 8 kHz por UDP sin un búfer de fluctuación, control robusto de pérdida de paquetes ni códec. Es un prototipo; debe sustituirse o mejorarse para llamadas claras y estables.
13. El manifiesto y Gradle deben revisarse después de integrar Telecom y los servicios de primer plano, manteniendo compatibilidad con Android antiguo. No eliminar las configuraciones de firma que Google AI Studio necesita.
14. El proyecto tiene pruebas básicas, pero no bastan para demostrar el funcionamiento de llamadas, reconocimiento, reinicio, micrófono persistente y comunicación entre teléfonos. Añadir pruebas de flujo y una lista de pruebas manuales en los tres equipos.

## 2. Nueva experiencia visual: menos opciones, mejor jerarquía

La interfaz debe sentirse como una aplicación premium de hogar inteligente: limpia, elegante, compacta y fácil de entender. No llenar todas las pantallas de tarjetas ni utilizar desenfoques y gradientes en cada elemento.

### Dirección visual

- Mantener el lenguaje visual actual de LIBIAMA, pero refinarlo.
- Fondo limpio, superficies elevadas discretas, transparencias suaves y gradientes reservados para elementos importantes.
- Una tarjeta principal por pantalla para la información protagonista.
- Tarjetas secundarias más compactas, con jerarquía clara.
- Tipografía legible, tamaños equilibrados y buen espacio entre controles.
- Iconos coherentes y flechas para indicar navegación o expansión.
- Animaciones breves y suaves; no animar todo continuamente.
- Modo claro y oscuro completos, con contraste suficiente.
- Efectos de desenfoque solo cuando el equipo los soporte sin ralentizarse. En J4 y dispositivos de poca RAM, usar superficies opacas o transparencias ligeras.
- Adaptar el diseño a pantallas pequeñas, escalas de fuente grandes y diferentes densidades.
- Botones táctiles cómodos, sin controles diminutos.

### Navegación recomendada

Simplificar la navegación inferior a **tres destinos permanentes**:

1. **Inicio** — estado general y accesos contextuales.
2. **Recepción** — detección, visitante actual y buzón.
3. **Comunicación** — llamadas internas, intercomunicador y mensajes.

En la cabecera, un botón discreto de cuadrícula o menú abre una **hoja inferior flotante “Administrar”** con el resto de áreas:

- Personas
- Audios
- Automatizaciones
- Dispositivos
- Actividad
- Ajustes

No mostrar nueve destinos a la vez. No repetir en Inicio botones grandes para cada módulo que ya aparece en navegación. Los accesos contextuales pueden existir, pero deben llevar a la misma pantalla y no crear versiones duplicadas de una función.

### Uso de menús y paneles

- Menú de tres puntos para acciones secundarias del elemento actual: editar, renombrar, archivar, eliminar, detalles.
- Hoja inferior para acciones rápidas relacionadas con el contexto.
- Diálogo solo para confirmar acciones destructivas o completar formularios breves.
- Pantallas completas para configurar perfiles, reglas complejas o llamadas.
- Flechas de expansión en tarjetas con detalles opcionales.
- Una sola acción principal visible por sección.
- El fondo debe quedar claramente separado y oscurecido/desenfocado al abrir un modal; no dejar ver contenido de forma confusa.
- Los menús no deben esconder acciones esenciales. “Aceptar llamada”, “Rechazar”, “Guardar” y “Detener escucha” siempre deben ser visibles cuando correspondan.

## 3. Qué debe mostrar cada área

### Inicio

Debe ser un resumen, no un duplicado de toda la aplicación.

Mostrar:
- Estado del centro: activo, detenido o requiere atención.
- Modo de la casa: En casa, Ausente o Nocturno.
- Estado de recepción y micrófono, con un indicador claro.
- Número de dispositivos conectados.
- Familiares disponibles.
- Último evento importante.
- Visitas o mensajes pendientes.
- Un botón principal para abrir Recepción.

Los detalles de personas, dispositivos, audios y automatizaciones se gestionan en sus respectivas áreas. Evitar repetir listados completos en Inicio.

### Recepción

Es la pantalla de trabajo principal del portero.

Mostrar:
- Estado de escucha y detección.
- Indicador de nivel acústico, sin presentarlo como una identificación.
- Último evento detectado.
- Visitante actual, si lo hay.
- Persona que busca y motivo reconocido.
- Respuesta grabada que se ha reproducido.
- Estado del aviso enviado al familiar.
- Acciones: responder con audio, avisar a familiar, iniciar llamada interna, registrar mensaje y cerrar visita.
- Buzón de visitas con nombre, hora, destinatario, texto y audio si existe.

No afirmar que una persona fue identificada por voz cuando solo se reconocieron sus palabras. Distinguir “frase reconocida”, “nombre mencionado” y “voz compatible con perfil”.

### Comunicación

Unificar aquí:
- Llamadas internas LIBIAMA.
- Historial de llamadas.
- Intercomunicador voluntario tipo pulsar-para-hablar.
- Mensajes de texto internos.
- Estado de conexión y calidad del canal.

No duplicar botones de llamada en varias pantallas con comportamientos diferentes. Desde una ficha de Persona se puede iniciar una llamada, pero debe abrir el mismo flujo central de Comunicación.

### Personas

Cada perfil debe contener:
- Nombre y foto.
- Número telefónico opcional.
- Uno o varios dispositivos asociados.
- Horario y estado de disponibilidad.
- Alias que el visitante puede pronunciar.
- Preferencia de contacto.
- Audios asociados opcionales.
- Perfil de voz opcional.
- Permisos personales y comandos SMS permitidos.

La edición debe dividirse en secciones plegables: Datos, Dispositivos, Disponibilidad, Voz y Preferencias. No presentar todos los campos a la vez.

### Audios

Mantener exclusivamente respuestas habladas mediante audios reales precargados, grabados o importados.

Funciones:
- Importar archivos de audio.
- Grabar una respuesta desde el teléfono.
- Previsualizar, renombrar, clasificar y eliminar.
- Asignar a una situación.
- Añadir varios audios por situación.
- Selección aleatoria, secuencial o prioritaria.
- Definir audio predeterminado cuando no exista coincidencia.
- Compartir o copiar audios entre dispositivos de LIBIAMA.

**Prohibido implementar síntesis de voz o generación de respuestas habladas.** No usar TTS para pronunciar nombres, frases ni respuestas. Los motores de reconocimiento de voz solo convierten voz entrante en texto; no generan la voz de LIBIAMA.

Cuando una respuesta requiera un nombre dinámico que no esté grabado, mostrar el nombre en pantalla y reproducir un audio genérico previamente grabado. No fabricar frases con voz sintética.

### Automatizaciones

Un solo motor de reglas para eventos, condiciones y acciones.

Ejemplos:
- Si se detecta visita y el modo es Nocturno, reproducir audio nocturno.
- Si una persona no responde, escalar a otro familiar.
- Si un dispositivo vuelve a conectarse, entregar avisos pendientes.
- A determinada hora, activar un modo.
- Si llega un comando SMS permitido, ejecutar la acción asociada.

No crear un segundo sistema de reglas separado para SMS. Los códigos SMS deben convertirse en eventos/acciones del mismo motor.

### Dispositivos

Mostrar una tarjeta por teléfono:
- Nombre y modelo.
- Rol: Centro o Acompañante.
- Estado: conectado, desconectado o visto por última vez.
- Tipo de conexión: Wi-Fi local, Bluetooth o SMS.
- Batería y carga cuando el sistema lo permita.
- Versión Android y capacidades detectadas.
- Última sincronización.
- Acciones de vincular, cambiar rol, probar conexión y desvincular.

No afirmar que LIBIAMA sabe si una persona está usando físicamente el teléfono. Solo mostrar señales técnicas observables.

### Actividad

Unificar historial de visitas, llamadas, automatizaciones, errores y conexión. Filtros plegables por tipo y fecha. Los recordatorios pueden permanecer aquí, pero no deben mezclarse visualmente con el registro de eventos.

### Ajustes

Organizar en categorías compactas:
- Apariencia.
- Centro principal y modo de funcionamiento.
- Reconocimiento de voz.
- Micrófono y permisos.
- Comunicación, llamadas y SMS.
- Audio y salida Bluetooth.
- Inicio automático y batería.
- Diagnóstico y pruebas.

Los formularios de prueba de SMS, pruebas manuales de reconocimiento, IP/puertos y datos técnicos deben ir dentro de Diagnóstico, no en la vista habitual.

## 4. Reconocimiento de voz: comportamiento que realmente queremos

Separar tres tareas que actualmente están mezcladas:

### A. Reconocer el contenido de lo que alguien dice (ASR)

LIBIAMA debe convertir la voz del visitante en texto y entender frases naturales en español.

Ejemplos:
- “¿Está Marlon?”
- “Vengo a entregar un paquete.”
- “Quiero dejarle un mensaje.”
- “Dile que ya llegué.”
- “¿Puedo hablar con alguien?”

Debe extraer:
- Nombre de la persona solicitada.
- Intención: visita, entrega, mensaje, urgencia, despedida u otra.
- Mensaje breve.
- Nivel de confianza y necesidad de repetir la pregunta.

No depender de una frase exacta. Admitir sinónimos y distintas formas de hablar.

### B. Reconocer qué familiar está hablando (identificación de hablante)

Permitir registrar varias muestras voluntarias de cada familiar. El sistema debe crear un perfil acústico usando características de hablante apropiadas, no solo tono medio y brillo.

El motor actual basado en `avgPitchHz` y `spectralCentroid` es insuficiente. No mostrarlo como reconocimiento real ni usar porcentajes engañosos. Sustituirlo por un método de embeddings/verificación de hablante ejecutado localmente, si el rendimiento lo permite, y validar con muestras de diferentes días, distancias y niveles de ruido.

La identificación debe ser opcional. Si no hay coincidencia clara, indicar “voz no identificada”. El reconocimiento de palabras y el reconocimiento de hablante deben ser independientes.

### C. Detección de actividad de voz y sonidos

Usar un detector de actividad de voz (VAD) para determinar cuándo empieza y termina una frase. Distinguir golpes, ruido de fondo y habla.

Crear un único **AudioCaptureCoordinator** que gestione el micrófono y distribuya segmentos a:
- detector de golpes;
- VAD;
- reconocimiento de voz;
- identificación de hablante cuando se necesite.

Evitar que cada motor abra su propio `AudioRecord` al mismo tiempo. El micrófono debe tener un dueño y una política clara de prioridad.

### Funcionamiento deseado de la recepción

1. El centro J4 está en modo Recepción y muestra claramente que el micrófono está activo.
2. Detecta golpes o un evento de puerta.
3. Abre una ventana corta de escucha para captar la petición del visitante.
4. Convierte el habla en texto.
5. Detecta si menciona a un familiar y qué necesita.
6. Si corresponde, intenta identificar al hablante solo cuando haya un perfil y calidad suficiente.
7. Consulta horarios, disponibilidad y reglas.
8. Reproduce un audio grabado apropiado.
9. Si se solicita a alguien, envía una llamada/aviso al dispositivo asociado.
10. Si no se entiende, reproduce un audio grabado pidiendo que repita o permite registrar un mensaje.
11. Guarda el resultado en el historial.

El usuario quiere que el sistema pueda reconocer voces sin exigir que cada persona diga primero “LIBIAMA”. Para evitar interpretar conversaciones privadas de toda la casa, la escucha de contenido debe estar ligada al modo Recepción y a un evento de visita/puerta, o a una activación explícita. No transcribir continuamente conversaciones domésticas.

### Requisito de funcionamiento sin Internet

No considerar `EXTRA_PREFER_OFFLINE = true` como garantía de reconocimiento local.

- En Android 12 o superior, comprobar si existe reconocimiento en el dispositivo y utilizar `SpeechRecognizer.createOnDeviceSpeechRecognizer()` cuando esté disponible.
- Si se utiliza el reconocedor del sistema, comprobar que el paquete de idioma español offline está instalado y probarlo sin conexión real.
- Para comportamiento predecible en todos los teléfonos, evaluar un motor embebido de reconocimiento local con modelo español. Medir tamaño, RAM y velocidad en el J4 antes de seleccionarlo.
- El idioma debe ser configurable y probado con acento cubano/caribeño; no fijarlo permanentemente a `es-MX`.
- Si no hay motor offline disponible, informar claramente y ofrecer modo limitado por frases/manual, sin fingir que está escuchando o entendiendo.

## 5. Llamadas internas: integrar Android Telecom

Esta es una prioridad central. La llamada interna no debe ser solo una pantalla dibujada dentro de MainActivity.

### Qué queremos

Cuando el J4 envíe una invitación a un Redmi:
- El Redmi debe recibir una llamada interna LIBIAMA aunque la aplicación esté en segundo plano.
- Debe sonar y mostrar una interfaz de llamada de aspecto nativo.
- Debe permitir contestar o rechazar desde la notificación/pantalla de llamada.
- Debe actualizar el estado real de la llamada.
- Al contestar, debe abrir el canal de voz entre ambos dispositivos.
- Debe funcionar con pantalla bloqueada cuando Android y el fabricante lo permitan.

### Integración recomendada

Implementar una integración VoIP con Android Telecom:

1. Registrar un `PhoneAccount` propio de LIBIAMA.
2. Implementar un `ConnectionService` y una clase `Connection` para cada llamada.
3. Usar el modo **self-managed** para una llamada VoIP propia de LIBIAMA, declarando y solicitando los permisos y pasos de registro que exige Android, incluido `MANAGE_OWN_CALLS`.
4. Cuando llegue una invitación válida por LAN, llamar a `TelecomManager.addNewIncomingCall()`.
5. Implementar el ciclo de vida completo: ringing, answer, reject, disconnect, failure y destroy.
6. Implementar callbacks de respuesta/rechazo desde Bluetooth, Android Auto u otras superficies compatibles cuando el sistema los entregue.
7. Publicar una notificación de llamada con acciones reales de responder y rechazar.
8. Usar `Notification.CallStyle` en Android 12 o superior cuando esté disponible.
9. Usar una Activity de llamada dedicada como full-screen intent cuando Android lo permita, y una notificación de alta prioridad como alternativa cuando no.
10. Al responder, iniciar el canal de voz real; al colgar, cerrar el canal y actualizar Telecom y el historial.

**Aclaración importante sobre la interfaz del teléfono:** un `ConnectionService` self-managed integra LIBIAMA con Telecom, pero Android deja a la aplicación responsable de su interfaz entrante. `onShowIncomingCallUi()` es el momento para mostrar la UI de LIBIAMA. `CallStyle` y la notificación de llamada aportan controles y presentación del sistema. No existe una API pública general que obligue a todos los fabricantes a mostrar exactamente la pantalla privada de su aplicación Teléfono. No intentar sustituir la app Teléfono predeterminada ni hacerse pasar por una llamada celular. La pantalla debe identificarse como **Llamada interna LIBIAMA**.

### Diseño de la llamada

Pantalla completa, muy limpia:
- Foto/avatar del familiar.
- Texto “Llamada interna LIBIAMA”.
- Nombre del visitante.
- Persona solicitada.
- Motivo o mensaje.
- Estado: llamando, conectando, conectada, sin respuesta o finalizada.
- Botones grandes: aceptar, rechazar, silenciar micrófono, altavoz y colgar.
- Temporizador solo cuando esté conectada.
- Indicador de audio.
- Acción para reproducir un mensaje o audio grabado.

La llamada entrante debe ser una pantalla independiente de la navegación normal. No abrir primero Inicio y después superponer una tarjeta. Al finalizar, volver al destino anterior y conservar el estado.

### Canal de voz real

La señalización y la voz son cosas distintas:
- LAN/SMS puede transportar la invitación y los estados.
- SMS no transporta una conversación de voz en directo.
- La conversación necesita Wi-Fi local o una conexión de datos disponible.

Reemplazar el prototipo UDP PCM sin control por una solución de audio de tiempo real más robusta. Evaluar WebRTC para audio, cancelación de eco, control de fluctuación, pérdida de paquetes y selección de ruta. Si se conserva UDP propio, implementar códec, secuenciación, jitter buffer, detección de pérdida, control de latencia y pruebas de audio; no dar por terminada la función solo porque los paquetes llegan.

### Respaldo SMS y teléfono apagado

Si el dispositivo no está en la red local:
- Enviar SMS al número configurado, si el usuario habilitó esa opción y hay SIM/señal.
- El SMS puede avisar que hay una visita y que abra LIBIAMA.
- Si el teléfono está apagado, la entrega posterior depende del operador y de la vigencia del SMS. Ninguna app puede ejecutar una interfaz mientras el teléfono está apagado.
- Al encenderse y recibir el SMS, LIBIAMA puede procesarlo si Android entrega el mensaje y las restricciones del fabricante lo permiten.
- Un SMS no puede iniciar por sí solo una llamada de voz real ni transportar audio en directo.

## 6. Recepción, audios y reglas: flujo completo

Ejemplo de una visita:

1. Alguien toca la puerta.
2. J4 detecta un patrón de golpes y activa el modo de recepción.
3. LIBIAMA reproduce un saludo grabado.
4. Escucha la petición del visitante.
5. Reconoce “Busco a Marlon”.
6. Consulta la ficha de Marlon y su disponibilidad.
7. Envía una llamada interna al Redmi asignado.
8. El Redmi muestra la llamada de Android/Telecom identificada como LIBIAMA.
9. Si Marlon responde, el J4 reproduce el audio grabado “Marlon ya ha sido avisado; enseguida atenderá” o la respuesta configurada.
10. Si no responde, LIBIAMA sigue la regla: esperar, reproducir otro audio, ofrecer buzón o avisar a otra persona.
11. La visita queda registrada.

No revelar al visitante la ubicación exacta ni los movimientos de los familiares. Responder solo con disponibilidad general.

## 7. Comunicación por SMS

Mantener SMS como canal opcional de respaldo, no como sustituto de Internet ni de llamadas internas.

Permitir configurar comandos simples, por ejemplo:
- 1: voy a atender;
- 2: que espere;
- 3: no estoy disponible;
- 4: reproducir respuesta configurada;
- 5: llamar por teléfono normal si el usuario lo solicita.

Las respuestas deben asociarse a una persona y a un evento de visita. Mostrar confirmación en la app y guardar el resultado. No repetir la configuración de estos códigos en varias pantallas: administrarlos desde Comunicación o Ajustes > Comunicación.

## 8. Roles y modos

### Roles de dispositivos
- **Centro:** J4, recepción, reglas y biblioteca local.
- **Acompañante:** Redmi A2 y Redmi 10A, llamadas, mensajes y controles familiares.

Permitir cambiar el rol desde Dispositivos por si en el futuro cambia el teléfono principal.

### Modos de hogar
- **En casa:** respuestas normales.
- **Ausente:** respuestas de ausencia y notificaciones.
- **Nocturno:** respuestas discretas, volumen y horarios especiales.
- **Personalizado:** reglas propias.

No añadir muchos modos casi iguales.

## 9. Compatibilidad y rendimiento

La configuración actual declara `minSdk 24`, `targetSdk 36`. Revisar cada dependencia y API antes de cambiarla.

- Galaxy J4: debe ser el centro si la versión Android y las pruebas reales lo permiten.
- Redmi A2: acompañante con interfaz y funciones de llamada/voz compatibles.
- Redmi 10A: acompañante equilibrado.
- En dispositivos de poca RAM, reducir blur, animaciones, cachés y tareas simultáneas.
- No mantener tres motores independientes capturando audio.
- No cargar modelos grandes en memoria permanentemente.
- Cargar motores de reconocimiento solo al necesitarlos y liberarlos después.
- Usar almacenamiento local para audios y datos.
- No exigir Internet para recepción básica, reglas, audios o comunicación dentro de la misma LAN.
- Las funciones que dependan de una versión de Android deben tener fallback visible.

### Compatibilidad específica de llamadas

- Android API 26 o superior: evaluar Telecom self-managed `ConnectionService`.
- Android 12/API 31 o superior: `Notification.CallStyle` disponible.
- Android 14/API 34 o superior: comprobar el permiso/ajuste de full-screen intent; si no está disponible, usar notificación de llamada con acciones y mostrar la UI al tocarla.
- Android API 24–25: ofrecer una experiencia de llamada limitada mediante notificación y Activity propia; no prometer integración completa de Telecom self-managed.
- Probar los comportamientos específicos de Samsung y Xiaomi, incluidos permisos de notificación, inicio automático y ahorro de batería.

## 10. Persistencia y funcionamiento continuo

- Room como fuente principal de datos locales.
- DataStore para preferencias.
- Guardar personas, perfiles, audios, reglas, eventos, visitas y llamadas.
- Cola de mensajes pendientes para dispositivos desconectados.
- Restaurar el centro tras reinicio si el usuario activó inicio automático y el sistema lo permite.
- Mostrar estado real del servicio, no asumir que está activo porque la preferencia esté encendida.
- Cuando se abra Ajustes, no detener silenciosamente la recepción ni dejar un micrófono bloqueado.
- Si el micrófono está ocupado por una llamada, pausar detección y reanudarla al finalizar.
- Gestionar foco de audio, interrupciones, Bluetooth conectado/desconectado y cambios de ruta.

## 11. Limpieza de arquitectura y código

- Mantener una única fuente de verdad para cada estado.
- Evitar que ViewModel, Coordinator y pantallas ejecuten reglas duplicadas.
- Centralizar navegación, permisos y resultados de acciones.
- Separar captura de audio, detección, ASR, identificación de hablante y reproducción.
- Separar señalización de llamada, integración Telecom y transporte de voz.
- Usar estados de llamada persistentes y transiciones válidas; no cambiar directamente a CONECTADA si el canal de audio no se abrió.
- Evitar capturar excepciones y ocultarlas sin registrar el motivo.
- Eliminar código, dependencias y permisos que no se utilicen, pero no retirar funcionalidades necesarias.
- Mantener las configuraciones de firma indicadas por Google AI Studio.
- Revisar los plugins de Google Services/Secrets: conservarlos solo si el proyecto realmente los necesita. No añadir Firebase ni servicios en la nube para las funciones locales.
- Revisar identificadores de paquete, namespace, nombre de app y tema; evitar cambios de applicationId que impidan actualizar la instalación existente sin explicar la migración.

## 12. Criterios de aceptación: no declarar terminado sin probar

### Interfaz
- Solo tres destinos principales visibles.
- Los módulos secundarios aparecen agrupados en una hoja “Administrar”.
- No hay acciones duplicadas en varias pantallas.
- Todas las opciones tienen una ubicación lógica.
- Modales, menús y paneles funcionan y se cierran correctamente.
- La interfaz es fluida en J4 y compacta en Redmi A2/10A.
- Modo claro y oscuro completos.

### Voz
- Reconocer español sin conexión con el Wi-Fi y los datos móviles apagados, si el motor offline está instalado.
- Reconocer nombres y distintas formas de pedir a una persona.
- No presentar la disponibilidad del servicio del sistema como prueba de funcionamiento offline.
- Registrar y comparar perfiles de voz con muestras variadas.
- Rechazar coincidencias dudosas como “no identificado”.
- No generar voz ni utilizar TTS.
- Todas las respuestas habladas proceden de audios grabados/importados.

### Llamadas
- Con la app receptora en primer plano, segundo plano y pantalla bloqueada, probar invitación, timbre, aceptar, rechazar y colgar.
- Confirmar que Telecom recibe el ciclo de vida correcto.
- Confirmar que el usuario puede responder/rechazar desde la notificación.
- Confirmar audio bidireccional sin cortes importantes y con eco controlado.
- Confirmar que el historial refleja el resultado real.
- Confirmar fallback cuando el teléfono no está en LAN.
- Confirmar que SMS solo sirve como aviso/orden, no como audio de llamada.

### Recepción y continuidad
- Golpes reales, golpes falsos, televisión, música y ruido ambiental.
- Visitante que habla bajo, rápido o con acento cubano.
- Familiar no disponible, dispositivo desconectado y nadie responde.
- Reinicio del J4.
- Pérdida y recuperación de Wi-Fi.
- Llamada entrante del sistema telefónico mientras LIBIAMA escucha o reproduce audio.
- Reanudar recepción después de terminar una llamada.

## 13. Orden de implementación recomendado

No rediseñar todo de golpe sin conservar el comportamiento existente. Trabajar por fases:

1. Auditar y limpiar navegación, jerarquía visual y acciones duplicadas.
2. Consolidar Inicio, Recepción y Comunicación; agrupar el resto en Administrar.
3. Corregir el pipeline de audio y la detección de voz.
4. Implementar reconocimiento de voz realmente local y rehacer identificación de hablante.
5. Integrar llamadas con Android Telecom, notificación CallStyle y Activity entrante.
6. Mejorar el canal de audio bidireccional.
7. Unificar reglas, SMS, disponibilidad y escalamiento de visitas.
8. Optimizar para J4, Redmi A2 y Redmi 10A.
9. Ejecutar pruebas, corregir errores y entregar una compilación instalable.

## 14. Instrucción final para Google AI Studio

Lee primero el repositorio completo y este README. Compara cada punto con el código actual. Conserva lo que ya funcione, elimina duplicaciones y corrige las implementaciones incompletas.

No entregues solo pantallas nuevas ni un prototipo. Implementa los flujos reales, conecta todos los controles, actualiza manifiesto y dependencias cuando sea necesario, añade pruebas y compila.

No generes voz: las respuestas de LIBIAMA siempre serán audios reales precargados, grabados o importados. El reconocimiento de voz sirve únicamente para escuchar y comprender a las personas.

No inventes que una función está terminada si solo tiene una interfaz. Si una limitación de Android impide un comportamiento exacto, implementa el mejor fallback real y explica la limitación.

El resultado debe ser una sola aplicación LIBIAMA coherente, ligera, atractiva y realmente utilizable en el Samsung Galaxy J4, Redmi A2 y Redmi 10A.


---

## 15. Auditoría adicional: avisos, anuncios y notificaciones

Esta sección amplía y tiene prioridad sobre cualquier comportamiento anterior que contradiga estos requisitos.

### 15.1 No confundir los tres sistemas de aviso

LIBIAMA debe manejar por separado:

1. **Anuncios hablados en el centro J4:** audios grabados que escucha el visitante en la vivienda.
2. **Notificaciones Android:** avisos visibles y sonoros en la barra de los Redmi y del J4.
3. **Avisos internos LIBIAMA:** eventos enviados por Wi-Fi/Bluetooth a los dispositivos acompañantes, con confirmación de recepción.

Un anuncio hablado no demuestra que el familiar haya recibido una notificación. Una notificación Android no demuestra que el teléfono acompañante esté conectado. Cada canal debe tener su propio estado.

### 15.2 Defectos concretos encontrados en el código actual

La revisión estática encontró estos puntos que Google AI Studio debe corregir:

- `NotificationHelper` solo crea dos canales generales (centro y alertas). Separar, como mínimo, llamadas, visitas, mensajes de buzón, recordatorios, sistema/conexión y avisos informativos, con importancia apropiada y configuración independiente.
- `postAlert()` retorna silenciosamente cuando falta `POST_NOTIFICATIONS` en Android 13+. No debe desaparecer el aviso sin explicación: guardar el evento en la bandeja interna, reflejar el permiso faltante en Inicio/Diagnóstico y explicar cómo habilitarlo.
- El identificador de notificación actual se calcula a partir de la hora en un rango pequeño. Puede colisionar y reemplazar avisos distintos. Usar IDs estables por evento y una estrategia de agrupación por conversación/visita.
- Las notificaciones abren MainActivity de forma genérica. Deben abrir la visita, llamada, mensaje o dispositivo concreto mediante navegación profunda interna.
- No hay confirmación visual unificada de estados: creado, enviado por LAN, recibido por dispositivo, mostrado por Android, leído o atendido. No afirmar “entregado” solo porque el paquete salió del teléfono.
- Los avisos LAN fallidos se encolan, pero el estado de entrega y los reintentos necesitan límites, caducidad, deduplicación y una vista clara de pendientes.
- Los avisos de golpes pueden repetirse si el detector genera varios eventos cercanos. Incorporar agrupación temporal, enfriamiento configurable y detección de una misma visita para no bombardear con notificaciones.
- El flujo de golpe detectado reproduce un audio y envía una alerta, pero no inicia por sí mismo todo el ciclo de conversación y registro automático.
- Los recordatorios, alertas de visitas, SMS y mensajes LAN pasan por rutas diferentes. Unificar su registro en un modelo de evento y en una bandeja interna, sin perder sus acciones específicas.
- Los canales de notificación de Android son configurables por el usuario. Si este silencia un canal, la aplicación no debe intentar eludir esa decisión; debe mantener el evento en su bandeja interna.

### 15.3 Centro de notificaciones interno

Crear una bandeja de avisos dentro de LIBIAMA, persistente aunque el usuario descarte una notificación Android.

Cada evento tendrá:
- ID único.
- Tipo y prioridad.
- Fecha/hora.
- Origen: recepción, llamada, SMS, Bluetooth, Wi-Fi, automatización o sistema.
- Destinatario o dispositivo objetivo, si corresponde.
- Estado del envío y de la atención.
- Texto breve y datos relacionados.
- Acciones disponibles según el tipo.

Acciones rápidas posibles:
- Abrir visita.
- Llamar al centro.
- Marcar como atendido.
- Responder “voy”, “espera” o “no disponible”.
- Reproducir el mensaje recibido.
- Volver a intentar el envío si procede.

No incluir datos privados innecesarios en la pantalla bloqueada. Permitir ocultar el contenido sensible y mostrar solo “Nueva visita” o “Nuevo aviso de LIBIAMA”.

### 15.4 Canales Android y comportamiento

- Canal persistente del servicio del centro: importancia baja, sin sonido repetitivo.
- Llamadas internas: categoría de llamada y controles reales de responder/rechazar cuando Telecom lo permita.
- Visitas: prioridad alta configurable, agrupación por visita y acceso directo al evento.
- Mensajes de buzón: aviso informativo con acceso al mensaje.
- Recordatorios: prioridad normal y opciones de posponer/completar.
- Sistema y conectividad: avisos agrupados, no uno por cada paquete o latido de red.

Solicitar el permiso de notificaciones cuando sea necesario y explicar por qué. No pedirlo repetidamente ni bloquear el funcionamiento local si se deniega. La bandeja interna seguirá funcionando.

### 15.5 Anuncios hablados: biblioteca completa

Ampliar las situaciones de audio para cubrir como mínimo:
- Saludo inicial.
- Preguntar qué necesita el visitante.
- Solicitar que repita.
- Preguntar a quién busca.
- Confirmar que se entendió el nombre.
- Avisar que el familiar fue notificado.
- Informar que está ocupado.
- Pedir que espere.
- Informar que no está disponible.
- Recibir entregas y paquetes.
- Solicitar instrucciones para dejar un paquete.
- Ofrecer dejar un mensaje.
- Confirmar que el mensaje quedó registrado.
- Aviso de privacidad antes de grabar.
- Despedida.
- Horario nocturno.
- Situación urgente.
- Error de reconocimiento.
- Dispositivo familiar desconectado.
- Pérdida de Wi-Fi.
- Centro temporalmente no disponible.

Cada situación tendrá varias grabaciones reales, no una sola. El motor podrá seleccionar aleatoriamente sin repetir inmediatamente la misma grabación, usar prioridad o elegir por modo/horario. Si no hay un audio específico, usar uno genérico precargado. No crear frases nuevas con TTS ni unir fragmentos para simular una voz generada.

---

## 16. Reconocimiento de lenguaje: frases, palabras, alias e intenciones

### 16.1 Requisito principal

LIBIAMA no debe depender de que el usuario configure manualmente cada frase exacta. Debe reconocer distintas formas naturales de expresar la misma intención, incluyendo español cubano/caribeño, variaciones de pronunciación, diminutivos, palabras omitidas, pausas y errores normales del reconocimiento automático.

Para cada intención principal se debe incluir una biblioteca de **al menos 30 expresiones equivalentes** como conjunto inicial de pruebas. Las 30 frases son ejemplos y pruebas, no una lista rígida: el motor debe comprender expresiones nuevas mediante clasificación semántica local o reglas lingüísticas robustas. No exigir que el visitante memorice comandos.

Normalizar mayúsculas, tildes, signos, espacios, muletillas y variaciones frecuentes. Mantener el texto original para el historial. No confundir palabras parecidas ni ejecutar acciones sensibles por una coincidencia débil.

### 16.2 Intenciones que debe reconocer

Como mínimo:
- `SOLICITAR_PERSONA`
- `PREGUNTAR_DISPONIBILIDAD`
- `ENTREGA_PAQUETE`
- `DEJAR_MENSAJE`
- `AVISAR_A_PERSONA`
- `SOLICITAR_ESPERA`
- `RECHAZAR_ESPERA`
- `DESPEDIDA`
- `SALUDO`
- `REPETIR_PREGUNTA`
- `SOLICITAR_LLAMADA`
- `URGENCIA`
- `OTRO_MOTIVO`
- `NO_ENTENDIDO`

También extraer entidades o datos:
- Nombre o alias del familiar solicitado.
- Nombre del visitante, solo si lo dice claramente.
- Motivo.
- Contenido del mensaje.
- Tipo de entrega.
- Si desea esperar, dejar mensaje o recibir una llamada.
- Si autoriza grabación de audio.
- Nivel de confianza de cada dato.

### 16.3 Banco inicial: 30 formas de pedir a una persona

Todas deben resolverse como `SOLICITAR_PERSONA` cuando el nombre pueda identificarse:

1. ¿Está Marlon?
2. Busco a Marlon.
3. Quisiera hablar con Marlon.
4. ¿Puedo ver a Marlon?
5. Vengo a ver a Marlon.
6. ¿Se encuentra Marlon?
7. ¿Está por ahí Marlon?
8. Necesito hablar con Marlon.
9. ¿Me puede atender Marlon?
10. Dígale a Marlon que estoy aquí.
11. Avísele a Marlon que llegué.
12. Vengo a buscar a Marlon.
13. ¿Puedo comunicarme con Marlon?
14. Quiero localizar a Marlon.
15. ¿Está disponible Marlon?
16. ¿Puedo dejarle algo a Marlon?
17. Tengo que hablar un momento con Marlon.
18. Es para Marlon.
19. Pregunto por Marlon.
20. ¿Me comunica con Marlon?
21. ¿Marlon está en casa?
22. ¿Puedo hablar con él?
23. Vine por Marlon.
24. ¿Le puede llamar a Marlon?
25. Que salga Marlon cuando pueda.
26. Necesito que Marlon sepa que estoy aquí.
27. ¿Me hace el favor de avisarle a Marlon?
28. Quiero conversar con Marlon un momento.
29. Estoy buscando al señor Marlon.
30. ¿Quién puede avisarle a Marlon que lo estoy esperando?

El nombre del ejemplo es variable: sustituirlo por nombres y alias registrados. Reconocer también el nombre completo, primer nombre, apodos y alias configurados, evitando que un nombre parcial ambiguo seleccione a la persona equivocada.

### 16.4 Banco inicial: 30 formas de anunciar una entrega

Resolver como `ENTREGA_PAQUETE` y extraer el tipo de entrega si se menciona:

1. Vengo a entregar un paquete.
2. Traigo una encomienda.
3. Tengo un envío para la casa.
4. Soy el mensajero.
5. Traigo un paquete para Marlon.
6. Vengo con una entrega.
7. Es una correspondencia.
8. Traigo un documento.
9. Tengo un sobre para alguien de aquí.
10. Vengo a dejar un pedido.
11. Es un paquete que tienen que recibir.
12. Me mandaron a entregar esto.
13. Traigo una compra.
14. Es un envío de mensajería.
15. Vengo por una entrega pendiente.
16. Tengo algo para entregar.
17. ¿Quién puede recibir este paquete?
18. ¿Puedo dejar esta encomienda?
19. Traigo una caja para la familia.
20. Es un pedido a domicilio.
21. Vengo a entregar una carta.
22. Tengo un paquete contra entrega.
23. Me corresponde dejar un envío aquí.
24. Traigo un encargo.
25. Es una entrega de correo.
26. ¿Está la persona que recibe los paquetes?
27. Tengo una mercancía para entregar.
28. Vengo a dejar un paquete que solicitaron.
29. Necesito confirmar quién recibe esto.
30. ¿Me indica dónde puedo entregar este envío?

No afirmar que una entrega fue aceptada físicamente si solo se detectó que alguien la trae. Registrar “entrega anunciada” hasta que un familiar confirme la recepción.

### 16.5 Banco inicial: 30 formas de dejar un mensaje

Resolver como `DEJAR_MENSAJE`:

1. Quiero dejar un mensaje.
2. ¿Le puedo dejar dicho algo?
3. Dígale que vine.
4. Quiero que le pase una información.
5. ¿Puede anotarle un recado?
6. Tengo algo que decirle.
7. Déjele saber que estuve aquí.
8. Quiero dejarle un recadito.
9. ¿Le puede transmitir un mensaje?
10. Dígale que me llame cuando pueda.
11. Quiero que sepa que pasé por aquí.
12. No hace falta que salga, solo déjele dicho.
13. ¿Puedo grabar un mensaje?
14. Quiero dejarle una nota de voz.
15. Tengo un aviso para él.
16. Necesito que le comunique algo.
17. Por favor, dígale que lo busqué.
18. Anote que vine a verlo.
19. Quiero dejar constancia de que pasé.
20. ¿Le puede decir que vuelva a llamarme?
21. Dígale que tengo que hablar con él.
22. Quiero dejarle esta información.
23. ¿Puede guardar un recado para Marlon?
24. No lo moleste ahora, solo déjele un mensaje.
25. Quiero que le llegue este recado.
26. Avísele después que vine.
27. ¿Cómo puedo dejarle un mensaje?
28. Déjele saber que necesito hablar.
29. Tengo un recado para la familia.
30. Prefiero dejarle dicho y marcharme.

Si el visitante dicta un mensaje, transcribirlo y mostrarlo en el registro. Guardar audio solo con consentimiento explícito informado. La transcripción de texto no debe activar por sí sola una grabación de audio.

### 16.6 Banco inicial: 30 formas de pedir que avisen a alguien

Resolver como `AVISAR_A_PERSONA` y, si se menciona, extraer el familiar:

1. Avísale que estoy aquí.
2. Dígale que ya llegué.
3. ¿Puede avisarle que vine?
4. Hágale saber que lo estoy esperando.
5. Mándele un aviso, por favor.
6. Notifíquele que estoy en la puerta.
7. Que sepa que vine a buscarlo.
8. ¿Le puede dar el recado de que llegué?
9. Llámele y dígale que estoy aquí.
10. Envíele un aviso de mi parte.
11. Quiero que se entere de que llegué.
12. Comuníquele que lo estoy esperando.
13. Dígale que puede salir cuando quiera.
14. Avísele que tengo una visita para él.
15. Que alguien le diga que estoy aquí.
16. ¿Puede hacerle llegar este aviso?
17. Póngalo al tanto de que vine.
18. Dígale que necesito verlo.
19. Avísele cuando tenga un momento.
20. Que le llegue que estoy esperando.
21. Notifícale que estoy abajo.
22. Dígale que pasé por la casa.
23. ¿Puede localizarlo para avisarle?
24. Hágale saber que lo buscan.
25. Quiero que le llegue la notificación.
26. Avísele por el teléfono.
27. Dígale que hay alguien preguntando por él.
28. Que se comunique conmigo cuando pueda.
29. Envíele el aviso por LIBIAMA.
30. Por favor, notifíquele mi llegada.

### 16.7 Banco inicial: 30 formas de pedir que se espere o consultar disponibilidad

Resolver según contexto como `SOLICITAR_ESPERA` o `PREGUNTAR_DISPONIBILIDAD`:

1. ¿Puede esperar un momento?
2. No tengo prisa.
3. Puedo esperar aquí.
4. Dígale que lo espero.
5. ¿Está ocupado ahora?
6. ¿Cuándo puede atenderme?
7. ¿Está disponible?
8. ¿Tardará mucho?
9. Espero un ratito.
10. No hay problema, espero.
11. Dígale que no se apure.
12. Puedo volver más tarde.
13. ¿Está en casa ahora?
14. ¿Hay alguien que pueda atender?
15. ¿Puede recibirme después?
16. Quedo esperando su respuesta.
17. ¿Le viene bien ahora?
18. Si está ocupado, espero.
19. Puedo pasar en otro momento.
20. ¿Me puede decir si está disponible?
21. No importa, espero un poco.
22. Dígale que aquí estoy esperando.
23. ¿Puede atenderme alguien más?
24. ¿Hay que esperar mucho?
25. Puedo dejar el recado y marcharme.
26. Prefiero regresar después.
27. ¿Está atendiendo visitas?
28. Que me avise cuando pueda.
29. Me quedo aquí hasta que responda.
30. Si no puede ahora, no pasa nada.

No revelar ubicación exacta, movimientos ni rutinas de familiares. Responder únicamente con estados generales autorizados.

### 16.8 Otras bibliotecas obligatorias

Crear al menos 30 variantes por cada intención restante, con pruebas equivalentes a los bancos anteriores:
- Saludos y despedidas.
- Solicitar que repitan o hablen más despacio.
- Pedir una llamada interna.
- Indicar que no desea esperar.
- Avisar que se retira.
- Emergencia o solicitud de ayuda.
- Preguntar por horarios o disponibilidad.
- Entrega rechazada o no aceptada.
- Mensaje para varios familiares.
- Solicitudes que no corresponden a ninguna categoría.

La biblioteca debe ser editable y ampliable desde administración, pero no debe obligar a registrar manualmente todas las variantes para que el reconocimiento funcione. Guardar correcciones aprobadas como ejemplos de mejora local.

### 16.9 Prioridad, ambigüedad y confianza

- Detectar primero urgencias y solicitudes de ayuda; nunca clasificarlas como saludo o despedida por una coincidencia parcial.
- La mención de un nombre no basta para iniciar una llamada: debe existir una intención clara de localizar, avisar o hablar con esa persona.
- Si hay dos familiares con alias similares, preguntar con un audio grabado cuál de ellos busca.
- Si la frase es ambigua, hacer una pregunta breve con audio grabado y esperar respuesta.
- Si el reconocimiento es bajo, no ejecutar acciones irreversibles; pedir que repita.
- Separar confianza del texto, confianza de la intención y confianza de la extracción del nombre.
- No mostrar un porcentaje inventado ni afirmar que se comprendió algo que el motor no pudo verificar.

---

## 17. Recepción completamente automática y formulario inteligente

### 17.1 El formulario no debe ser un paso obligatorio

Actualmente `ReceptionScreen` mantiene campos manuales para nombre del visitante, persona solicitada y motivo. También exige pulsar “Guardar en Buzón de Visitas”. Esto debe dejar de ser el flujo normal.

El formulario debe ser un **registro automático generado por el sistema**. El visitante habla y LIBIAMA rellena los campos que pueda obtener con certeza. El usuario solo revisa o corrige si hace falta.

### 17.2 Datos que debe completar automáticamente

- Nombre del visitante: solo si lo pronuncia (“Soy Carlos”, “mi nombre es Ana”). Si no, registrar “Visitante sin identificar”.
- Familiar solicitado: nombre o alias reconocido contra Personas.
- Motivo: intención clasificada.
- Mensaje: texto dictado, si existe.
- Entrega: tipo de paquete/documento, si fue mencionado.
- Fecha y hora: del dispositivo.
- Audio: solo si existe consentimiento expreso para grabarlo.
- Estado: detectado, conversando, familiar avisado, esperando, mensaje guardado, finalizado o requiere revisión.
- Confianza de cada campo y origen del dato.

No inventar nombres, apellidos, motivos ni destinatarios para completar espacios vacíos. Los campos desconocidos deben quedar como “No indicado” o “Sin identificar”.

### 17.3 Flujo automático de principio a fin

1. El detector confirma un evento de puerta/visita y evita duplicados del mismo episodio.
2. El centro reproduce un saludo grabado adecuado al modo de la casa.
3. Inicia automáticamente una ventana breve de reconocimiento, sin exigir pulsar “Reconocer palabras”.
4. Hace una pregunta grabada si necesita saber qué desea el visitante.
5. Interpreta la respuesta y extrae los datos.
6. Si falta el nombre del visitante, puede preguntar “¿Me dice su nombre, por favor?”; si no responde, continúa sin bloquear el proceso.
7. Si falta el destinatario, pregunta a quién busca.
8. Si solicita a un familiar, consulta disponibilidad y dispositivo vinculado.
9. Envía la notificación/llamada interna y guarda el resultado real de entrega.
10. Si desea dejar un mensaje, captura el texto por reconocimiento y lo guarda automáticamente.
11. Si desea grabar su voz, reproduce primero el aviso de privacidad y exige consentimiento explícito antes de grabar.
12. Reproduce la confirmación hablada correspondiente.
13. Cierra el episodio cuando el visitante se despide, se retira o vence un tiempo configurable.
14. Guarda el registro completo y actualiza la bandeja de avisos.

El sistema no debe pedir al usuario que abra la app, escriba el nombre, seleccione al familiar o pulse Guardar para que la visita quede registrada.

### 17.4 Preguntas automáticas con audios pregrabados

Preparar clips separados para preguntas frecuentes, por ejemplo:
- “Buenas, ¿en qué podemos ayudarle?”
- “¿A quién viene a ver?”
- “¿Me puede decir su nombre?”
- “¿Se trata de una entrega?”
- “¿Desea dejarle un mensaje?”
- “¿Quiere que le avisemos?”
- “¿Puede repetirlo un poco más despacio?”
- “¿Desea esperar o prefiere dejar un recado?”
- “Su mensaje quedó registrado.”
- “Ya enviamos el aviso.”
- “En este momento no está disponible.”

Los audios deben ser grabaciones reales. Si una pregunta necesita el nombre dinámico, usar una formulación genérica que no requiera pronunciarlo.

### 17.5 Consentimiento y privacidad

- No grabar audio ambiente de manera indiscriminada.
- No guardar una nota de voz sin informar y obtener consentimiento afirmativo.
- El reconocimiento temporal para entender una petición no debe convertirse automáticamente en almacenamiento permanente de audio.
- Si el visitante no autoriza grabación, guardar solo los datos/transcripción necesarios para el recado, si corresponde, y permitir que se retire sin dejar audio.
- No usar reconocimiento facial ni identificar visitantes por rasgos físicos.
- No inferir el nombre del visitante por su voz.
- Mantener la opción de borrar un registro y sus archivos asociados.

### 17.6 Registro automático y revisión

Cada visita crea un registro incluso si solo se detectó un golpe y nadie respondió. Diferenciar:
- Visita detectada sin conversación.
- Visitante conversó, pero no dio su nombre.
- Visitante solicitó a un familiar.
- Familiar avisado.
- Familiar no disponible.
- Mensaje de texto guardado.
- Audio guardado con consentimiento.
- Entrega anunciada.
- Visita finalizada.
- Interpretación pendiente de revisión.

La pantalla Recepción debe mostrar el episodio actual como una ficha que se actualiza sola. El buzón debe llenarse automáticamente, no depender de un formulario manual.

---

## 18. Motor de conversación y automatización por estados

Implementar una máquina de estados explícita para cada episodio de recepción. No usar una cadena de callbacks sueltos ni disparar todas las acciones al detectar una palabra.

Estados mínimos:
- `IDLE`
- `VISIT_DETECTED`
- `GREETING_PLAYING`
- `LISTENING`
- `UNDERSTANDING`
- `ASKING_CLARIFICATION`
- `VISITOR_IDENTIFIED`
- `RESIDENT_RESOLVED`
- `NOTIFYING_RESIDENT`
- `WAITING_FOR_RESIDENT`
- `MESSAGE_CAPTURE`
- `MESSAGE_SAVED`
- `VISIT_COMPLETED`
- `NEEDS_ATTENTION`
- `CANCELLED`

Reglas:
- Cada episodio tiene ID propio y hora de inicio.
- Un evento de golpe repetido dentro de la misma ventana se asocia al episodio activo.
- Una respuesta del visitante solo puede avanzar el estado válido actual.
- No llamar a un familiar por una frase de saludo o por una mención casual de su nombre.
- No ejecutar dos veces la misma acción por resultados parciales/finales duplicados del reconocedor.
- Si el motor pierde el micrófono, informar, liberar recursos y pasar a una alternativa segura.
- Si se interrumpe por llamada telefónica, alarma o audio del sistema, pausar y reanudar cuando sea posible.
- Mantener timeout y máximo de repeticiones configurables para no quedar escuchando indefinidamente.
- Registrar por qué se tomó cada decisión y qué dato la originó.

El motor de automatizaciones debe reaccionar a eventos concretos del episodio: visita detectada, intención clasificada, familiar resuelto, aviso entregado, no respuesta, mensaje guardado y visita finalizada. No ejecutar todas las reglas genéricas de “visita detectada” varias veces por el mismo episodio.

---

## 19. Correcciones adicionales de arquitectura detectadas

1. **Reconocimiento limitado:** el parser actual selecciona la primera frase configurada que aparece como subcadena y luego aplica listas pequeñas de palabras. No es suficiente para frases naturales, orden variable, negaciones o intenciones combinadas. Sustituirlo por un clasificador de intención + extracción de entidades + confianza, con fallback local basado en reglas.
2. **Disponibilidad engañosa:** `isAvailableOnDevice()` usa `SpeechRecognizer.isRecognitionAvailable()`, que indica disponibilidad de un reconocedor del sistema, no que exista un modelo español offline. Cambiar nombre y comprobaciones para no confundir ambas capacidades.
3. **Idioma fijo:** retirar `es-MX` como idioma permanente. Configurar español con pruebas reales de acento cubano/caribeño y seleccionar el modelo local disponible. No afirmar offline sin prueba con datos y Wi-Fi apagados.
4. **Captura manual:** el botón “Reconocer Palabras” y el campo “Interpretar” son útiles para diagnóstico, pero no pueden ser requisitos del funcionamiento cotidiano. Moverlos a Diagnóstico.
5. **Registro manual:** quitar el formulario como vía principal de registro de visitas. Mantener una edición posterior para corregir datos, no para crear el registro desde cero.
6. **Avisos sin correlación:** cada aviso debe relacionarse con el episodio, persona y dispositivo correctos. No enviar notificaciones genéricas que luego no se puedan asociar con una visita.
7. **Automatizaciones duplicadas:** el golpe detectado y la intención reconocida pueden activar `VISITA_DETECTADA` por separado. Introducir un evento único de episodio y disparadores específicos para cada fase.
8. **Llamada sin contexto estructurado:** las invitaciones deben transportar el ID del episodio, nombre del visitante si se conoce, destinatario y motivo. Si no se conoce el nombre, indicar “Visitante sin identificar”; no inventarlo.
9. **Errores de entrega:** diferenciar intento, envío, confirmación del dispositivo y respuesta humana. Una llamada iniciada no significa contestada; una notificación publicada no significa leída.
10. **Buzón:** conservar el consentimiento para grabaciones, pero permitir guardar automáticamente un mensaje de texto sin exigir la grabación de audio.
11. **Persistencia:** usar Room para episodios, turnos de conversación, eventos de notificación y estados de entrega. Sobrevivir a cierre inesperado o reinicio sin duplicar acciones.
12. **Pruebas actuales insuficientes:** los tests de ejemplo no prueban una conversación completa ni las 30 variantes por intención. Añadir pruebas unitarias de frases, extracción, negación, nombres similares, confianza y transición de estados.

---

## 20. Pruebas de aceptación nuevas y obligatorias

Google AI Studio no debe marcar estas funciones como terminadas solo porque aparezcan en la interfaz.

### Reconocimiento
- Ejecutar al menos 30 expresiones distintas por cada intención principal.
- Probar nombres completos, primeros nombres, apodos y alias.
- Probar tildes, pronunciación cubana, ruido, frases cortadas, muletillas y errores de ASR.
- Probar negaciones: “no busco a Marlon”, “no quiero dejar mensaje”, “no voy a esperar”.
- Probar menciones casuales: “el otro día hablé con Marlon” no debe iniciar una llamada.
- Probar dos familiares con nombres parecidos.
- Probar frases no reconocidas y comprobar que LIBIAMA pregunta o usa un fallback, sin ejecutar una acción incorrecta.

### Automatización de recepción
- Tocar la puerta y completar una visita sin tocar la pantalla.
- Registrar visitante con nombre pronunciado.
- Registrar visitante sin nombre sin inventarlo.
- Extraer destinatario y motivo.
- Preguntar automáticamente cuando falta un dato esencial.
- Guardar un recado de texto sin grabar audio.
- Rechazar grabación si no hay consentimiento.
- Completar la ficha y el buzón sin pulsar “Guardar”.
- Evitar duplicar el mismo episodio si hay varios golpes seguidos.
- Interrumpir la conversación y recuperarla después de una llamada del sistema.

### Notificaciones y anuncios
- Notificar a los tres teléfonos según rol y conexión.
- Probar permiso de notificaciones concedido y denegado.
- Probar canales silenciados por el usuario.
- Confirmar que el evento queda en la bandeja interna aunque Android no muestre la notificación.
- Probar agrupación de múltiples golpes/avisos.
- Probar acceso directo al episodio correcto desde una notificación.
- Probar dispositivos desconectados, cola pendiente, reintento y caducidad.
- Verificar que no se informa “leído” o “atendido” sin confirmación.
- Confirmar que los anuncios hablados se reproducen desde archivos grabados y que existen alternativas cuando falta un clip.

### Calidad y privacidad
- No transcribir conversaciones domésticas de forma continua.
- No guardar audio sin consentimiento.
- No inventar nombres ni datos desconocidos.
- No revelar la ubicación exacta ni rutinas de los familiares.
- No generar voz mediante TTS.
- Mantener el funcionamiento básico local sin Internet.

---

## 21. Orden de implementación actualizado

Integrar estos requisitos en el plan de trabajo y no tratarlos como extras opcionales:

1. Auditar notificaciones, eventos, permisos y bandeja interna.
2. Diseñar el modelo de episodio de visita y la máquina de estados.
3. Crear la biblioteca de intenciones y frases equivalentes, con 30 pruebas mínimas por intención principal.
4. Implementar clasificación de intención y extracción de entidades con confianza.
5. Conectar detección de golpes con saludo, escucha automática y conversación por turnos.
6. Implementar el formulario automático y el buzón generado desde el episodio.
7. Conectar avisos, llamadas y escalamiento con el mismo ID de visita.
8. Añadir consentimiento explícito para audio y política de retención/borrado.
9. Crear audios grabados para todas las preguntas, respuestas y fallbacks.
10. Ejecutar las pruebas de aceptación en Galaxy J4, Redmi A2 y Redmi 10A.

### Instrucción adicional para Google AI Studio

No conserves el formulario manual como paso obligatorio ni presentes los botones de prueba como el funcionamiento principal. El usuario no debe escribir el nombre del visitante, seleccionar al familiar, redactar el motivo ni pulsar Guardar para que LIBIAMA procese una visita. La app debe conversar por turnos con audios pregrabados, extraer los datos que realmente se dijeron, completar el episodio y enviar los avisos automáticamente.

No inventes datos para rellenar campos. Si falta información, pregunta con un audio grabado; si no se obtiene respuesta, guarda el dato como desconocido y continúa con el flujo seguro.

La biblioteca de frases debe cubrir como mínimo 30 expresiones equivalentes por intención principal, pero la comprensión no puede limitarse a comparar frases literales. Implementa pruebas automatizadas y demuestra los resultados.

La bandeja interna debe conservar cada evento aunque Android bloquee o el usuario silencie las notificaciones. Cada estado de entrega debe corresponder a una confirmación real.

Todo esto es una especificación para implementar y probar. Se han iniciado cambios Android en la rama `libiama-100-mejoras`, pero aún no se ha completado una compilación ni una validación física.


---

## 22. Revisión de 100 mejoras priorizadas

Se creó **[100_MEJORAS_LIBIAMA.md](100_MEJORAS_LIBIAMA.md)** con 100 mejoras concretas organizadas en diez áreas: voz y conversación, detección de puerta, recepción automática, audios, interfaz, notificaciones, llamadas, dispositivos, privacidad y pruebas.

El documento distingue explícitamente los cambios de código ya aplicados en la rama `libiama-100-mejoras` de los trabajos pendientes. No se considera que las 100 mejoras estén terminadas hasta implementar y verificar cada una.

**Importante:** el inventario actual del repositorio contiene seis archivos WAV. La biblioteca de 21 situaciones todavía necesita audios humanos diferenciados, con procedencia y licencia verificadas. No se utilizará TTS ni se presentarán recursos inexistentes como terminados.


---

## 23. Primeras mejoras implementadas: BLE y protección de datos

En la rama `libiama-100-mejoras` se inició la implementación real de estas funciones:

- Nuevo `BluetoothLePresenceManager`: escaneo BLE filtrado por el UUID de servicio de LIBIAMA y anuncios BLE de bajo consumo sin publicar el nombre ni datos personales.
- El servicio Hub inicia y detiene el componente BLE junto con su ciclo de vida.
- Las detecciones BLE se mantienen como señales no autenticadas: **no identifican propietarios ni activan por sí solas el estado “en casa”**.
- Los paquetes LAN `PING` ahora también requieren firma y nonce válidos.
- Se retiró el fallback destructivo de Room que podía borrar todas las tablas cuando faltaba una migración.

### Pendiente antes de producción

- Crear GATT y un emparejamiento autenticado por instalación.
- Guardar los vínculos propietarios-dispositivos y permitir revocarlos.
- Crear migraciones Room explícitas antes de cambiar el número de versión de la base de datos.
- Solicitar y gestionar permisos BLE desde la interfaz, y validar escaneo/anuncio en segundo plano en cada teléfono.
- Compilar y ejecutar pruebas. Estos cambios todavía no cuentan con una compilación verificada ni pruebas en J4, Redmi A2 y Redmi 10A.
