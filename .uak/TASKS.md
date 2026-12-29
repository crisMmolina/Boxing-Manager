# TASKS · SIGEBOX v1 (spec `docs/specs/001-sigebox/`)

State lives on the `claims` branch (`uak status`); this file holds only tasks.
Prefijos: CORE (núcleo compartido `core/`), AND (app del juez `android/`, humano cris), DSK (central `central/`, humano zoe), DSN (diseño), QA, DOC. Specs: `docs/specs/001…005`.
Cada tarea empieza con una prueba que falla. Contratos en `core/schemas/` y `core/src/main/java/com/sigebox/core/protocol/`.
En Windows (zoe) los comandos `Verify` se corren en Git Bash.

## CORE-001 · Build de core y CI

- **Type:** setup
- **Priority:** P0
- **Estimate:** 1 h
- **Rubric / Spec:** ADR 0001 · `docs/specs/001-sigebox/plan.md`
- **Depends on:** None
- **Paths:** core/build.gradle.kts, core/settings.gradle.kts, core/gradle.properties, core/gradle/, core/gradlew, core/gradlew.bat, core/src/test/java/com/sigebox/core/SmokeTest.java, .github/workflows/ci.yml
- **Freeze-Allowed:** no
- **Acceptance:**
  - `core/` es un build Gradle independiente (wrapper Gradle 9.1+ propio), `java-library`, `group = com.sigebox`, `release = 17`, sin dependencias de Android ni JavaFX
  - Dependencias declaradas de una vez: Gson (JSON), JUnit 5, networknt json-schema-validator (solo test); JaCoCo con verificación de 80 % de líneas
  - CI de GitHub Actions corre `core/gradlew -p core build` en ubuntu y windows
- **Verify:** `core/gradlew -p core build`
- **Next step:** copiar el wrapper de Gradle a `core/` y crear `core/settings.gradle.kts` con `rootProject.name = "core"`

## CORE-002 · Contrato: modelo, mensajes WS y JSON Schema

- **Type:** contract
- **Priority:** P0
- **Estimate:** 3 h
- **Rubric / Spec:** IDEA §6 · plan.md §Contracts
- **Depends on:** CORE-001
- **Paths:** core/src/main/java/com/sigebox/core/model/, core/src/main/java/com/sigebox/core/protocol/, core/schemas/, core/src/test/java/com/sigebox/core/protocol/, core/src/test/resources/, demo_data/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Records Java para Pelea, LugarJuez, Round, TarjetaRound, VersionTarjeta, TarjetaFinal, Terminacion, Resultado, EventoBitacora (IDEA §6) y enums de estado
  - Un DTO por mensaje (`JOIN` … `PONG`), todos con `v`, `id` (UUID) y `type`; `Messages.encode/decode` con Gson; `JoinUri` parsea y arma `sigebox://join?h=&p=&s=&seat=&t=`
  - Un `*.schema.json` por mensaje en `core/schemas/`; una prueba valida que cada DTO serializado pasa su Schema y que un mensaje con campo extra o faltante falla
  - `demo_data/pelea_referencia.json` con la pelea de IDEA §3 (resultado esperado: Roja, dividida 2–1) y fixtures de mensajes de ejemplo
- **Verify:** `core/gradlew -p core test`
- **Next step:** escribir `ProtocolSchemaTest` con un `SUBMIT_ROUND` de ejemplo que todavía no compila

## CORE-003 · Validación y cálculo del resultado

- **Type:** feature
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** RC-xx · IDEA §5 · criterio "Resultado igual al cálculo a mano"
- **Depends on:** CORE-002
- **Paths:** core/src/main/java/com/sigebox/core/validation/, core/src/main/java/com/sigebox/core/scoring/, core/src/test/java/com/sigebox/core/validation/, core/src/test/java/com/sigebox/core/scoring/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `ScoreValidator`: solo enteros 0–10 por esquina, sin valor por defecto; rechaza juez/round/pelea que no corresponden a la sesión
  - `ResultCalculator`: total por juez, ganador por juez (igual = empate), resultado final por mayoría (igual = empate), tipo unánime / mayoritaria / dividida; terminación extraordinaria da el resultado por motivo; decisión técnica con rounds cerrados; cuenta enviadas, tardías, capturadas y corregidas (última versión)
  - Pruebas: 1 a 5 jueces, empates, cada tipo de decisión, cada motivo de terminación, pelea de referencia (`demo_data/pelea_referencia.json` → Roja dividida 2–1) y 12 rounds × 5 jueces contra cálculo a mano
  - Cobertura de `core` ≥ 80 %
- **Verify:** `core/gradlew -p core test jacocoTestCoverageVerification`
- **Next step:** `ResultCalculatorTest.peleaDeReferencia()` leyendo `demo_data/pelea_referencia.json`

## CORE-004 · Entradas de las pruebas de core y plan con CHALLENGE

- **Type:** fix
- **Priority:** P1
- **Estimate:** 30 min
- **Rubric / Spec:** follow-up de CORE-001 y CORE-002 (revisión de seguridad) · `docs/specs/001-sigebox/plan.md`
- **Depends on:** CORE-001, CORE-002
- **Paths:** core/build.gradle.kts, docs/specs/001-sigebox/plan.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - `tasks.test` declara `core/schemas/` y `demo_data/` como entradas (ruta relativa): cambiar o romper un fixture o un Schema vuelve a correr las pruebas en lugar de quedar UP-TO-DATE o salir de la caché
  - `plan.md` §Contracts lista los 16 mensajes (con `CHALLENGE`) y la fila Spoofing del STRIDE describe la llave EC P-256 del teléfono, el nonce por conexión y `DeviceProof`
- **Verify:** `core/gradlew -p core build`
- **Next step:** romper `demo_data/mensajes/PING.json` y comprobar que `core/gradlew -p core test` ya no queda UP-TO-DATE

## AND-001 · Setup de la app del juez (Android)

- **Type:** setup
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** ADR 0001 · IDEA §9 (stack juez)
- **Depends on:** CORE-001
- **Paths:** build.gradle.kts, settings.gradle.kts, gradle.properties, gradle/, gradlew, gradlew.bat, app/build.gradle.kts, app/proguard-rules.pro, app/src/main/AndroidManifest.xml, app/src/main/java/com/example/, app/src/main/java/com/sigebox/juez/MainActivity.java, app/src/main/java/com/sigebox/juez/SigeboxApp.java, app/src/main/res/values/strings.xml, app/src/main/res/values/themes.xml, app/src/main/res/values/colors.xml, app/src/main/res/values-night/, app/src/main/res/layout/activity_main.xml, app/src/test/java/com/example/, app/src/test/java/com/sigebox/juez/SmokeTest.java, app/src/androidTest/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Paquete y `applicationId` `com.sigebox.juez` (se borra `com.example.box`), minSdk 26, compile/targetSdk actuales, Java 17, Gradle y AGP actualizados
  - `settings.gradle.kts` hace `includeBuild("core")`; `app` depende de `com.sigebox:core`
  - Dependencias declaradas de una vez: Material, OkHttp, Room (+ annotationProcessor), CameraX, ML Kit Barcode Scanning (modelo incluido), JUnit, Robolectric/Mockito para pruebas locales
  - El Manifest declara permisos (INTERNET, CAMERA, VIBRATE, ACCESS_NETWORK_STATE, CHANGE_NETWORK_STATE, ACCESS_WIFI_STATE), `usesCleartextTraffic` solo para LAN y de antemano todas las Activities: `TermsActivity`, `JoinActivity`, `ScanActivity`, `WaitingActivity`, `ScoreActivity`, `LateScoreActivity`, `FinalCardActivity` (clases vacías creadas por cada tarea dueña)
  - Strings por feature en archivos separados (`strings_join.xml`, `strings_score.xml`, …); `values/strings.xml` solo con `app_name` = SIGEBOX Juez
- **Verify:** `./gradlew :app:assembleDebug :app:testDebugUnitTest`
- **Next step:** actualizar el wrapper de Gradle y AGP, luego renombrar el paquete en `app/build.gradle.kts`

## DSN-001 · Guía visual de las dos apps

- **Type:** contract
- **Priority:** P0
- **Estimate:** 1 h
- **Rubric / Spec:** criterios "Sin totales visibles", "Emparejar en < 2 min" · IDEA §0 (sin logotipo, espacio reservado)
- **Depends on:** None
- **Paths:** docs/DESIGN.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Paleta (rojo/azul de esquina accesibles en sol y en arena oscura, contraste AA), tipografía, tamaños mínimos de toque (≥ 64 dp en el teclado del juez)
  - Bocetos en texto de cada pantalla: juez (términos, unión, espera, puntuación, tardío, tarjeta final) y central (crear pelea, aprobación, rounds, terminación, resultado, bitácora)
  - Textos en español (México) para estados: Pendiente, Enviado, Tardío, Corregido, Conectado, Esperando aprobación
- **Verify:** `test -s docs/DESIGN.md`
- **Next step:** escribir la tabla de colores y el boceto de `ScoreActivity`

## AND-002 · Spike: hotspot sin internet y bindProcessToNetwork

- **Type:** spike
- **Priority:** P0
- **Estimate:** 30 min
- **Rubric / Spec:** IDEA §7 (red local sin router, mantener Wi‑Fi sin internet)
- **Depends on:** None
- **Paths:** docs/spikes/AND-002.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Documenta si con el hotspot de un Galaxy A37 (sin SIM/datos) la laptop y 2 teléfonos se ven entre sí (ping + WebSocket de prueba al puerto 8765)
  - Documenta si `ConnectivityManager.bindProcessToNetwork` mantiene el socket en Android 16 cuando la red no tiene internet
  - Si falla: respaldo elegido (router de viaje) registrado con `uak decision`
- **Verify:** `test -s docs/spikes/AND-002.md`
- **Next step:** activar el hotspot y probar `ping` desde la laptop al teléfono cliente

## AND-003 · Cliente WebSocket, bandeja de salida y reconexión

- **Type:** feature
- **Priority:** P0
- **Estimate:** 5 h
- **Rubric / Spec:** criterio "Ninguna calificación enviada se pierde" · IDEA §5 confiabilidad
- **Depends on:** AND-001, CORE-002
- **Paths:** app/src/main/java/com/sigebox/juez/net/, app/src/main/java/com/sigebox/juez/data/, app/src/test/java/com/sigebox/juez/net/, app/src/test/java/com/sigebox/juez/data/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `JudgeConnection` (OkHttp WebSocket) con reconexión automática y backoff; al reconectar envía `HELLO` y aplica `STATE`
  - Room `outbox`: cada mensaje se guarda antes de enviarse y se reenvía hasta recibir `ACK` con su `id`; sobrevive a cerrar la app a la fuerza
  - `bindProcessToNetwork` a la red Wi‑Fi del hotspot (según AND-002); `PING/PONG` para detectar caída
  - Expone a la UI un `LiveData`/listener de estado (conectado, esperando aprobación, round abierto/cerrado, pendiente de ACK)
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** prueba de `Outbox` que encola un `SUBMIT_ROUND` y lo marca acked solo al recibir su `ACK`

## AND-004 · Términos, unión por QR o código y espera de aprobación

- **Type:** feature
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** RJ-01, RJ-12 · demo paso 2 · criterio "Emparejar 3 jueces en < 2 min"
- **Depends on:** AND-001, CORE-002
- **Uses contract:** AND-003, DSN-001
- **Paths:** app/src/main/java/com/sigebox/juez/join/, app/src/main/java/com/sigebox/juez/terms/, app/src/main/res/layout/activity_terms.xml, app/src/main/res/layout/activity_join.xml, app/src/main/res/layout/activity_scan.xml, app/src/main/res/layout/activity_waiting.xml, app/src/main/res/values/strings_join.xml, app/src/test/java/com/sigebox/juez/join/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Primer uso: términos y aviso de privacidad simplificado; sin aceptar no se continúa
  - `ScanActivity` (CameraX + ML Kit, sin internet) lee `sigebox://join?...`; alternativa: código de 6 dígitos + host
  - El juez escribe su nombre → `JOIN` → "Esperando aprobación" → con `JOIN_APPROVED` abre `ScoreActivity`; `JOIN_REJECTED` muestra el motivo
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** prueba de `JoinUri` → `JoinRequest` con nombre vacío rechazado

## AND-005 · Pantalla de puntuación, corrección y tarjeta final

- **Type:** feature
- **Priority:** P0
- **Estimate:** 5 h
- **Rubric / Spec:** RJ-05 · demo pasos 3 y 6 · criterios "Solo enteros 0–10" y "Sin totales visibles"
- **Depends on:** AND-003, CORE-003
- **Paths:** app/src/main/java/com/sigebox/juez/score/, app/src/main/java/com/sigebox/juez/finalcard/, app/src/main/res/layout/activity_score.xml, app/src/main/res/layout/activity_final_card.xml, app/src/main/res/values/strings_score.xml, app/src/test/java/com/sigebox/juez/score/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Teclado numérico grande para una mano: Roja y Azul 0–10, sin valor por defecto; "Enviar round" deshabilitado hasta tener ambos válidos (`ScoreValidator` de core)
  - Muestra el round actual y el estado (enviado / pendiente de ACK); nunca totales ni ganador
  - Con el round abierto el juez puede corregir; cada corrección es un `SUBMIT_ROUND` nuevo con versión
  - Al final, `FinalCardActivity` muestra solo su propia tarjeta y envía `SUBMIT_FINAL_CARD`
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** prueba de `ScoreViewModel`: con solo Roja = 10 el botón Enviar está deshabilitado

## AND-006 · Round cerrado sin calificar: vibración y calificación obligatoria

- **Type:** feature
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** demo paso 4 · criterio "Round sin calificar: vibración y calificación exigida"
- **Depends on:** AND-005
- **Paths:** app/src/main/java/com/sigebox/juez/late/, app/src/main/res/layout/activity_late_score.xml, app/src/main/res/values/strings_late.xml, app/src/test/java/com/sigebox/juez/late/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Al recibir `ROUND_CLOSED` de un round que el juez no envió: vibra y abre `LateScoreActivity` a pantalla completa, sin poder salir hasta enviar
  - El envío va marcado `late: true` y pasa por la bandeja de salida
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** prueba: `ROUND_CLOSED` del round 3 sin envío propio → se pide `LateScoreActivity`

## DSK-001 · Setup de la central (BOXCENTRAL, JavaFX)

- **Type:** setup
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** ADR 0001 · IDEA §9 (stack central)
- **Depends on:** CORE-001
- **Paths:** BOXCENTRAL/build.gradle.kts, BOXCENTRAL/settings.gradle.kts, BOXCENTRAL/gradle.properties, BOXCENTRAL/gradle/, BOXCENTRAL/gradlew, BOXCENTRAL/gradlew.bat, BOXCENTRAL/src/main/java/com/sigebox/central/App.java, BOXCENTRAL/src/main/java/com/sigebox/central/ui/Screens.java, BOXCENTRAL/src/main/resources/com/sigebox/central/app.css, BOXCENTRAL/src/test/java/com/sigebox/central/SmokeTest.java, BOXCENTRAL/judge-sim/build.gradle.kts
- **Freeze-Allowed:** no
- **Acceptance:**
  - Build Gradle independiente (wrapper 9.1+), toolchain JDK 25, plugin `org.openjfx.javafxplugin` con JavaFX 25, `application` con `mainClass = com.sigebox.central.App`
  - `settings.gradle.kts` hace `includeBuild("../core")` e incluye el subproyecto `judge-sim`
  - Dependencias declaradas de una vez: Javalin 7, sqlite-jdbc, ZXing (core + javase), OpenPDF, SLF4J simple, JUnit 5, TestFX (opcional)
  - Tarea `jpackage` configurada (se ejecuta solo en Windows) para .msi/.exe con runtime incluido
  - `App` abre una ventana "SIGEBOX · Central" con navegación por `Screens` (registro de pantallas que agregan las demás tareas)
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL build`
- **Next step:** crear `BOXCENTRAL/settings.gradle.kts` con `includeBuild("../core")`

## DSK-002 · Spike: servidor WebSocket en Windows 11 + firewall + jpackage

- **Type:** spike
- **Priority:** P0
- **Estimate:** 30 min
- **Rubric / Spec:** IDEA §7 (servidor local, instalador sin Java)
- **Depends on:** None
- **Paths:** docs/spikes/DSK-002.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Documenta: Javalin 7 WS en el puerto 8765 accesible desde un teléfono en el hotspot; la regla de firewall de Windows necesaria (comando `netsh` exacto)
  - Documenta si jpackage (JDK 25) genera el .msi/.exe y qué requiere (WiX)
  - Si Javalin falla: respaldo Java-WebSocket registrado con `uak decision`
- **Verify:** `test -s docs/spikes/DSK-002.md`
- **Next step:** un `main` mínimo de Javalin con un endpoint `/ws` de eco

## DSK-003 · Persistencia SQLite WAL y recuperación

- **Type:** feature
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** criterio "Ninguna calificación se pierde" · plan.md §Data
- **Depends on:** DSK-001, CORE-002
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/db/, BOXCENTRAL/src/main/resources/db/, BOXCENTRAL/src/test/java/com/sigebox/central/db/
- **Freeze-Allowed:** no
- **Acceptance:**
  - SQLite en modo WAL en la carpeta de datos del usuario; migraciones `V1__init.sql` con todas las tablas de plan.md §Data
  - Repositorios para cada entidad + `ProcessedMessages` (idempotencia por `id`) + `EventLog.append(...)`
  - `RecoveryService.load()` reconstruye la pelea activa y su round actual tras un cierre forzado
  - Pruebas contra un archivo SQLite real temporal, incluida una escritura seguida de "kill" simulado y reapertura
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.db.*'`
- **Next step:** prueba que guarda una `TarjetaRound`, cierra la conexión y la vuelve a leer

## DSK-004 · Servidor WebSocket: unión, rounds, ACK idempotente y STATE por juez

- **Type:** feature
- **Priority:** P0
- **Estimate:** 6 h
- **Rubric / Spec:** demo pasos 2–5 · criterios "≤ 1 s", "Un juez no ve la tarjeta de otro", "servidor rechaza mensajes manipulados"
- **Depends on:** DSK-003, CORE-003
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/server/, BOXCENTRAL/src/test/java/com/sigebox/central/server/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Javalin 7 WS en el puerto 8765 (configurable); `JOIN` con token de un solo uso → `JOIN_PENDING`; la central aprueba/rechaza → `JOIN_APPROVED`/`JOIN_REJECTED`
  - `SUBMIT_ROUND`/`SUBMIT_FINAL_CARD`: valida con `ScoreValidator`, persiste (DSK-003) y solo después envía `ACK`; mensaje repetido → mismo `ACK` sin duplicar
  - `HELLO` → `STATE` filtrado: solo los datos del propio juez; nunca totales
  - Difunde `ROUND_OPENED`, `ROUND_CLOSED`, `FIGHT_ENDED`, `FIGHT_CLOSED`; `PING/PONG`; límite de tamaño de mensaje; ningún mensaje de control se acepta desde un juez
  - API interna (`ServerEvents`) para que la UI vea conexiones y envíos
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.server.*'`
- **Next step:** prueba: dos `SUBMIT_ROUND` con el mismo `id` producen un solo registro y dos `ACK`

## DSK-005 · Crear pelea, QR por lugar y aprobación de jueces

- **Type:** feature
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** RO-xx · demo pasos 1–2
- **Depends on:** DSK-004, DSK-011
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/ui/setup/, BOXCENTRAL/src/main/java/com/sigebox/central/service/FightService.java, BOXCENTRAL/src/test/java/com/sigebox/central/service/FightServiceTest.java, BOXCENTRAL/src/main/java/com/sigebox/central/server/SeatTokens.java, BOXCENTRAL/src/test/java/com/sigebox/central/server/SeatTokensTest.java (ampliado por zoe, 2026-10-25: código manual del contrato AND-004)
- **Freeze-Allowed:** no
- **Acceptance:**
  - Formulario: esquina roja, esquina azul, rounds (1–12), jueces (1–5)
  - Un QR (ZXing) + código de 6 dígitos por lugar con la URI `sigebox://join?...` (IP local detectada)
  - Lista de lugares: "Juez 2 · María López · Conectado / Esperando aprobación" con botones Aprobar/Rechazar
  - Contrato AND-004: `fightId` corto (≤ 8 caracteres), huella corta del teléfono (8 hex, "AB12 CD34") junto a Aprobar; `SeatTokens` acepta el código de 6 dígitos además del token del QR y limita los intentos con código por conexión
  - Pantalla según `docs/DESIGN.md` v2 §7.1 (componentes de DSK-011)
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.service.FightServiceTest' --tests 'com.sigebox.central.server.*'`
- **Next step:** prueba de `FightService.create` que rechaza 13 rounds

## DSK-006 · Control de rounds, faltantes, cierre forzado y resumen parcial

- **Type:** feature
- **Priority:** P0
- **Estimate:** 5 h
- **Rubric / Spec:** RO-07 · demo pasos 3–4 · criterios "Sin totales visibles", "Cierre forzado con doble confirmación"
- **Depends on:** DSK-004
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/ui/rounds/, BOXCENTRAL/src/main/java/com/sigebox/central/service/RoundService.java, BOXCENTRAL/src/test/java/com/sigebox/central/service/RoundServiceTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Abrir/cerrar round; casilla por juez: Pendiente / Enviado / Tardío / Corregido, actualizada en ≤ 1 s
  - Cerrar con faltantes: confirmar + escribir AVANZAR; queda registrado como cierre forzado
  - Nunca muestra totales ni ganador; "Ver resumen parcial" discreto con confirmación, visible 15 s y registrado en bitácora
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.service.RoundServiceTest'`
- **Next step:** prueba: `closeRound` con un juez faltante sin la palabra AVANZAR lanza error

## DSK-007 · Terminación extraordinaria y corrección/captura desde papel

- **Type:** feature
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** RO-08, RO-09
- **Depends on:** DSK-003, CORE-003
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/ui/termination/, BOXCENTRAL/src/main/java/com/sigebox/central/ui/correction/, BOXCENTRAL/src/main/java/com/sigebox/central/service/TerminationService.java, BOXCENTRAL/src/main/java/com/sigebox/central/service/CorrectionService.java, BOXCENTRAL/src/test/java/com/sigebox/central/service/TerminationServiceTest.java, BOXCENTRAL/src/test/java/com/sigebox/central/service/CorrectionServiceTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Motivos: KO, KO técnico, detenida por el médico, abandono, descalificación, decisión técnica, sin decisión, Otro (razón obligatoria); esquina ganadora, round, tiempo, observaciones; doble confirmación
  - Corrección o captura desde papel por el organizador con motivo obligatorio; cada cambio crea una `VersionTarjeta`
  - Todo queda en bitácora
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.service.*'`
- **Next step:** prueba: terminación "Otro" sin razón es rechazada

## DSK-008 · Cierre de pelea, resultado a pantalla completa y exportar PDF/CSV

- **Type:** feature
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** demo paso 6 · criterio "Resultado a pantalla completa con nombres y exportación"
- **Depends on:** DSK-003, CORE-003
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/ui/result/, BOXCENTRAL/src/main/java/com/sigebox/central/service/ResultService.java, BOXCENTRAL/src/main/java/com/sigebox/central/export/, BOXCENTRAL/src/test/java/com/sigebox/central/service/ResultServiceTest.java, BOXCENTRAL/src/test/java/com/sigebox/central/export/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cerrar pelea solo con todas las tarjetas finales (o terminación); `ResultService.compute` usa `ResultCalculator` de core
  - Pantalla completa solo para el operador: "Gana Roja por decisión dividida 2–1", tarjeta y total de cada juez con su nombre; espacio reservado para logotipo
  - `ExportService.pdf` (OpenPDF) y `ExportService.csv`; la pelea de referencia exporta los totales 39–37, 37–39, 39–37
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.service.ResultServiceTest' --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba de `ResultService` con `demo_data/pelea_referencia.json`

## DSK-009 · Bitácora y términos en el primer uso

- **Type:** feature
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** RO-13, RO-14
- **Depends on:** DSK-003
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/ui/log/, BOXCENTRAL/src/main/java/com/sigebox/central/ui/terms/, BOXCENTRAL/src/test/java/com/sigebox/central/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Primer uso: términos, aviso de privacidad y prohibición de apuestas; sin aceptar no se continúa (queda registrado)
  - Vista de bitácora filtrable por pelea y tipo
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test`
- **Next step:** prueba: sin aceptación guardada, `App` muestra la pantalla de términos

## DSK-010 · Simulador de jueces (judge-sim)

- **Type:** feature
- **Priority:** P0
- **Estimate:** 3 h
- **Rubric / Spec:** IDEA §4 plan B · criterio "≤ 1 s" (medición)
- **Depends on:** DSK-001, CORE-002
- **Uses contract:** DSK-004
- **Paths:** BOXCENTRAL/judge-sim/src/
- **Freeze-Allowed:** no
- **Acceptance:**
  - CLI: `--host --port --judges 1..5 --script demo_data/pelea_referencia.json`; une, envía rounds, reintenta hasta `ACK` y reporta latencia p50/p95
  - Modo `--drop 60s` para simular el corte de Wi‑Fi
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL :judge-sim:test`
- **Next step:** prueba del parser de argumentos con `--judges 6` rechazado

## DSN-002 · Guía visual v2 (cristal, fondo blanco, esquinas)

- **Type:** docs
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** spec 001 enmienda 2026-10-25 · propuesta "Gong: guía de diseño de interfaz (v1)" de zoe
- **Depends on:** DSN-001
- **Paths:** docs/DESIGN.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reescribe `docs/DESIGN.md` como v2 con la propuesta de zoe adaptada a SIGEBOX: nombre SIGEBOX (no "Gong"), Java con vistas XML + Material (juez) y JavaFX + CSS (central), sin Flutter
  - Tokens (color, tipografía Barlow Condensed + Inter empaquetadas, radios, sombra única gris) y la receta de cristal con su modo sencillo como base (JavaFX no difumina el fondo y Android lo hace solo desde API 31; minSdk 26)
  - Ajustes al producto: el juez no ve su total ("Mi total" fuera) ni tarjetas ajenas; la central sí ve en vivo los puntos y "Va ganando" (spec enmendado); sin "Escribiendo…", "reabrió el round" ni "Expulsar" (el protocolo no los tiene); puerto 8765; código de 6 dígitos, `fightId` corto y huella de 8 hex (contrato AND-004)
  - Lista de revisión visual y bocetos de cada pantalla del juez y de la central
- **Verify:** `test -s docs/DESIGN.md && grep -q "v2" docs/DESIGN.md`
- **Next step:** tabla de tokens de color con los valores de la propuesta

## DSK-011 · Sistema visual de la central y pantallas conectadas

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** `docs/DESIGN.md` v2 §3–5 y §7.3 · spec 001
- **Depends on:** DSN-002, DSK-009
- **Paths:** BOXCENTRAL/src/main/resources/com/sigebox/central/, BOXCENTRAL/src/main/java/com/sigebox/central/App.java, BOXCENTRAL/src/main/java/com/sigebox/central/ui/Screens.java, BOXCENTRAL/src/main/java/com/sigebox/central/ui/theme/, BOXCENTRAL/src/main/java/com/sigebox/central/ui/termination/, BOXCENTRAL/src/main/java/com/sigebox/central/ui/correction/, BOXCENTRAL/src/main/java/com/sigebox/central/ui/log/, BOXCENTRAL/src/main/java/com/sigebox/central/ui/terms/, BOXCENTRAL/src/main/java/com/sigebox/central/ui/result/, BOXCENTRAL/src/test/java/com/sigebox/central/ui/theme/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `app.css` con los tokens de DESIGN v2 (sin valores sueltos en las pantallas); Inter y Barlow Condensed empaquetadas con su licencia OFL (sin descarga en ejecución); dependencia registrada con `uak decision`
  - Componentes en `ui/theme/`: superficie de cristal, píldora, botón principal y secundario, punto de conexión, barra de pasos (Pelea · Jueces · En vivo · Resultado)
  - `App` arranca con los términos si no están aceptados (`TermsGate.firstScreen`) y registra Términos, Rounds, Terminación, Corrección, Bitácora y Resultado
  - Terminación, corrección, bitácora, términos y resultado con el estilo v2; foco visible y uso con teclado
  - Evidencia: captura de la app-image en 1280×800
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL build`
- **Next step:** prueba de que cada color de DESIGN v2 aparece como variable en `app.css`

## DSK-012 · Tablero en vivo del operador: tarjetas por juez y "Va ganando"

- **Type:** feature
- **Priority:** P0
- **Estimate:** 5 h
- **Rubric / Spec:** spec 001 enmienda 2026-10-25 (reemplaza al resumen parcial de 15 s) · `docs/DESIGN.md` v2 §7.2
- **Depends on:** DSK-006, DSK-011
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/ui/rounds/, BOXCENTRAL/src/main/java/com/sigebox/central/service/RoundService.java, BOXCENTRAL/src/test/java/com/sigebox/central/service/RoundServiceTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Tabla juez × round con `rojo – azul`, estado del round abierto por juez (Pendiente / Enviado / Tardío / Corregido) y fila de totales de los rounds cerrados
  - "Va ganando" con `DecisionRules.fallo` de `core` sobre los totales de los rounds cerrados (sin reglas nuevas en la central); "Empate" cuando corresponda
  - Se quita el resumen parcial de 15 s; ver el tablero se registra una vez por pelea en la bitácora
  - Nada del tablero se envía a los teléfonos (el `STATE` no cambia)
  - Evidencia: captura del tablero con la pelea de referencia
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.service.RoundServiceTest'`
- **Next step:** prueba: con la pelea de referencia hasta el round 3, "Va ganando" es Roja

## AND-007 · Rediseño de la app del juez y bordes de pantalla

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** `docs/DESIGN.md` v2 §3–6 · humano: cris (revisa)
- **Depends on:** DSN-002, AND-006
- **Paths:** app/src/main/res/, app/src/main/java/com/sigebox/juez/, app/src/test/java/com/sigebox/juez/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Tema Material con los tokens de DESIGN v2: fondo blanco, tarjetas de cristal (modo sencillo por defecto; desenfoque solo con API 31+), rojo y azul solo para esquinas, punto verde solo para la conexión; Inter y Barlow Condensed en `res/font` con licencia OFL
  - Puntuación: tarjeta por esquina con botones − y + de 76 dp y el número en grande, progreso de rounds, píldora "Juez N" con punto de conexión, hoja de confirmación antes de enviar; sin "Mi total"
  - Todas las pantallas respetan los bordes del sistema (edge-to-edge de targetSdk 37: nada queda bajo la barra de estado ni la de navegación)
  - Textos en minúscula con mayúscula inicial; zonas táctiles ≥ 48 dp
  - Evidencia: captura de cada pantalla en el emulador (`adb exec-out screencap`)
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** prueba de que `ScoreActivity` aplica los insets del sistema a su raíz

## DSK-013 · Ajustes visuales de zoe: contenido centrado y sin cursivas

- **Type:** feature
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** pedido de zoe 2026-10-25 sobre las capturas de DSK-011 · `docs/DESIGN.md` v2
- **Depends on:** DSK-011, DSK-005
- **Paths:** BOXCENTRAL/src/main/resources/com/sigebox/central/, BOXCENTRAL/src/main/java/com/sigebox/central/App.java, BOXCENTRAL/src/main/java/com/sigebox/central/ui/theme/, BOXCENTRAL/src/test/java/com/sigebox/central/ui/theme/, docs/DESIGN.md, BOXCENTRAL/build.gradle.kts
- **Freeze-Allowed:** no
- **Acceptance:**
  - El contenido de cada pantalla va en una columna centrada (ancho máximo 1100 px), con títulos y tarjetas centrados
  - Ningún texto en cursiva: Barlow Condensed recta (ExtraBold y Bold, OFL) para números y títulos; se quitan los TTF cursivos
  - `docs/DESIGN.md` v2 dice "recta" en lugar de "cursiva" y describe la columna centrada (también rige para AND-007)
  - `App` registra la pantalla de pelea y jueces de DSK-005 (`SetupScreen`) en los pasos Pelea y Jueces, con un solo `SeatTokens` compartido con `JudgeHub`
  - `BOXCENTRAL/build.gradle.kts`: `filter.isFailOnNoMatchingTests = false` en todos los `Test`, para que `test --tests X` no falle en `judge-sim` (los Verify de DSK-005 y DSK-012 lo usan)
  - Evidencia: capturas 1280×800 de la ventana real
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL build`
- **Next step:** prueba de que `app.css` no tiene `-fx-font-style: italic`

## DSK-014 · judge-sim: orden estable de rounds (prueba inestable)

- **Type:** fix
- **Priority:** P1
- **Estimate:** 30 min
- **Rubric / Spec:** seguimiento de DSK-010
- **Depends on:** DSK-010
- **Paths:** BOXCENTRAL/judge-sim/src/main/java/com/sigebox/judgesim/SimJudge.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `SimJudge` guarda los planes en un `TreeMap`: el catch-up tras reconectar envía los rounds en orden aunque reciba un `Map.of`
  - `SimJudgeTest.afterReconnectStateCatchesUpMissedRounds` pasa 10 veces seguidas con `--rerun-tasks`
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL :judge-sim:test`
- **Next step:** `this.plans = new TreeMap<>(plans)` en el constructor

## DSK-015 · Atajos del tablero en vivo: Ctrl+Enter, Corregir y Cerrar pelea

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 h
- **Rubric / Spec:** `docs/DESIGN.md` v2 §7.2 (control del round), seguimiento de DSK-012
- **Depends on:** DSK-012
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/App.java, BOXCENTRAL/src/main/java/com/sigebox/central/ui/rounds/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `Ctrl+Enter` en el tablero abre o cierra el round según el estado (con la misma confirmación AVANZAR si faltan jueces)
  - Botón secundario "Corregir un round" lleva a la pantalla de corrección
  - Tras el último round, el botón principal es "Cerrar pelea" y lleva a Resultado
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL build`
- **Next step:** `RoundsScreen.register` recibe los callbacks `onCorrect` y `onFinish` desde `App`

## DSK-016 · Mostrar el id de la pelea en la central

- **Type:** fix
- **Priority:** P1
- **Estimate:** 1 h
- **Rubric / Spec:** hallazgo de QA-002, que resultó falso: la central ya mostraba el id como "Código de la pelea" en la tarjeta Pelea. DSK-016 agregó el botón Copiar y corrigió los docs
- **Depends on:** DSK-005, QA-002
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/ui/setup/SetupScreen.java, docs/runbook.md, docs/demo.md, README.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Las pantallas Pelea y Jueces muestran el id de la pelea junto a la dirección (IP:puerto), en texto que se puede leer y copiar
  - Con esos datos y el código de 6 dígitos, un juez se une por la entrada manual de la app sin escanear el QR
  - `docs/runbook.md`, `docs/demo.md` y `README.md` dejan de decir que el id solo va en el QR
  - Evidencia: captura de la pantalla Jueces y unión manual (teléfono o `judge-sim --fight`)
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL build`
- **Next step:** agregar el id al pie de `SetupScreen` (`footer`), junto a "Dirección para los jueces"

## AND-008 · CI dice qué prueba de la app falla

- **Type:** fix
- **Priority:** P1
- **Estimate:** 30 min
- **Rubric / Spec:** en `uak / gates`, `:app:testDebugUnitTest` falla a veces con "64 tests completed, 1 failed" y pasa al relanzar (main 2026-10-25 22:37; PR #38 intento 1). CI no muestra qué prueba es. Dividida el 2026-10-26: el arreglo de la prueba pasa a AND-009
- **Depends on:** AND-003
- **Paths:** app/build.gradle.kts
- **Freeze-Allowed:** no
- **Acceptance:**
  - `app/build.gradle.kts`: las pruebas unitarias imprimen el nombre y la excepción de cada prueba fallida (`testLogging` con `events("failed")` y `exceptionFormat = FULL`)
  - `./gradlew :app:testDebugUnitTest` sigue en verde y `uak / gates` pasa en el PR
  - El PR documenta lo intentado para reproducir la falla
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** PR #40

## AND-010 · Seguimiento de AND-008: testLogging también con `gradle -q`

- **Type:** fix
- **Priority:** P1
- **Estimate:** 15 min
- **Rubric / Spec:** seguimiento de AND-008. En `uak / gates`, `tools/smoke.sh` corre `:app:testDebugUnitTest -q`, y el modo silencioso oculta el `testLogging` de AND-008. Prueba: la corrida de main del 2026-10-26 03:46 (run 40265713052) falló otra vez con "64 tests completed, 1 failed" y sin nombre
- **Depends on:** AND-008
- **Paths:** app/build.gradle.kts
- **Freeze-Allowed:** no
- **Acceptance:**
  - `testLogging.quiet` muestra `failed` con `exceptionFormat = FULL`
  - Evidencia: con `-q`, una prueba temporal que falla a propósito imprime su nombre y la aserción; sin el cambio no imprime nada. La prueba temporal no se sube
  - `./gradlew :app:testDebugUnitTest` sigue en verde
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** bloque `quiet { ... }` dentro de `testLogging`

## AND-009 · Arreglar la prueba inestable de la app

- **Type:** fix
- **Priority:** P2
- **Estimate:** 2 h
- **Rubric / Spec:** seguimiento de AND-008. Empieza cuando un log de `uak / gates` (con el `testLogging` de AND-008) nombre la prueba que falla. Sin ese log, la tarea queda BLOCKED
- **Depends on:** AND-008
- **Paths:** app/src/test/java/com/sigebox/juez/, app/src/main/java/com/sigebox/juez/net/
- **Freeze-Allowed:** no
- **Acceptance:**
  - El PR cita el log de CI con el nombre y la excepción de la prueba que falló
  - Se corrige la causa sin esperas fijas que dependan de la velocidad de la máquina. Si la causa está en el código de la app, se arregla el código, no se relaja la prueba
  - Cambiar una prueba existente se justifica con la causa encontrada
  - La prueba pasa 10 veces seguidas localmente y `uak / gates` pasa en el PR
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** esperar un fallo de `uak / gates` con nombre (relanzar o revisar corridas de main)

## AND-011 · Al abrir la app, reconectar y volver a la pantalla correcta

- **Type:** fix
- **Priority:** P0
- **Estimate:** 1 h
- **Rubric / Spec:** demo paso 5 · criterio "Ninguna calificación enviada se pierde (corte de 60 s, cierre forzado de apps)". Hoy, tras un cierre forzado, `MainActivity` siempre abre `JoinActivity` y nada llama a `JudgeRuntime.get()` hasta tocar "Unirme": el teléfono no se reconecta (`HELLO` → `STATE`), no vacía la bandeja de salida y no vuelve a la puntuación aunque el lugar esté aprobado
- **Depends on:** None
- **Paths:** app/src/main/java/com/sigebox/juez/MainActivity.java, app/src/test/java/com/sigebox/juez/MainActivityTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `MainActivity` llama a `JudgeRuntime.get(this)` al abrir la app (reconecta al lugar guardado y reenvía la bandeja de salida)
  - Lee `local_state` fuera del hilo principal: lugar aprobado → `ScoreActivity`; lugar pendiente de aprobación → `WaitingActivity`; sin lugar → `JoinActivity` (que pide términos si faltan)
  - Prueba Robolectric del enrutamiento para los tres casos
  - Tras un cierre forzado, lo que quedó en la bandeja de salida se envía al reconectar, sin tocar "Unirme"
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** `MainActivityTest` con `local_state` aprobado que espera `ScoreActivity`

## DSK-017 · Principio 3: tablero en vivo sin totales ni "Va ganando"

- **Type:** fix
- **Priority:** P0
- **Estimate:** 3 h
- **Rubric / Spec:** decisión de zoe del 2026-10-26, tras el aviso de cris: manda `PROJECT.md` principio 3 ("nadie ve totales ni ganador durante la pelea, salvo 'Ver resumen parcial', registrado en bitácora"). Se revierte la enmienda del spec 001 que introdujo DSK-012. Regla del empate mayoritario: se queda como está (una esquina con votos y el resto empates = MAYORITARIA, IDEA §5)
- **Depends on:** DSK-012, DSK-015
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/service/RoundService.java, BOXCENTRAL/src/test/java/com/sigebox/central/service/RoundServiceTest.java, BOXCENTRAL/src/main/java/com/sigebox/central/ui/rounds/, docs/specs/001-sigebox/spec.md, docs/DESIGN.md, docs/runbook.md, docs/demo.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - El tablero en vivo muestra por juez y round solo el estado (Pendiente / Enviado / Tardío / Corregido), sin puntos, sin fila de totales y sin "Va ganando"
  - Vuelve "Ver resumen parcial": botón discreto, confirmación, se muestra 15 s y cada vista queda en la bitácora (spec 001 original, RO-07)
  - `RoundService` no expone totales ni líder fuera de `partialSummary` con confirmación; se quitan `Leader`, totales y puntos de `live()`. Las pruebas de DSK-012 que afirmaban totales o líder se cambian a la regla nueva, citando esta decisión
  - Se conservan los atajos de DSK-015 (Ctrl+Enter, Corregir un round, Cerrar pelea)
  - `docs/specs/001-sigebox/spec.md` y `docs/DESIGN.md` §7.2 vuelven a decir "sin totales"; `docs/runbook.md` y `docs/demo.md` dejan de mencionar "Va ganando"
  - Evidencia: captura del tablero con la pelea de referencia y del resumen parcial con su registro en la bitácora
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.service.RoundServiceTest'`
- **Next step:** recuperar `partialSummary` y su prueba de antes de DSK-012 (commit anterior a 128723f)

## QA-001 · Integración: corte de 60 s, cierre forzado y latencia ≤ 1 s

- **Type:** integration
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** demo paso 5 · criterios "Ninguna calificación se pierde" y "≤ 1 s"
- **Depends on:** DSK-004, DSK-010
- **Paths:** BOXCENTRAL/src/test/java/com/sigebox/central/it/, BOXCENTRAL/build.gradle.kts
- **Freeze-Allowed:** no
- **Acceptance:**
  - Servidor real + judge-sim con 5 jueces × 12 rounds: corte de 60 s de un juez y reinicio del servidor a mitad de pelea → 120 calificaciones presentes, sin duplicados
  - p95 `SUBMIT_ROUND` → `ACK` ≤ 1 s en localhost
  - `BOXCENTRAL/build.gradle.kts`: `testImplementation(project(":judge-sim"))` para usar `SimJudge` en la prueba
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.it.*'`
- **Next step:** prueba que arranca el servidor en un puerto libre y une 5 jueces simulados

## QA-002 · Runbook del evento y READMEs

- **Type:** docs
- **Priority:** P1
- **Estimate:** 2 h
- **Rubric / Spec:** criterio "Instalación sin tienda ni internet, y todo sin router"
- **Depends on:** AND-002, DSK-002
- **Paths:** docs/runbook.md, README.md, docs/demo.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Runbook: montar el hotspot, instalar el .msi y el APK sin internet, regla de firewall, qué hacer si cae la red o una app, volver a papel
  - README con cómo compilar cada app y `core`; `docs/demo.md` con los 6 pasos y el plan B (video + judge-sim)
- **Verify:** `test -s docs/runbook.md`
- **Next step:** copiar los resultados de `docs/spikes/AND-002.md` y `DSK-002.md` al runbook

## DSN-003 · Guía visual v3: rediseño total con los colores de la Ciudad de México

- **Type:** contract
- **Priority:** P0
- **Estimate:** 3 h
- **Rubric / Spec:** pedido de cris (2026-10-26): rediseño total que siga las tendencias actuales de diseño de apps, use la paleta de colores de la Ciudad de México y haga que SIGEBOX se sienta distinta. Reemplaza a la v2 (DSN-002)
- **Depends on:** DSK-017
- **Paths:** docs/DESIGN.md, docs/design/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Paleta basada en los colores de la identidad visual de la Ciudad de México, con la fuente oficial citada en el documento (URL y fecha). Solo se toman los colores: nada de escudo, logotipos, lemas ni tipografías con licencia del gobierno, y nada que haga parecer la app oficial del gobierno
  - Tokens completos para claro y oscuro (arena con poca luz): color, tipografía empaquetable con licencia libre (OFL), espaciado, radios, elevación y movimiento, con contraste AA medido para cada par texto/fondo. Rojo y azul de esquina siguen distinguibles entre sí y frente a la paleta CDMX (incluido daltonismo)
  - Tendencias actuales justificadas una por una (por ejemplo: tipografía expresiva y numerales grandes, layouts tipo bento en la central, componentes Material 3 Expressive en Android, microinteracciones con háptica); cada una dice qué se adopta y qué no, y por qué sirve en la arena
  - Pantallas nuevas descritas para el juez (términos, unión/QR, espera, puntuación, tardío, tarjeta final) y la central (crear pelea, aprobación, tablero en vivo sin totales, terminación, resultado, bitácora), respetando PROJECT.md principio 3 (sin totales ni ganador durante la pelea, salvo "Ver resumen parcial") y que el juez solo ve lo suyo
  - Sección "0. Qué cambió respecto a la v2" y lista de revisión visual actualizada
- **Verify:** `test -s docs/DESIGN.md && grep -q "v3" docs/DESIGN.md`
- **Next step:** investigar y citar la paleta oficial de la CDMX; escribir la tabla de tokens de color con su contraste

## AND-012 · Rediseño v3 de la app del juez

- **Type:** feature
- **Priority:** P0
- **Estimate:** 6 h
- **Rubric / Spec:** `docs/DESIGN.md` v3 (DSN-003) · criterios "Solo enteros 0–10" y "Round sin calificar: vibración y calificación exigida"
- **Depends on:** DSN-003, AND-011
- **Paths:** app/src/main/res/, app/src/main/java/com/sigebox/juez/, app/src/test/java/com/sigebox/juez/ui/, app/build.gradle.kts
- **Freeze-Allowed:** no
- **Acceptance:**
  - Tema, colores, tipografía (empaquetada, sin descargas) y componentes según DESIGN v3, en claro y oscuro
  - Todas las pantallas del juez rediseñadas sin cambiar el comportamiento: mismas validaciones, mismo protocolo, misma bandeja de salida
  - Las pruebas existentes siguen en verde; pruebas Robolectric nuevas de que cada pantalla infla con el tema v3
  - Evidencia en el PR: capturas del emulador de cada pantalla en claro y oscuro
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** pasar los tokens de DESIGN v3 a `res/values/colors.xml`, `themes.xml` y `values-night/`

## DSK-018 · Rediseño v3 de la central

- **Type:** feature
- **Priority:** P0
- **Estimate:** 6 h
- **Rubric / Spec:** `docs/DESIGN.md` v3 (DSN-003) · criterios "Sin totales visibles" y "Resultado a pantalla completa"
- **Depends on:** DSN-003, DSK-017
- **Paths:** BOXCENTRAL/src/main/resources/com/sigebox/central/, BOXCENTRAL/src/main/java/com/sigebox/central/App.java, BOXCENTRAL/src/main/java/com/sigebox/central/ui/, BOXCENTRAL/src/test/java/com/sigebox/central/ui/, BOXCENTRAL/build.gradle.kts
- **Freeze-Allowed:** no
- **Acceptance:**
  - Hoja de estilos JavaFX, tipografía empaquetada y componentes según DESIGN v3, en claro y oscuro
  - Todas las pantallas de la central rediseñadas sin cambiar servicios ni protocolo; el tablero en vivo sigue sin totales (principio 3)
  - Las pruebas existentes siguen en verde; prueba de que el tema v3 carga sin errores de CSS
  - Evidencia en el PR: capturas de cada pantalla con la pelea de referencia
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL build`
- **Next step:** reemplazar los tokens de `ui/theme/` por los de DESIGN v3

## CORE-005 · Mensaje NEXT_FIGHT (contrato del cambio de pelea)

- **Type:** contract
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** `docs/specs/002-funcion/` · ADR 0002
- **Depends on:** None
- **Paths:** core/src/main/java/com/sigebox/core/protocol/, core/src/test/java/com/sigebox/core/protocol/, core/schemas/, demo_data/mensajes/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `NextFight` record `{v, id, type, fightId, nextFightId, seat|null, redCorner, blueCorner, rounds}` con validación de `Fields` (seat 1–5 o nulo, rounds 1–12, textos 1–64 sin controles)
  - `core/schemas/next_fight.schema.json` (`additionalProperties: false`) y fixture `demo_data/mensajes/NEXT_FIGHT.json`; `ProtocolSchemaTest` lo cubre como a los otros 16
  - `MessageType.NEXT_FIGHT` y `Messages.decode` lo reconocen; mensajes manipulados se rechazan
  - Visto bueno de cris al contrato antes del merge (ADR 0002)
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba de ida y vuelta del fixture `NEXT_FIGHT.json` que falla porque el tipo no existe

## DSK-019 · Función y cartelera en la central (datos y servicio)

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** `docs/specs/002-funcion/` (cartelera, base, cambios por pelea, saltar)
- **Depends on:** DSK-017
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/db/, BOXCENTRAL/src/main/resources/db/, BOXCENTRAL/src/main/java/com/sigebox/central/service/FuncionService.java, BOXCENTRAL/src/test/java/com/sigebox/central/service/FuncionServiceTest.java, BOXCENTRAL/src/test/java/com/sigebox/central/db/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Tablas `funcion` y `cartelera` (solo expand; las peleas sueltas siguen igual) y su repositorio
  - `FuncionService`: crear función con base (rounds 1–12, jueces 1–5); agregar, quitar, reordenar y saltar peleas no empezadas; cambiar rounds o jueces de una pelea no empezada; cada cambio persiste antes de devolverse y queda en la bitácora
  - `siguiente(funcionId)` crea la `Pelea` de la siguiente fila PROGRAMADA (base o sus cambios) con `FightService`, la marca EN_CURSO y respeta "una sola pelea activa"
  - Cerrar a la fuerza la central a mitad de cartelera no pierde la cartelera (prueba reabriendo la base)
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.service.FuncionServiceTest'`
- **Next step:** prueba: función con base 4 rounds × 3 jueces y 3 peleas; la tercera cambia a 6 rounds; `siguiente` crea las peleas en orden con esa configuración

## DSK-020 · Llevar a los jueces a la siguiente pelea (central y judge-sim)

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** `docs/specs/002-funcion/` · ADR 0002
- **Depends on:** CORE-005, DSK-019
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/server/, BOXCENTRAL/src/main/java/com/sigebox/central/service/FuncionService.java, BOXCENTRAL/src/test/java/com/sigebox/central/server/, BOXCENTRAL/src/test/java/com/sigebox/central/service/FuncionServiceTest.java, BOXCENTRAL/judge-sim/src/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Al iniciar la siguiente pelea se copian en una transacción los lugares aprobados 1..N (nombre, dispositivo, huella) y después se manda `NEXT_FIGHT` a cada teléfono conectado; los lugares sobrantes reciben `seat: null`; los lugares nuevos quedan para QR
  - Un `HELLO` de la pelea cerrada con una llave que está en la pelea activa de la misma función recibe `NEXT_FIGHT`; con otra llave se rechaza como hoy
  - `JudgeHub` rechaza un `NEXT_FIGHT` que llegue de un teléfono
  - `SimJudge` entiende `NEXT_FIGHT`: guarda la pelea nueva y reconecta con `HELLO`
  - Bitácora `SIGUIENTE_PELEA` en ambas peleas
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.server.*'`
- **Next step:** prueba de `JudgeHub`: dos jueces aprobados en la pelea 1; al iniciar la 2, ambos reciben `NEXT_FIGHT` con su lugar y su `HELLO` a la pelea 2 se acepta sin aprobación

## AND-013 · La app del juez pasa sola a la siguiente pelea

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** `docs/specs/002-funcion/` · ADR 0002
- **Depends on:** CORE-005, AND-012, AND-014
- **Paths:** app/src/main/java/com/sigebox/juez/net/, app/src/main/java/com/sigebox/juez/data/, app/src/main/java/com/sigebox/juez/join/, app/src/main/java/com/sigebox/juez/score/, app/src/test/java/com/sigebox/juez/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Al recibir `NEXT_FIGHT` con lugar: guarda la pelea nueva y el lugar en `local_state` (sigue aprobado), reconecta con `HELLO` firmado con la misma llave y abre directo la puntuación de la nueva pelea, sin confirmación
  - Con `seat: null`: pantalla "No participas en esta pelea" y espera el siguiente `NEXT_FIGHT`
  - Lo que quedaba en la bandeja de la pelea anterior se entrega a esa pelea antes de cambiar (principio 1)
  - Pruebas Robolectric con un servidor de prueba
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** prueba de `JudgeSession`: tras `NEXT_FIGHT` el siguiente `HELLO` lleva `nextFightId` y el mismo `deviceId`

## AND-014 · La app del juez no pierde avisos de la central

- **Type:** fix
- **Priority:** P0
- **Estimate:** 3 h
- **Rubric / Spec:** demo pasos 5 y 6 · hallazgo de cris-2 en el emulador al cerrar AND-012. `ScoreActivity` y `LateScoreActivity` solo escuchan entre `onStart` y `onStop` (`connection.addListener`/`removeListener`): un `STATE` o `FIGHT_ENDED` que llega con la captura tardía abierta, o justo al reabrir la app antes de `onStart`, no lo ve nadie y la pantalla queda en un round o pelea que ya cambió
- **Depends on:** None
- **Paths:** app/src/main/java/com/sigebox/juez/net/JudgeSession.java, app/src/main/java/com/sigebox/juez/net/JudgeConnection.java, app/src/main/java/com/sigebox/juez/net/ConnectionState.java, app/src/main/java/com/sigebox/juez/score/ScoreActivity.java, app/src/main/java/com/sigebox/juez/score/ScoreViewModel.java, app/src/main/java/com/sigebox/juez/late/LateScoreActivity.java, app/src/test/java/com/sigebox/juez/net/, app/src/test/java/com/sigebox/juez/score/, app/src/test/java/com/sigebox/juez/late/
- **Freeze-Allowed:** no
- **Acceptance:**
  - La conexión guarda el último `STATE` y si la pelea terminó (`FIGHT_ENDED`); al registrar un listener se le entrega ese último estado de inmediato
  - Con la captura tardía abierta llega `FIGHT_ENDED`: al volver, la pantalla de puntuar muestra la pelea terminada sin esperar otro mensaje
  - Al reabrir la app, un `STATE` que llegó antes de `onStart` se aplica a la pantalla de puntuar
  - El juez sigue sin ver tarjetas de otros ni totales (principios 2 y 3): solo se guarda lo que ya llega a este teléfono
  - Pruebas Robolectric de ambos casos; las pruebas actuales siguen en verde sin editarlas
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** prueba de `JudgeConnection`: `FIGHT_ENDED` sin listeners, luego `addListener` recibe el fin de pelea

## AND-015 · La tarjeta final no olvida que ya se envió

- **Type:** fix
- **Priority:** P1
- **Estimate:** 2 h
- **Rubric / Spec:** demo paso 6 · hallazgo de cris-2 en el emulador al cerrar AND-012. `FinalCardActivity` guarda el envío solo en memoria (`sentId`): si la pantalla se recrea (rotación, cambio de tema, proceso muerto) vuelve a mostrar "Enviar tarjeta final" habilitado. No se pierde nada (la central responde `ALREADY_FINAL`), pero el juez ve un estado falso y puede reenviar
- **Depends on:** None
- **Paths:** app/src/main/java/com/sigebox/juez/finalcard/, app/src/test/java/com/sigebox/juez/finalcard/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Tras enviar, al recrear la pantalla (rotación o proceso muerto) se muestra "Enviando…" mientras la tarjeta siga en la bandeja de salida y "Tarjeta final enviada" con el botón deshabilitado después del `ACK`
  - El estado sale de lo que ya guarda el teléfono (bandeja de salida o `local_state`), no solo de `onSaveInstanceState`, para sobrevivir al cierre forzado
  - Un `ACK` con error que no sea `ALREADY_FINAL` sigue habilitando el botón para reintentar
  - Pruebas Robolectric de recreación antes y después del `ACK`; las pruebas actuales siguen en verde sin editarlas
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** prueba Robolectric: enviar, `recreate()`, el botón sigue deshabilitado

## DSK-021 · Pantalla de función y "Siguiente pelea" en la central

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** `docs/specs/002-funcion/` · DESIGN v3
- **Depends on:** DSK-018, DSK-020
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/ui/, BOXCENTRAL/src/main/java/com/sigebox/central/App.java, BOXCENTRAL/src/test/java/com/sigebox/central/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Pantalla Función: base, cartelera ordenada con estado (Programada, En curso, Cerrada, Saltada), agregar, quitar, reordenar, saltar y cambiar rounds o jueces de las no empezadas
  - En Resultado, "Siguiente pelea: Roja vs Azul" inicia la siguiente; los jueces conectados aparecen ya aprobados y solo los lugares nuevos muestran QR
  - Evidencia: capturas con una función de 3 peleas y judge-sim
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL build`
- **Next step:** registrar la pantalla Función en `App` y mostrar la cartelera de `FuncionService`

## QA-003 · Integración: función de 3 peleas sin volver a emparejar

- **Type:** integration
- **Priority:** P1
- **Estimate:** 3 h
- **Rubric / Spec:** `docs/specs/002-funcion/` (NFR cambio ≤ 5 s, durabilidad)
- **Depends on:** DSK-020
- **Paths:** BOXCENTRAL/src/test/java/com/sigebox/central/it/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Servidor real + 5 jueces de judge-sim: función de 3 peleas (la segunda con 3 jueces y la tercera con 5); todos califican las 3 sin `JOIN` nuevo salvo los lugares agregados
  - Cambio de pelea con 5 jueces: todos en la nueva en ≤ 5 s
  - Reinicio del servidor a mitad de la cartelera: no se pierden cartelera ni tarjetas
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.it.*'`
- **Next step:** prueba con 2 peleas y 2 jueces simulados que pasan de una a otra

## DSK-022 · Tarjetas pendientes de la pelea cerrada no se quedan en el teléfono

- **Type:** fix
- **Priority:** P1
- **Estimate:** 3 h
- **Rubric / Spec:** principio 1 · ADR 0002 · revisión de AND-013 (cris-2). Si un teléfono se reconecta con `HELLO` a la pelea ya cerrada y todavía tiene envíos sin `ACK` de esa pelea, la central (DSK-020) contesta `NEXT_FIGHT` y cierra el socket: el teléfono cambia de pelea y esos envíos se quedan en su bandeja sin llegar nunca a la central
- **Depends on:** DSK-020, AND-013
- **Paths:** BOXCENTRAL/src/main/java/com/sigebox/central/server/JudgeHub.java, BOXCENTRAL/src/test/java/com/sigebox/central/server/JudgeHubNextFightTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Un `HELLO` válido a la pelea cerrada (misma llave que un lugar aprobado de la pelea activa de la misma función) puede entregar sus envíos pendientes de esa pelea antes de recibir `NEXT_FIGHT`; cada uno recibe su `ACK` y queda guardado en la pelea cerrada con el trato que ya tienen los envíos tardíos
  - Ningún envío de la pelea cerrada se guarda en la pelea nueva, ni al revés
  - Sin pendientes, el comportamiento es el de hoy (`NEXT_FIGHT` directo)
  - Prueba con judge-sim o socket de prueba: juez con un `SUBMIT_ROUND` sin `ACK` de la pelea cerrada se reconecta, la central lo guarda en esa pelea y después el juez pasa a la nueva; las pruebas actuales siguen en verde sin editarlas
- **Verify:** `BOXCENTRAL/gradlew -p BOXCENTRAL test --tests 'com.sigebox.central.server.*'`
- **Next step:** prueba en `JudgeHubNextFightTest`: `HELLO` a la pelea cerrada seguido de un `SUBMIT_ROUND` de esa pelea

## AND-016 · Textos y esquinas al cambiar de pelea en la app del juez

- **Type:** fix
- **Priority:** P2
- **Estimate:** 1 h
- **Rubric / Spec:** revisión de AND-013 (deuda en el PR #65). El aviso "No participas en esta pelea" está escrito en Java y no en recursos; `CornerNames` no guarda las esquinas que trae `NEXT_FIGHT`, así que salen en blanco hasta el primer `STATE` de la pelea nueva
- **Depends on:** AND-013
- **Paths:** app/src/main/java/com/sigebox/juez/score/NotSeatedView.java, app/src/main/res/values/strings_score.xml, app/src/main/java/com/sigebox/juez/ui/CornerNames.java, app/src/test/java/com/sigebox/juez/score/NotSeatedViewTest.java, app/src/test/java/com/sigebox/juez/ui/CornerNamesTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - "No participas en esta pelea" sale de `strings_score.xml`
  - Al recibir `NEXT_FIGHT` con lugar, `CornerNames` recuerda `redCorner` y `blueCorner` de la pelea nueva y la puntuación los muestra antes del primer `STATE`
  - Pruebas Robolectric de ambos puntos; las pruebas actuales siguen en verde sin editarlas
- **Verify:** `./gradlew :app:testDebugUnitTest`
- **Next step:** prueba en `CornerNamesTest`: `remember(NextFight)` y luego leer las esquinas

## CORE-006 · Carpetas hermanas android/, central/ y core/

- **Type:** setup
- **Priority:** P0
- **Estimate:** 3 h
- **Rubric / Spec:** ADR 0003 · spec 003
- **Depends on:** None
- **Paths:** settings.gradle.kts, build.gradle.kts, gradle.properties, gradlew, gradlew.bat, gradle/, app/, android/, BOXCENTRAL/, central/, tools/smoke.sh, .github/CODEOWNERS, .github/CODEOWNERS.example, .uak/OWNERS.md, .uak/PROJECT.md, .gitignore, README.md, docs/runbook.md, docs/demo.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con `git mv` (se conserva el historial): el proyecto de Android de la raíz (settings, build, gradle.properties, gradlew*, `gradle/` y `app/`) queda en `android/`, y `BOXCENTRAL/` queda en `central/` con `judge-sim/`; `includeBuild("../core")` en ambos
  - `rootProject.name` de la central y las rutas que dependen de él (`install/…/lib` del `jpackage`) siguen funcionando; el instalador se sigue llamando "SIGEBOX Central"
  - `tools/smoke.sh`, `.github/CODEOWNERS` (y `.example`), `.uak/PROJECT.md` (carpetas y CODEOWNERS), `.gitignore`, README (rutas y comandos), `docs/runbook.md` y `docs/demo.md` usan las rutas nuevas; `.idea/` no se mueve
  - `.uak/OWNERS.md`: cada fila de `app/…`, raíz de Android o `BOXCENTRAL/…` pasa a su ruta nueva; las filas de la central `App.java`, `ui/Screens.java` y `db/` quedan para DSK-027; las demás filas movidas siguen siendo de CORE-006
  - Antes de empujar: `uak msg all --kind contract` con las rutas nuevas (zoe cambia sus comandos en Windows)
- **Verify:** `bash tools/smoke.sh`
- **Next step:** `git mv BOXCENTRAL central` y correr `central/gradlew -p central build`

## DSK-025 · Bitácora y estados en español en la central

- **Type:** feature
- **Priority:** P1
- **Estimate:** 3 h
- **Rubric / Spec:** spec 003 §Español en las interfaces
- **Depends on:** CORE-006
- **Paths:** central/src/main/java/com/sigebox/central/ui/log/, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/main/java/com/sigebox/central/export/, central/src/test/java/com/sigebox/central/ui/log/, central/src/test/java/com/sigebox/central/ui/LabelsTest.java, central/src/test/java/com/sigebox/central/export/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `ui/Labels` traduce cada tipo de evento de la bitácora y cada valor de `EstadoPelea`, `EstadoRound`, `EstadoTarjeta`, `EstadoConexion`, `TipoDecision`, `MotivoTerminacion`, `Ganador` y `OrigenTarjeta`; una prueba recorre todos los valores de cada enum y todos los tipos que escribe la central (nada queda sin traducir)
  - La bitácora muestra el tipo y el mensaje en español (p. ej. `SUBMIT_ROUND` "lugar 2 round 3 TARDIA" → "Tarjeta de round · Juez 2 · round 3 · tardía"); el filtro muestra etiquetas en español y sigue filtrando por el código guardado
  - PDF y CSV muestran estados y decisiones en español; la base de datos no cambia
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.*' --tests 'com.sigebox.central.export.*'`
- **Next step:** `LabelsTest` que recorre `EstadoTarjeta.values()`

## DSK-026 · Rediseño v4 de la central: tema, logo y ayuda de conexión

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Imagen y diseño, §Ayuda de conexión · DSN-004
- **Depends on:** DSN-004
- **Paths:** central/src/main/resources/com/sigebox/central/ui/theme/, central/src/main/resources/com/sigebox/central/ui/help/, central/src/main/java/com/sigebox/central/ui/theme/, central/src/main/java/com/sigebox/central/ui/help/, central/src/main/resources/com/sigebox/central/light.css, central/src/main/resources/com/sigebox/central/dark.css, central/src/main/resources/com/sigebox/central/app.css, central/src/test/java/com/sigebox/central/ui/theme/, central/src/test/java/com/sigebox/central/ui/help/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Paleta v4 en claro y oscuro; prueba de tema mide contraste AA de cada par texto/fondo de DESIGN.md
  - Encabezado con el logo; paso y enlace activos con fondo, exactamente uno activo por pantalla (prueba)
  - Componentes en `ui/theme`: `Skeleton` (sin animación con movimiento reducido), campo con etiqueta arriba + ejemplo dentro, botones principal y secundario
  - "?" fijo en la barra: abre la guía de `docs/design/guia-conexion.md` (copiada en recursos, sin internet)
  - Evidencia: capturas en claro y oscuro (rama `evidence/dsk-026`)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*' --tests 'com.sigebox.central.ui.help.*'`
- **Next step:** prueba de contraste con la paleta v4

## AND-017 · App del juez en español y tarjeta final automática

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Cierre sin pedir tarjetas · spec 003 §Español en las interfaces · principio 1
- **Depends on:** CORE-006
- **Paths:** android/app/src/main/java/com/sigebox/juez/score/, android/app/src/main/java/com/sigebox/juez/late/, android/app/src/main/java/com/sigebox/juez/finalcard/, android/app/src/main/java/com/sigebox/juez/join/WaitingActivity.java, android/app/src/main/java/com/sigebox/juez/join/WaitingText.java, android/app/src/main/java/com/sigebox/juez/ui/ErrorText.java, android/app/src/main/res/values/strings_score.xml, android/app/src/main/res/values/strings_late.xml, android/app/src/test/java/com/sigebox/juez/score/, android/app/src/test/java/com/sigebox/juez/late/, android/app/src/test/java/com/sigebox/juez/finalcard/, android/app/src/test/java/com/sigebox/juez/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `ErrorText` da una frase en español con qué hacer para cada `Ack.Error`; ninguna pantalla usa `.name()` de un error; prueba que recorre todos los valores
  - Esperando aprobación, No participas, Round tardío y "Esperando round" dicen en una frase qué hacer
  - Al cerrarse el último round (o `STATE` terminada con `finalCardSent = false`) el teléfono arma, firma y mete a la `Outbox` la tarjeta final **sin pantalla ni acción del juez**; si está desconectado, la envía al reconectar (prueba con MockWebServer); no se manda dos veces
  - Los puntos se siguen capturando con + y − sin valor por defecto (principio 2)
  - Evidencia: capturas en emulador (Robolectric no construye `ScoreActivity` por AndroidKeyStore); si no hay emulador, el PR lo dice
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de que el último `ROUND_CLOSED` deja la tarjeta final en la `Outbox`

## DSK-028 · Riesgos que dejó la revisión de DSK-022

- **Type:** fix
- **Priority:** P2
- **Estimate:** 2 h
- **Rubric / Spec:** revisión de DSK-022 (PR #72, cris-1) · principio 1
- **Depends on:** CORE-006
- **Paths:** central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/test/java/com/sigebox/central/server/JudgeHubHandoffTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Prueba nueva (sin editar `JudgeHubNextFightTest`): la pelea se cierra con `ResultService` (no a mano) y el teléfono que vuelve con pendientes entrega su tarjeta de un round que no contó como `TARDIA`, sin cambiar el resultado guardado
  - Prueba de `SUBMIT_FINAL_CARD` por la conexión de traspaso tras una terminación
  - Cuando un juez manda la tarjeta de un round que el organizador ya capturó (`CAPTURADA`), la central responde como hoy y además lo deja en la bitácora con sus puntos, para que el organizador lo vea
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*'`
- **Next step:** `JudgeHubHandoffTest` con `ResultService.close`

## DSK-023 · Evento: nombre, fecha y peleas sin nombres

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Arranque e inicio, §Peleas sin nombres · plan 004 §Data
- **Depends on:** CORE-006
- **Paths:** central/src/main/resources/db/V3__eventos.sql, central/src/main/java/com/sigebox/central/db/Database.java, central/src/main/java/com/sigebox/central/db/FuncionRepository.java, central/src/main/java/com/sigebox/central/service/FuncionService.java, central/src/main/java/com/sigebox/central/ui/funcion/, central/src/test/java/com/sigebox/central/db/, central/src/test/java/com/sigebox/central/service/FuncionServiceTest.java, central/src/test/java/com/sigebox/central/ui/funcion/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `V3__eventos.sql` (solo expansión: `funcion.nombre`, tabla `descuento` como en plan 004) agregada a `Database.MIGRATIONS`; prueba de migración desde una base V2 con datos
  - Crear evento: nombre opcional ("Evento <fecha>" si vacío), fecha elegible (hoy por defecto), rounds 1–12, jueces 1–5, peleas 1–20; se guarda en SQLite antes de mostrarse
  - Nombres de esquina vacíos → "Esquina roja N" / "Esquina azul N" (N fijo al crear); se pueden cambiar mientras la pelea no empieza; siguen las reglas de `Fields`
  - La pantalla dice "Evento" (no "Función"); cada campo tiene su etiqueta arriba y un ejemplo dentro
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.db.*' --tests 'com.sigebox.central.service.FuncionServiceTest' --tests 'com.sigebox.central.ui.funcion.*'`
- **Next step:** prueba de `FuncionService.crear` con nombres vacíos y fecha elegida

## DSK-024 · Cierre automático y Resultado con sumas por juez

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Cierre sin pedir tarjetas, §Resultado · principios 2 y 3
- **Depends on:** DSK-031, DSK-028, CORE-008
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/, central/src/main/java/com/sigebox/central/service/ResultService.java, central/src/main/java/com/sigebox/central/service/RoundService.java, central/src/main/java/com/sigebox/central/export/, central/src/test/java/com/sigebox/central/ui/result/, central/src/test/java/com/sigebox/central/service/ResultServiceTest.java, central/src/test/java/com/sigebox/central/service/RoundServiceTest.java, central/src/test/java/com/sigebox/central/export/, central/src/main/java/com/sigebox/central/server/JudgeHub.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cerrar el último round programado deja la pelea terminada sola; no existe "Terminar pelea"; la terminación anticipada sigue igual
  - Resultado muestra por juez cada round, los descuentos y la suma de cada esquina, más una fila de sumas por juez; todo de `core` con descuentos; **sin** ganador, tipo de decisión ni botón "Actualizar"; se actualiza sola ≤ 1 s después de cada `ACK` o descuento
  - "Cerrar pelea" se habilita al llegar todas las tarjetas finales (o con terminación); lo guardado = lo calculado con los descuentos vigentes al cerrar (prueba)
  - PDF y CSV siguen con ganador y decisión y agregan los descuentos (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.ui.result.*' --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba de `RoundService`: cerrar el último round deja la pelea terminada

## DSK-027 · Central sin capacitación: etiquetas arriba, "Qué sigue" en cada pantalla

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Formularios · spec 003 §Sin capacitación
- **Depends on:** DSK-026, DSK-029, DSK-032, DSK-033, DSK-025
- **Paths:** central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/, central/src/main/resources/com/sigebox/central/, central/src/test/java/com/sigebox/central/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Todo campo de formulario de la central usa el campo de DSK-026 (etiqueta arriba, ejemplo dentro); prueba que recorre las pantallas y no encuentra un `TextField`/`Spinner`/`DatePicker` sin `Label` asociado
  - Cada pantalla muestra una línea "Qué sigue"; todo botón deshabilitado dice por qué
  - `HelpButton.connection(...)` (DSK-026) junto a cada juez desconectado en Jueces (`SetupScreen`) y En vivo (`RoundsScreen`); prueba
  - Jueces (`SetupScreen`) muestra el QR con `QrCode` e `Invitation.qrUri()` (forma `c=código`, ADR 0004) de DSK-033; prueba: el QR mostrado se decodifica al URI nuevo
  - Ningún código en mayúsculas ni enum visible (prueba con `ScreenshotHarness` o el árbol de nodos); "Función" no aparece en ninguna pantalla
  - Evidencia: capturas de un evento completo de 2 peleas con judge-sim (rama `evidence/dsk-027`), revisadas con `design-critic`
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba que recorre las pantallas buscando campos sin etiqueta

## DOC-001 · README, runbook y demo para eventos

- **Type:** docs
- **Priority:** P2
- **Estimate:** 3 h
- **Rubric / Spec:** spec 004 · spec 003 · pedido de cris ("mejora el MD")
- **Depends on:** DSK-027, AND-021, QA-004
- **Paths:** README.md, docs/runbook.md, docs/demo.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - README: qué es, las tres carpetas, requisitos (JDK 25, Android SDK), cómo construir, probar y correr cada app, el simulador de jueces (`--codes`), empaquetar la central y una guía corta del evento (Inicio → Nuevo evento → Jueces → En vivo → Resultado) que remite al runbook
  - Runbook: unirse con código, guía "?", plan B sin "Capturar desde papel" (volver a papel), descuentos
  - Todo comando del README se corrió en esta máquina y funciona tal cual
- **Verify:** `test -s README.md && bash tools/smoke.sh`
- **Next step:** correr cada comando del README actual y anotar los que fallan

## CORE-007 · Protocolo: código de lugar y fin de evento

- **Type:** contract
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Unirse con código y QR, §Al terminar una pelea · ADR 0004
- **Depends on:** CORE-006, CORE-002, CORE-005
- **Paths:** core/schemas/, core/src/main/java/com/sigebox/core/protocol/, core/src/test/java/com/sigebox/core/protocol/, demo_data/mensajes/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `CODE_LOOKUP`, `CODE_INFO`, `CODE_UNKNOWN` y `EVENT_ENDED` existen en `MessageType`, `Messages`, record validado, esquema (`core/schemas/README.md` actualizado) y fixture; `ProtocolSchemaTest` los cubre; `code` exige exactamente 6 dígitos (prueba con 5, 7 y letras)
  - `JoinUri` genera `sigebox://join?h=&p=&c=[&f=]` y sigue leyendo la forma vieja (`s`, `seat`, `t`); pruebas de las dos
  - `JOIN`, `HELLO` y `DeviceProof` no cambian (las pruebas existentes siguen sin tocarse)
  - Compila con `-Xlint:all -Werror`, sin APIs fuera de Android 26; JaCoCo ≥ 80 %
  - Antes del push: `uak msg impact:CORE-007 --kind contract` con los mensajes nuevos y qué hacer
- **Verify:** `core/gradlew -p core build`
- **Next step:** fixture `CODE_LOOKUP.json` y caso en `ProtocolSchemaTest` que falla

## CORE-008 · Descuentos de punto en el resultado

- **Type:** contract
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §En vivo · ADR 0005 · principio 2
- **Depends on:** CORE-006, CORE-002
- **Paths:** core/src/main/java/com/sigebox/core/model/, core/src/main/java/com/sigebox/core/scoring/, core/src/test/java/com/sigebox/core/scoring/, core/src/test/resources/scoring/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `Descuento` (round, esquina, 1 punto, anulado) y `ResultCalculator.calcular(..., descuentos)`: cada descuento vigente resta 1 a esa esquina en ese round en la tarjeta de cada juez, sin bajar de 0; los anulados no cuentan
  - El resultado expone por juez: puntos por round ya descontados, descuentos aplicados y suma de cada esquina; ganador y decisión con las sumas descontadas
  - La firma vieja de `calcular` da lo mismo que hoy con `pelea_referencia.json` (prueba sin editar las existentes)
  - Caso de referencia calculado a mano en `core/src/test/resources/scoring/` (2 descuentos de esquinas distintas, 1 anulado, 2 en el mismo round) y su prueba
  - Compila con `-Xlint:all -Werror`, sin APIs fuera de Android 26; JaCoCo ≥ 80 %
  - Antes del push: `uak msg impact:CORE-008 --kind contract` con la firma nueva
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba con un descuento a la roja en el round 1 que falla

## DSN-004 · Guía visual v4: negro, blanco y dorado, logo de guantes

- **Type:** design
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Imagen y diseño, §Formularios, §Ayuda de conexión, §Arranque
- **Depends on:** CORE-006, DSN-001, DSN-002, DSN-003, DSK-013, DSK-017
- **Paths:** docs/DESIGN.md, docs/design/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `docs/DESIGN.md` v4 (reemplaza v3): paleta negro/blanco/dorado en claro y oscuro con tabla de contraste AA medida para cada par texto/fondo; rojo y azul solo para esquinas; tipografía (Barlow Condensed + Inter, ya empaquetadas)
  - Componentes descritos para las dos apps: pantalla de carga, botón principal y secundario, campo con etiqueta arriba y ejemplo dentro, tarjeta, skeleton (con movimiento reducido), barra de pasos con paso activo, botón "?" e Inicio con lista de eventos
  - Logo: 2–3 opciones de guantes rojos estilo ilustración con URL de origen y licencia verificada (CC0/dominio público, uso comercial sin atribución obligatoria) en `docs/design/CREDITOS.md`; se pregunta a cris (`uak msg human`) cuál usar **antes** de descargar; la elegida queda en `docs/design/logo/` (SVG o PNG ≥ 1024 px) con su licencia
  - `docs/design/guia-conexion.md`: pasos cortos en español para recuperar la conexión (teléfono y central), sin internet; es el texto que copian AND-020 y DSK-026
  - Revisión con `design-critic` sobre maquetas o capturas
- **Verify:** `test -s docs/DESIGN.md && test -s docs/design/CREDITOS.md && test -s docs/design/guia-conexion.md && grep -q 'v4' docs/DESIGN.md`
- **Next step:** buscar opciones de logo con licencia CC0 y anotarlas en `CREDITOS.md`

## DSK-029 · Inicio con historial de eventos y pantalla de carga

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Arranque e inicio
- **Depends on:** DSK-023, DSN-004
- **Paths:** central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/Screens.java, central/src/main/java/com/sigebox/central/ui/inicio/, central/src/main/java/com/sigebox/central/ui/splash/, central/src/main/resources/com/sigebox/central/img/, central/src/test/java/com/sigebox/central/ui/inicio/, central/src/test/java/com/sigebox/central/ui/splash/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Al abrir: pantalla de carga con el logo de DSN-004 mientras `Database` migra y `RecoveryService` reconstruye (≥ 600 ms, ≤ 3 s sin error); si falla, el error en español
  - Después de los términos, Inicio: eventos del historial (nombre, fecha, peleas, cerradas), del más reciente al más antiguo, y "Nuevo evento" como acción principal; prueba con 3 eventos
  - Abrir un evento lleva a su pelea activa o a su cartelera; desde cualquier pantalla se puede volver a Inicio
  - Barra de pasos: Evento · Jueces · En vivo · Resultado
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.*'`
- **Next step:** prueba de `InicioScreen` que lista 3 eventos ordenados

## DSK-030 · Quitar Corrección y "Ver resumen parcial"

- **Type:** feature
- **Priority:** P1
- **Estimate:** 3 h
- **Rubric / Spec:** spec 004 §En vivo, §Quitar Corrección · principio 3
- **Depends on:** DSK-029
- **Paths:** central/src/test/java/com/sigebox/central/ui/ScreenshotHarness.java, central/src/main/java/com/sigebox/central/ui/inicio/Nav.java, central/src/test/java/com/sigebox/central/ui/inicio/, central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/correction/, central/src/main/java/com/sigebox/central/service/CorrectionService.java, central/src/main/java/com/sigebox/central/ui/rounds/, central/src/test/java/com/sigebox/central/ui/correction/, central/src/test/java/com/sigebox/central/service/CorrectionServiceTest.java, central/src/test/java/com/sigebox/central/ui/rounds/
- **Freeze-Allowed:** no
- **Acceptance:**
  - No existe la sección ni el enlace Corrección (ni "Corregir tarjeta" ni "Capturar desde papel"); enlaces secundarios: Inicio · Terminación · Bitácora
  - En vivo no tiene "Ver resumen parcial"; prueba: ningún nodo de En vivo muestra un total ni un ganador
  - Las tarjetas `CORREGIDA`/`CAPTURADA` de peleas viejas siguen contando en el resultado y en el acta (prueba)
  - Las pruebas que solo cubrían lo quitado se borran junto con su código (no se edita ninguna otra prueba)
  - `CorrectionService` se conserva (crea las tarjetas `CORREGIDA`/`CAPTURADA` de peleas viejas y lo usa `JudgeHubHandoffTest`); se borran `CorrectionScreen` y su captura "05-correccion" del `ScreenshotHarness`
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de que `RoundsScreen` no tiene el botón de resumen parcial

## DSK-031 · Punto menos a una esquina en En vivo

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §En vivo · ADR 0005
- **Depends on:** CORE-008, DSK-030, DSK-025
- **Paths:** central/src/main/java/com/sigebox/central/service/DescuentoService.java, central/src/main/java/com/sigebox/central/db/DescuentoRepository.java, central/src/main/java/com/sigebox/central/ui/rounds/, central/src/main/java/com/sigebox/central/server/ServerEvents.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/test/java/com/sigebox/central/service/DescuentoServiceTest.java, central/src/test/java/com/sigebox/central/db/DescuentoRepositoryTest.java, central/src/test/java/com/sigebox/central/ui/rounds/
- **Freeze-Allowed:** no
- **Acceptance:**
  - "−1 roja" y "−1 azul" con round (por defecto el actual) y confirmación, mientras la pelea no termina; sin límite de veces (prueba con 3 en el mismo round)
  - Se guarda en `descuento` antes de mostrarse y queda en bitácora (`DESCUENTO`, en español con `Labels`)
  - Anular pide motivo, marca anulado (no borra) y queda en bitácora (`DESCUENTO_ANULADO`); prueba
  - Lista de descuentos de la pelea visible en En vivo; ningún total ni ganador (principio 3); `ServerEvents` avisa del cambio
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.DescuentoServiceTest' --tests 'com.sigebox.central.db.*' --tests 'com.sigebox.central.ui.rounds.*'`
- **Next step:** `DescuentoServiceTest`: poner y anular un descuento

## DSK-032 · Todas las secciones se actualizan solas, con skeletons

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Datos siempre al día
- **Depends on:** DSK-024, DSK-025, DSK-026, DSK-033
- **Paths:** central/src/main/java/com/sigebox/central/ui/termination/, central/src/main/java/com/sigebox/central/ui/log/, central/src/main/java/com/sigebox/central/ui/setup/, central/src/main/java/com/sigebox/central/ui/inicio/, central/src/main/java/com/sigebox/central/ui/LiveRefresh.java, central/src/test/java/com/sigebox/central/ui/termination/, central/src/test/java/com/sigebox/central/ui/log/, central/src/test/java/com/sigebox/central/ui/LiveRefreshTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Toda pantalla visible (Inicio, Evento, Jueces, En vivo, Resultado, Terminación, Bitácora) muestra cualquier cambio que la afecte ≤ 1 s, vía `ServerEvents` + `Timeline` de 1 s; prueba por pantalla con un cambio externo
  - No queda ningún botón "Actualizar" en la central (prueba que recorre el árbol de nodos)
  - Mientras carga, cada sección muestra el `Skeleton` de DSK-026 en lugar de vacío o "Cargando…"
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.*'`
- **Next step:** `LiveRefreshTest`: Bitácora muestra un evento nuevo sin pulsar nada

## DSK-033 · Código de 6 dígitos por lugar, QR verificado y fin de evento

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Unirse con código y QR · ADR 0004 · plan 004 §Threat model
- **Depends on:** CORE-007, DSK-028
- **Paths:** central/src/main/java/com/sigebox/central/server/SeatTokens.java, central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/java/com/sigebox/central/service/FightService.java, central/src/main/java/com/sigebox/central/ui/setup/QrCode.java, central/judge-sim/src/, central/src/test/java/com/sigebox/central/server/, central/src/test/java/com/sigebox/central/ui/setup/QrCodeTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cada lugar tiene un código de 6 dígitos (solo números), único entre los lugares de las peleas abiertas del evento (prueba con 20 peleas × 5 lugares)
  - `CODE_LOOKUP` → `CODE_INFO` (lugar libre) o `CODE_UNKNOWN` (no existe, usado o cerrada); 1 búsqueda/s por conexión; al 5.º `CODE_UNKNOWN` cierra la conexión y lo anota en bitácora (pruebas); `EVENT_ENDED` entrante se rechaza
  - El QR que se muestra contiene el `JoinUri` nuevo: prueba que genera la imagen con zxing, la decodifica y obtiene el mismo URI
  - Al cerrar la última pelea del evento se manda `EVENT_ENDED` a los teléfonos conectados (prueba)
  - `judge-sim --codes C1,C2,C3 --host IP` se une solo con códigos; `--fight/--tokens` sigue funcionando
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.central.ui.setup.*' && central/gradlew -p central :judge-sim:test`
- **Next step:** prueba de `SeatTokens`: códigos únicos entre peleas abiertas

## AND-018 · Pantalla de carga y unirse con nombre, código e IP

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Arranque, §Unirse con código y QR · ADR 0004
- **Depends on:** CORE-007, DSN-004
- **Paths:** android/app/src/main/java/com/sigebox/juez/MainActivity.java, android/app/src/main/java/com/sigebox/juez/join/JoinActivity.java, android/app/src/main/java/com/sigebox/juez/join/JoinRequest.java, android/app/src/main/java/com/sigebox/juez/join/QrParser.java, android/app/src/main/java/com/sigebox/juez/net/JudgeConnection.java, android/app/src/main/res/layout/activity_join.xml, android/app/src/main/res/values/strings_join.xml, android/app/src/main/res/drawable/splash.xml, android/app/src/main/res/values/themes.xml, android/app/src/main/AndroidManifest.xml, android/app/src/test/java/com/sigebox/juez/join/, android/app/src/test/java/com/sigebox/juez/net/JudgeConnectionCodeTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Pantalla de carga con el logo de DSN-004 al abrir (tema de arranque, sin dependencias nuevas), ≤ 3 s en Android 8
  - Unirse pide solo Nombre, Código (exactamente 6 dígitos, teclado numérico, rechaza otra cosa; prueba) e IP; "Escanear QR" es la acción principal
  - Con el código: `CODE_LOOKUP` → `CODE_INFO` → `JOIN` firmado de siempre (prueba con MockWebServer); `CODE_UNKNOWN` muestra "Ese código no es válido. Pídele a la mesa el código de tu lugar."
  - `QrParser` lee el QR nuevo (`c`) y el viejo (`s`/`seat`/`t`) y llena los campos (pruebas)
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.join.*' --tests 'com.sigebox.juez.net.*'`
- **Next step:** prueba de que el campo Código rechaza 5 dígitos y letras

## AND-019 · Esperar la siguiente pelea o volver al inicio al terminar el evento

- **Type:** feature
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** spec 004 §Al terminar una pelea, en el teléfono · ADR 0004
- **Depends on:** CORE-007, AND-017, AND-018
- **Paths:** android/app/src/main/java/com/sigebox/juez/net/JudgeRuntime.java, android/app/src/main/java/com/sigebox/juez/net/JudgeListener.java, android/app/src/main/java/com/sigebox/juez/wait/, android/app/src/main/res/layout/activity_next_fight.xml, android/app/src/main/res/values/strings_wait.xml, android/app/src/main/AndroidManifest.xml, android/app/src/test/java/com/sigebox/juez/wait/, android/app/src/test/java/com/sigebox/juez/net/JudgeRuntimeTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Al recibir `FIGHT_CLOSED` de su pelea: pantalla "Espera la siguiente pelea" (con esquinas si ya llegó `NEXT_FIGHT`) hasta que la central la abra; con `NEXT_FIGHT` sigue como hoy (AND-013)
  - Al recibir `EVENT_ENDED`: "El evento terminó" y regreso a Unirse con el nombre ya escrito; se borra la sesión del lugar (prueba)
  - Nada se pierde: si hay envíos pendientes en la `Outbox`, se entregan antes de cambiar de pantalla (principio 1; prueba)
  - `AutoFinalCard` (AND-017) se registra una vez por proceso en `JudgeRuntime` y no en `ScoreActivity`: si la app reinicia en otra pantalla, la tarjeta final automática sigue funcionando (prueba). Decisión de cris, 2026-11-03
  - La nueva Activity se declara en el manifiesto
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.wait.*' --tests 'com.sigebox.juez.net.*'`
- **Next step:** prueba de `JudgeRuntime` con `EVENT_ENDED`

## AND-020 · Botón "?" con la guía de conexión en el teléfono

- **Type:** feature
- **Priority:** P1
- **Estimate:** 3 h
- **Rubric / Spec:** spec 004 §Ayuda de conexión
- **Depends on:** DSN-004
- **Paths:** android/app/src/main/java/com/sigebox/juez/help/, android/app/src/main/java/com/sigebox/juez/ui/TopBar.java, android/app/src/main/res/layout/dialog_help.xml, android/app/src/main/res/values/strings_help.xml, android/app/src/test/java/com/sigebox/juez/help/
- **Freeze-Allowed:** no
- **Acceptance:**
  - "?" siempre en la barra superior y destacado mientras dice "Sin conexión"; abre la guía de `docs/design/guia-conexion.md` en un diálogo (texto en `strings_help.xml`, sin internet; sin Activity nueva)
  - La guía muestra la IP a la que intenta conectarse y el estado actual
  - Prueba Robolectric: con estado desconectado el "?" es visible y abre la guía
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.help.*'`
- **Next step:** prueba de que `TopBar` muestra "?" sin conexión

## AND-021 · Rediseño v4 de la app del juez

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 004 §Imagen y diseño, §Formularios, §Datos siempre al día · DSN-004
- **Depends on:** DSN-004, AND-017, AND-018, AND-019, AND-020
- **Paths:** android/app/src/main/java/com/sigebox/juez/finalcard/, android/app/src/main/res/values/, android/app/src/main/res/values-night/, android/app/src/main/res/drawable/, android/app/src/main/res/mipmap-anydpi/, android/app/src/main/res/mipmap-hdpi/, android/app/src/main/res/mipmap-mdpi/, android/app/src/main/res/mipmap-xhdpi/, android/app/src/main/res/mipmap-xxhdpi/, android/app/src/main/res/mipmap-xxxhdpi/, android/app/src/main/res/layout/, android/app/src/main/AndroidManifest.xml, android/app/src/main/java/com/sigebox/juez/ui/, android/app/src/test/java/com/sigebox/juez/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Paleta v4 en claro y oscuro con contraste AA (prueba de colores), ícono de la app con el logo, rojo y azul solo para esquinas
  - Tokens `logo_negro`, `logo_rojo` y `logo_claro` en `colors.xml` con los colores exactos del SVG; `drawable/splash.xml` (AND-018, hoy con colores del framework) los usa
  - Todo campo con etiqueta arriba siempre visible y ejemplo dentro (prueba que recorre los layouts)
  - Skeleton con la forma de la tarjeta mientras llega el primer `STATE` (prueba)
  - Se borra `FinalCardActivity` (sin uso desde AND-017) y su entrada del manifiesto
  - Evidencia: capturas en emulador de cada pantalla en claro y oscuro, revisadas con `design-critic`
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de contraste de `colors.xml` v4

## QA-004 · Integración: evento de 2 peleas con código, descuentos y fin de evento

- **Type:** test
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** spec 004 · principios 1 y 2 · NFR latencia
- **Depends on:** DSK-024, DSK-033, AND-019
- **Paths:** central/src/test/java/com/sigebox/central/it/EventoTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - 3 jueces simulados se unen solo con código; 2 peleas de 3 rounds; 2 descuentos (1 anulado); tarjetas finales automáticas; resultado = cálculo a mano de `core`
  - Al cerrar la pelea 1 los jueces pasan a la 2 sin volver a emparejar; al cerrar la 2 reciben `EVENT_ENDED`
  - Corte de 60 s de un juez durante la pelea 2: 0 calificaciones perdidas; último `ACK` → Resultado listo ≤ 1 s (p95)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.it.EventoTest'`
- **Next step:** esqueleto de `EventoTest` a partir de `FuncionFlowTest`

## DSK-034 · Etiqueta en español para `CARD_OVER_CAPTURE` (followup de DSK-028)

- **Type:** fix
- **Priority:** P0
- **Estimate:** 30 min
- **Rubric / Spec:** spec 003 §Español en las interfaces · `main` en rojo tras DSK-028 + DSK-025
- **Depends on:** DSK-028, DSK-025
- **Paths:** central/src/main/java/com/sigebox/central/ui/Labels.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `LabelsTest.cadaTipoDeEventoQueEscribeLaCentralTieneEtiqueta` pasa sin editarla: `CARD_OVER_CAPTURE` tiene etiqueta en español
  - La suite completa de la central pasa
- **Verify:** `central/gradlew -p central test`
- **Next step:** agregar la entrada a `Labels.EVENTOS`

## DSK-035 · Inicio solo con eventos; barra del evento con Bitácora y regreso a Inicio

- **Type:** feature
- **Priority:** P0
- **Estimate:** 4 h
- **Rubric / Spec:** spec 005 §Inicio y navegación
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/Screens.java, central/src/main/java/com/sigebox/central/ui/inicio/Nav.java, central/src/main/java/com/sigebox/central/ui/inicio/InicioScreen.java, central/src/main/java/com/sigebox/central/ui/theme/StepsBar.java, central/src/test/java/com/sigebox/central/ui/inicio/, central/src/test/java/com/sigebox/central/ui/theme/ComponentsTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Inicio muestra solo la lista de eventos, "Nuevo evento", "?" y el cambio de tema; sin barra de pasos ni enlaces del evento (prueba)
  - Dentro de un evento la barra es Evento · Jueces · En vivo · Resultado con los enlaces Inicio · Terminación · Bitácora, "?" y tema; Terminación sale en DSK-036, cuando ya vive en En vivo (prueba)
  - Volver a Inicio quita la barra; entrar a otro evento muestra ese evento en todas las secciones (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.inicio.*' --tests 'com.sigebox.central.ui.theme.*'`
- **Next step:** prueba de que Inicio no tiene StepsBar

## DSK-036 · En vivo: abrir round solo con los jueces conectados y terminar la pelea ahí mismo

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 005 §En vivo y terminación · principios 1 y 2
- **Depends on:** DSK-035, DSK-040
- **Paths:** central/src/main/java/com/sigebox/central/ui/inicio/Nav.java, central/src/test/java/com/sigebox/central/ui/inicio/NavTest.java, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/main/java/com/sigebox/central/ui/termination/, central/src/main/java/com/sigebox/central/service/TerminationService.java, central/src/main/java/com/sigebox/central/service/ResultService.java, central/src/main/java/com/sigebox/central/ui/result/ResultStepScreen.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/rounds/RoundsScreenTest.java, central/src/test/java/com/sigebox/central/ui/rounds/RoundsGateTest.java, central/src/test/java/com/sigebox/central/ui/termination/, central/src/test/java/com/sigebox/central/service/TerminationServiceTest.java, central/src/test/java/com/sigebox/central/service/TerminationAutoCloseTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - "Abrir round" desactivado mientras falte conectar un juez; dice cuál falta y "…o baja los jueces en Evento si no va a llegar"; cerrar un round abierto sigue igual (prueba)
  - "Terminar pelea" en En vivo: el round es el abierto o el último cerrado (sin escribirlo), se pide solo el motivo y se confirma (prueba)
  - Al confirmar: la pelea queda cerrada con su resultado sin pulsar "Cerrar pelea", los teléfonos reciben `FIGHT_CLOSED` y `NEXT_FIGHT` o `EVENT_ENDED` como en un cierre normal, En vivo se actualiza en ≤ 1 s y se abre Resultado con la terminación (prueba que primero reproduce el fallo)
  - "Terminación" sale de los enlaces de la barra (quedan Inicio · Bitácora)
  - `RoundsScreenTest.thereIsOneActionCardWithTheRoundButtonOnly` y `NavTest.secondaryLinksAreInicioTerminacionAndBitacora` se reemplazan con `uak decision` (spec 005 §Decisions)
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba que termina una pelea y espera Resultado con la terminación sin cerrar a mano

## DSK-037 · Evento: "Agregar pelea" a la izquierda y bajar jueces o rounds del evento

- **Type:** feature
- **Priority:** P1
- **Estimate:** 5 h
- **Rubric / Spec:** spec 005 §Evento
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/ui/funcion/, central/src/main/java/com/sigebox/central/service/FuncionService.java, central/src/main/java/com/sigebox/central/db/FuncionRepository.java, central/src/main/java/com/sigebox/central/db/LugarJuezRepository.java, central/src/test/java/com/sigebox/central/ui/funcion/, central/src/test/java/com/sigebox/central/service/FuncionServiceTest.java, central/src/test/java/com/sigebox/central/service/FuncionCambioTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - "Agregar pelea" va a la izquierda de los campos de las esquinas, en la misma fila (prueba de orden de nodos)
  - Bajar jueces (1–5) o rounds (1–12) del evento cambia la base y todas las peleas programadas (sin empezar); no toca las empezadas o terminadas; anota el cambio en la Bitácora (prueba). La pelea que ya espera en Jueces la cubre DSK-040
  - Una pelea con su primer round abierto no cambia y la pantalla dice por qué (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.funcion.*' --tests 'com.sigebox.central.service.Funcion*'`
- **Next step:** prueba de que bajar a 2 jueces quita el lugar 3 de la pelea pendiente

## DSK-038 · Jueces: sin crear peleas y solo códigos de 6 números

- **Type:** fix
- **Priority:** P1
- **Estimate:** 3 h
- **Rubric / Spec:** spec 005 §Jueces
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/ui/setup/SetupScreen.java, central/src/test/java/com/sigebox/central/ui/setup/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Jueces no tiene formulario "Crear pelea"; empareja la pelea que sigue del evento; sin pelea pendiente dice "Agrega una pelea en Evento" con botón a Evento (prueba)
  - Solo se muestran los códigos de 6 números por lugar; el identificador de la pelea no aparece como "código" (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.setup.*'`
- **Next step:** prueba de que SetupScreen sin pelea no tiene campos de rounds ni jueces

## DSK-039 · Misma línea en todas las pantallas de la central

- **Type:** fix
- **Priority:** P1
- **Estimate:** 4 h
- **Rubric / Spec:** spec 005 §Una sola línea
- **Depends on:** DSK-035, DSK-036, DSK-037, DSK-038
- **Paths:** central/src/main/java/com/sigebox/central/ui/, central/src/main/java/com/sigebox/central/App.java, docs/runbook.md, central/src/test/java/com/sigebox/central/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cada título coincide con su sección de la barra; mismo verbo para la misma acción ("Nuevo evento" en Inicio y en el botón que lo crea); preguntas con "¿…?"; botones con mayúscula solo al inicio; "Qué sigue" con el mismo patrón
  - `ConsistencyTest` recorre todas las pantallas y falla en cualquiera de esos casos
  - Evidencia: capturas de cada pantalla en claro y oscuro revisadas con `design-critic`
  - Jueces sin pelea: botón "Ir a Evento" que lleva a Evento (spec 005 §Jueces; followup de DSK-038, que no tenía `App.java`) (prueba)
- **Verify:** `central/gradlew -p central test`
- **Next step:** `ConsistencyTest` con los títulos de cada sección

## DSK-040 · Bajar jueces o rounds de la pelea preparada antes del primer round

- **Type:** feature
- **Priority:** P0
- **Estimate:** 5 h
- **Rubric / Spec:** spec 005 §Evento · principios 1 y 2 · ADR 0004 (código de lugar)
- **Depends on:** DSK-037
- **Paths:** central/src/main/java/com/sigebox/central/service/FightService.java, central/src/main/java/com/sigebox/central/db/PeleaRepository.java, central/src/main/java/com/sigebox/central/db/LugarJuezRepository.java, central/src/main/java/com/sigebox/central/server/SeatTokens.java, central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/java/com/sigebox/central/ui/funcion/, central/src/main/java/com/sigebox/central/service/FuncionService.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/service/FightCambioTest.java, central/src/test/java/com/sigebox/central/service/FuncionCambioTest.java, central/src/test/java/com/sigebox/central/service/FuncionPreparadaTest.java, central/src/test/java/com/sigebox/central/server/SeatTokensTest.java, central/src/test/java/com/sigebox/central/server/JudgeHubCambioTest.java, central/src/test/java/com/sigebox/central/ui/funcion/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Mientras la pelea preparada (en Jueces) no haya abierto su primer round, Evento permite bajar sus jueces (1–5) y cambiar sus rounds (1–12), desde la base del evento o desde su fila; con un round abierto o cerrado no cambia y dice por qué (prueba). Sus jueces no suben (Jueces guarda el código de cada lugar): subir la base la deja como está
  - Al cambiar los rounds de la pelea preparada, los teléfonos ya aprobados reciben un `STATE` nuevo (el teléfono usa `rounds` para la tarjeta final) (prueba)
  - Nunca quita un lugar con un juez aprobado o esperando aprobación: si bajar dejaría fuera a uno, no cambia nada y dice qué juez es (prueba)
  - Los lugares que sobran pierden su código (por lugar, no toda la pelea): el código viejo responde `CODE_UNKNOWN` y una sesión abierta en ese lugar se cierra (prueba)
  - El cambio se anota en la Bitácora como `CARTELERA_CAMBIADA`; Jueces y En vivo muestran los lugares nuevos en ≤ 1 s
  - Revisión con `security-reviewer` (toca códigos y sesiones)
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de que bajar a 2 jueces con el lugar 3 sin juez quita su código

## DSN-005 · Guía visual v5 «Arena nocturna»

- **Type:** design
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 006
- **Depends on:** DSN-004
- **Paths:** docs/DESIGN.md, docs/design/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `docs/DESIGN.md` v5 (reemplaza v4, conserva sus principios vigentes): barra lateral, encabezado, aviso "Qué sigue", stepper, menú ⋯, chips, avatar, anillo de avance y segmentos de rounds; tokens de radio, espaciado y movimiento con los mismos nombres en las dos apps
  - Tabla AA medida para cada par nuevo (fondos tenues de conectado y pendiente, chips) en claro y oscuro
  - Íconos: set elegido con licencia libre y URL anotados en `docs/design/CREDITOS.md`; lista de los íconos que usa cada app
  - Movimiento: duraciones, curvas y qué hace "reducir movimiento" en cada app
- **Verify:** `grep -q 'v5' docs/DESIGN.md && grep -q 'Lucide' docs/design/CREDITOS.md`
- **Next step:** tokens nuevos y tabla AA en DESIGN.md

## DSK-041 · Central v5: íconos, componentes y movimiento

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Central, §Las dos
- **Depends on:** DSN-005
- **Paths:** central/src/main/java/com/sigebox/central/ui/theme/, central/src/main/resources/com/sigebox/central/app.css, central/src/main/resources/com/sigebox/central/light.css, central/src/main/resources/com/sigebox/central/dark.css, central/src/main/resources/com/sigebox/central/v5-shell.css, central/src/main/resources/com/sigebox/central/v5-evento.css, central/src/main/resources/com/sigebox/central/v5-envivo.css, central/src/main/resources/com/sigebox/central/v5-resultado.css, central/src/test/java/com/sigebox/central/ui/theme/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `Icons`: íconos de línea como `SVGPath` (sin dependencias), con color del tema y tamaño 16/20/24 (prueba)
  - `Stepper` (− valor +) con rango, teclado (flechas, + y −) y texto accesible; `ActionMenu` (⋯), `Callout` ("Qué sigue" con ícono), `Chip`, `Avatar` (iniciales) (prueba)
  - `Motion`: entrada de pantalla (fundido + 8 px, ≤ 220 ms), hover y presión; con "reducir movimiento" solo fundidos ≤ 150 ms (prueba)
  - Tokens v5 en `app.css`, `light.css` y `dark.css`; las hojas `v5-*.css` existen y `Theme` las carga, para que cada área tenga la suya
  - Las pantallas actuales siguen funcionando (suite completa en verde)
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de `Stepper` con rango y teclado

## DSK-042 · Central v5: barra lateral, encabezado y transición entre pantallas

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Central
- **Depends on:** DSK-041
- **Paths:** central/src/main/java/com/sigebox/central/ui/theme/SideNav.java, central/src/main/java/com/sigebox/central/ui/theme/StepsBar.java, central/src/main/java/com/sigebox/central/ui/theme/PageHeader.java, central/src/main/java/com/sigebox/central/ui/inicio/Nav.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/resources/com/sigebox/central/v5-shell.css, central/src/test/java/com/sigebox/central/ui/theme/SideNavTest.java, central/src/test/java/com/sigebox/central/ui/theme/PageHeaderTest.java, central/src/test/java/com/sigebox/central/ui/inicio/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Barra lateral: logo, evento en curso con su avance, pasos con ícono (✓ terminados, punto que late en En vivo con round abierto), Bitácora, Inicio, ayuda y tema; fuera del evento, como spec 005 (prueba)
  - `PageHeader`: contexto, título de la sección y acción principal a la derecha (prueba)
  - Cambio de pantalla con `Motion` (prueba con reducir movimiento)
  - La API de la barra (`select`, `showEvent`) se conserva: `NavModeTest` y `ConsistencyTest` siguen en verde
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de `SideNav` con el avance del evento

## DSK-043 · Central v5: Inicio y Evento

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Central
- **Depends on:** DSK-042
- **Paths:** central/src/main/java/com/sigebox/central/ui/inicio/InicioScreen.java, central/src/main/java/com/sigebox/central/ui/inicio/NuevoEventoScreen.java, central/src/main/java/com/sigebox/central/ui/inicio/CarteleraScreen.java, central/src/main/java/com/sigebox/central/ui/funcion/, central/src/main/resources/com/sigebox/central/v5-evento.css, central/src/test/java/com/sigebox/central/ui/funcion/, central/src/test/java/com/sigebox/central/ui/inicio/InicioV5Test.java, central/src/test/java/com/sigebox/central/ui/inicio/InicioTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cartelera como lista: número, esquinas con punto de color, rounds, jueces, estado y menú ⋯ con todas las acciones de hoy (prueba)
  - Base del evento y nuevo evento con `Stepper`; ningún `Spinner` en estas pantallas (prueba)
  - Inicio con tarjetas de evento y estado vacío dibujado
  - Capturas claro y oscuro revisadas por un crítico de diseño
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de que la fila de la cartelera tiene menú ⋯ y no botones sueltos

## DSK-044 · Central v5: Jueces y En vivo

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Central · principio 3
- **Depends on:** DSK-042
- **Paths:** central/src/main/java/com/sigebox/central/ui/setup/, central/src/main/java/com/sigebox/central/ui/rounds/, central/src/main/java/com/sigebox/central/ui/termination/, central/src/main/resources/com/sigebox/central/v5-envivo.css, central/src/test/java/com/sigebox/central/ui/setup/, central/src/test/java/com/sigebox/central/ui/rounds/, central/src/test/java/com/sigebox/central/ui/termination/
- **Freeze-Allowed:** no
- **Acceptance:**
  - En vivo: anillo de tarjetas recibidas, segmentos de rounds y una tarjeta por juez (iniciales, conexión, estado del round); sin puntos ni totales (prueba)
  - Jueces: tarjetas de lugar con código grande, QR y estado con chip (prueba)
  - Capturas claro y oscuro revisadas por un crítico de diseño
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de que En vivo muestra el anillo con N de M tarjetas y ningún marcador

## DSK-045 · Central v5: Resultado, ventana de resultado, Bitácora y ayuda

- **Type:** feature
- **Priority:** P2
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Central
- **Depends on:** DSK-042
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/, central/src/main/java/com/sigebox/central/ui/log/, central/src/main/java/com/sigebox/central/ui/help/, central/src/main/java/com/sigebox/central/ui/terms/, central/src/main/java/com/sigebox/central/ui/splash/, central/src/main/resources/com/sigebox/central/v5-resultado.css, central/src/test/java/com/sigebox/central/ui/result/, central/src/test/java/com/sigebox/central/ui/log/, central/src/test/java/com/sigebox/central/ui/help/, central/src/test/java/com/sigebox/central/ui/terms/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Resultado y su ventana con el encabezado v5; los totales entran contando (solo con la pelea cerrada)
  - Bitácora con chips de tipo y filtros v5; ayuda y términos con el mismo estilo
  - Capturas claro y oscuro revisadas por un crítico de diseño
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de la ventana de resultado con el encabezado v5

## DSK-046 · Follow-up de DSK-040: STATE al aprobar y al reenviar un JOIN aprobado

- **Type:** fix
- **Priority:** P0
- **Estimate:** 1 h
- **Rubric / Spec:** spec 005 §En vivo
- **Depends on:** DSK-040
- **Paths:** central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/test/java/com/sigebox/central/server/JudgeHubCodeTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Al aprobar un juez, el teléfono recibe `STATE` antes de `JOIN_APPROVED` sin reconectar (prueba)
  - Un `JOIN` de un lugar ya aprobado recibe `STATE` antes de `JOIN_APPROVED` (prueba)
  - Con eso el teléfono sale del esqueleto y manda la tarjeta final automática al terminar la pelea
- **Verify:** `central/gradlew -p central test`
- **Next step:** PR con las dos pruebas en verde

## AND-022 · Juez v5: tokens, íconos, chip de conexión y movimiento

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Juez, §Las dos
- **Depends on:** DSN-005
- **Paths:** android/app/src/main/res/values/colors.xml, android/app/src/main/res/values/themes.xml, android/app/src/main/res/values/dimens.xml, android/app/src/main/res/values/strings.xml, android/app/src/main/res/values-night/, android/app/src/main/res/values-sw400dp/, android/app/src/main/res/drawable/, android/app/src/main/res/color/, android/app/src/main/res/anim/, android/app/src/main/res/layout/view_top_bar.xml, android/app/src/main/res/layout/view_top_bar_brand.xml, android/app/src/main/java/com/sigebox/juez/ui/, android/app/src/test/java/com/sigebox/juez/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Tokens v5 en colores, dimensiones y estilos (mismos nombres que la central)
  - Íconos como vectores `ic_*` del set de DSN-005
  - Chip de conexión en la barra: Conectado (punto que late) y Sin conexión (anillo y texto) (prueba)
  - `Motion`: transición de eje compartido entre pantallas y lectura de la escala de animación del sistema (prueba con escala 0)
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba del chip de conexión con sus dos estados

## AND-023 · Juez v5: Puntuar, Enviada, Round tardío y Tarjeta final

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Juez · principio 3
- **Depends on:** AND-022
- **Paths:** android/app/src/main/java/com/sigebox/juez/score/, android/app/src/main/java/com/sigebox/juez/late/, android/app/src/main/java/com/sigebox/juez/finalcard/, android/app/src/main/res/layout/activity_score.xml, android/app/src/main/res/layout/activity_late_score.xml, android/app/src/main/res/layout/view_corner_card.xml, android/app/src/main/res/layout/view_confirm_sheet.xml, android/app/src/main/res/values/strings_score.xml, android/app/src/main/res/values/styles_score.xml, android/app/src/test/java/com/sigebox/juez/score/, android/app/src/test/java/com/sigebox/juez/late/, android/app/src/test/java/com/sigebox/juez/finalcard/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Segmentos de rounds; el número rueda al cambiar y hay háptica en − y + (prueba)
  - Con el `ACK`, "Round N enviado" con palomita que se dibuja, la tarjeta enviada y "Corregir esta tarjeta" (prueba)
  - Sin animación del sistema, los cambios aparecen sin movimiento (prueba)
  - Capturas claro y oscuro revisadas por un crítico de diseño
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de la pantalla Enviada tras el ACK

## AND-024 · Juez v5: Unirse, Espera de aprobación, Siguiente pelea y Términos

- **Type:** feature
- **Priority:** P2
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Juez
- **Depends on:** AND-022
- **Paths:** android/app/src/main/java/com/sigebox/juez/join/, android/app/src/main/java/com/sigebox/juez/wait/, android/app/src/main/java/com/sigebox/juez/terms/, android/app/src/main/java/com/sigebox/juez/help/, android/app/src/main/res/layout/activity_join.xml, android/app/src/main/res/layout/activity_scan.xml, android/app/src/main/res/layout/activity_terms.xml, android/app/src/main/res/layout/activity_waiting.xml, android/app/src/main/res/layout/activity_next_fight.xml, android/app/src/main/res/layout/dialog_help.xml, android/app/src/main/res/values/strings_join.xml, android/app/src/main/res/values/styles_join.xml, android/app/src/test/java/com/sigebox/juez/join/, android/app/src/test/java/com/sigebox/juez/wait/, android/app/src/test/java/com/sigebox/juez/help/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Unirse con campos v5 e ícono; Espera y Siguiente pelea con estado ilustrado y chip de conexión (prueba)
  - Términos y ayuda con el mismo estilo
  - Capturas claro y oscuro revisadas por un crítico de diseño
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de la pantalla de espera con el chip de conexión

## DSK-047 · Follow-up de DSK-044: detalles de Jueces y En vivo

- **Type:** fix
- **Priority:** P2
- **Estimate:** 2 h
- **Rubric / Spec:** spec 006 §Central
- **Depends on:** DSK-044
- **Paths:** central/src/main/java/com/sigebox/central/ui/setup/, central/src/main/java/com/sigebox/central/ui/rounds/, central/src/main/java/com/sigebox/central/ui/termination/, central/src/main/resources/com/sigebox/central/v5-envivo.css, central/src/test/java/com/sigebox/central/ui/setup/, central/src/test/java/com/sigebox/central/ui/rounds/, central/src/test/java/com/sigebox/central/ui/termination/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Jueces: las tarjetas de lugar llenan el ancho de la fila (prueba)
  - Jueces: el aviso "Falta que se conecten N jueces." va centrado
  - En vivo: "Sin conectar" usa el ícono wifi-off (prueba)
  - En vivo: sin el espacio vacío bajo "Terminar pelea" en Acciones
  - Capturas claro y oscuro revisadas por un crítico de diseño
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de que "Sin conectar" muestra el ícono wifi-off

## DSK-048 · Follow-up de DSK-043: FuncionV5Test depende de la fecha de hoy

- **Type:** fix
- **Priority:** P0
- **Estimate:** 0.25 d
- **Rubric / Spec:** spec 006 §Central
- **Depends on:** DSK-043
- **Paths:** central/src/test/java/com/sigebox/central/ui/funcion/FuncionV5Test.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `FuncionV5Test.elEncabezadoLlevaElEventoYLaSiguientePeleaComoAccionPrincipal` compara el contexto con la fecha guardada del evento, no con un literal (el evento se crea con la fecha de hoy y la prueba falla desde el 2026-11-10) (prueba)
  - Cambiar la prueba existente lo autoriza un humano (`uak allow DSK-048 --tests`)
- **Verify:** `central/gradlew -p central test --tests com.sigebox.central.ui.funcion.FuncionV5Test`
- **Next step:** usar `funciones.funcion(id).fecha()` en la aserción

## DSK-049 · Nuevo evento: el nombre sin texto de ejemplo

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.25 d
- **Rubric / Spec:** spec 006 §Central
- **Depends on:** none
- **Paths:** central/src/main/java/com/sigebox/central/ui/inicio/NuevoEventoScreen.java, central/src/test/java/com/sigebox/central/ui/inicio/
- **Freeze-Allowed:** no
- **Acceptance:**
  - El campo "Nombre (opcional)" de Nuevo evento no muestra el texto de ejemplo "Noche de box Iztapalapa": el prompt queda vacío (prueba)
  - Crear un evento sin nombre sigue funcionando igual (prueba)
  - Capturas claro y oscuro revisadas por un crítico de diseño
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de que el TextField del nombre tiene promptText vacío

## AND-025 · Unirme a la pelea: el nombre sin texto de ejemplo

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.25 d
- **Rubric / Spec:** spec 006 §App
- **Depends on:** none
- **Paths:** android/app/src/main/res/layout/activity_join.xml, android/app/src/main/res/values/strings_join.xml, android/app/src/test/java/com/sigebox/juez/
- **Freeze-Allowed:** no
- **Acceptance:**
  - En "Unirme a la pelea" el campo Nombre no muestra el placeholder "María López" (se quita `app:placeholderText` y el string `join_name_example`) (prueba)
  - Los ejemplos de Código (123456) e IP de la central se quedan: guían el formato
  - Capturas claro y oscuro revisadas por un crítico de diseño
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba Robolectric de que `join_name` no tiene placeholder

## DSK-050 · Tema oscuro: textos grises legibles y logo

- **Type:** fix
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 006 §Central, DESIGN v5 §3.8
- **Depends on:** none
- **Paths:** central/src/main/resources/com/sigebox/central/dark.css, central/src/main/resources/com/sigebox/central/v5-*.css, central/src/main/java/com/sigebox/central/ui/theme/Logo.java, central/src/main/java/com/sigebox/central/ui/theme/SideNav.java, central/src/test/java/com/sigebox/central/ui/theme/
- **Freeze-Allowed:** no
- **Acceptance:**
  - En tema oscuro los textos secundarios (`-sg-ink-2`, `-sg-ink-3`, `-sg-nav-ink`, `-sg-nav-ink-dim`, `-sg-on-bar-2`) pasan a blanco o casi blanco y cumplen contraste ≥ 7:1 sobre `-sg-bg` y `-sg-surface` (prueba)
  - Ningún CSS v5 fija un gris a mano que ignore los tokens del tema oscuro (prueba)
  - El logo se ve bien sobre fondo negro: sus trazos oscuros no se pierden (variante oscura del SVG o contorno claro) (prueba)
  - El tema claro no cambia
  - Capturas oscuro de Inicio, Nuevo evento, Cartelera, En vivo y Resultado revisadas por un crítico de diseño
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba de contraste de los tokens de dark.css en ThemeTest

## DSK-051 · Plantilla del PDF de resultados

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Central, docs/DESIGN.md
- **Depends on:** none
- **Paths:** central/src/main/java/com/sigebox/central/export/, central/src/main/resources/com/sigebox/central/export/, central/src/test/java/com/sigebox/central/export/
- **Freeze-Allowed:** no
- **Acceptance:**
  - El PDF sale de una plantilla con encabezado (logo, nombre y fecha del evento, número de pelea), bloque de resultado (ganador, método, decisión) y tabla de tarjetas por juez y round (prueba)
  - Pie con firmas de jueces y supervisor, fecha y hora de generación y número de página (prueba)
  - Colores de esquina rojo/azul y tipografía de DESIGN; legible impreso en blanco y negro
  - Los números siguen saliendo de `ResultSheet` (ResultCalculator); la plantilla no calcula nada (prueba)
  - Las pruebas de ExportService existentes siguen verdes
  - Captura del PDF de la pelea de referencia revisada por un crítico de diseño
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** boceto de la plantilla y prueba de que el PDF lleva encabezado y pie

## DSK-052 · Plantilla de Excel de resultados (.xlsx)

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 006 §Central
- **Depends on:** none
- **Paths:** central/build.gradle.kts, central/src/main/java/com/sigebox/central/export/, central/src/main/java/com/sigebox/central/ui/result/ResultScreen.java, central/src/test/java/com/sigebox/central/export/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Resultado exporta un .xlsx desde una plantilla: hoja Resumen (evento, pelea, ganador, método) y hoja Tarjetas (juez × round con totales) (prueba)
  - Encabezados con formato, columnas con ancho fijo, fila de títulos congelada, esquinas en rojo/azul (prueba)
  - Los números salen de `ResultSheet`, igual que el CSV y el PDF (prueba)
  - El CSV actual se conserva
  - La dependencia nueva (p. ej. Apache POI o fastexcel) la aprueba un humano antes de agregarla
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** decidir la librería con el humano y prueba de que el .xlsx trae las dos hojas

## AND-026 · Arnés de capturas de la app del juez

- **Type:** setup
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 007 §Acceptance (capturas)
- **Depends on:** none
- **Paths:** android/app/src/test/java/com/sigebox/juez/shots/, android/app/build.gradle.kts
- **Freeze-Allowed:** no
- **Acceptance:**
  - Una prueba Robolectric con gráficos nativos abre Términos, Unirse, Esperando aprobación, Puntuar (round abierto), Round enviado, Round tardío y Siguiente pelea con estado falso y guarda un PNG de 390 × 844 dp por pantalla, en claro y oscuro, en la carpeta de `SIGEBOX_SCREENSHOTS` (prueba)
  - Sin `SIGEBOX_SCREENSHOTS` la prueba se salta y CI no cambia
  - Capturas "antes" de la v5 guardadas en `.uak-shots/AND-026/`
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba que con `SIGEBOX_SCREENSHOTS` deja `score-claro.png` no vacío

## DSN-006 · Guía v6 «Esquina» en DESIGN.md

- **Type:** docs
- **Priority:** P1
- **Estimate:** 2 h
- **Rubric / Spec:** spec 007
- **Depends on:** none
- **Paths:** docs/DESIGN.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - `docs/DESIGN.md` gana la sección v6: tokens arena con su tabla AA medida, fila de esquina, anillo de rounds, píldoras, marca inclinada y la tabla "se adopta / no se adopta" de la spec 007
  - Deja escrito que el rojo y el azul siguen siendo solo de las esquinas (sin acento rojo) y que no hay barra de pestañas
  - Lo de la v5 que no cambia se conserva
- **Verify:** `grep -q "v6" docs/DESIGN.md`
- **Next step:** escribir la sección v6 a partir de la spec 007

## AND-027 · Tokens arena, píldoras y marca inclinada

- **Type:** feature
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 007 §Tendencias, plan 007 §Aditivo
- **Depends on:** AND-026
- **Paths:** android/app/src/main/res/values/colors.xml, android/app/src/main/res/values-night/colors.xml, android/app/src/main/res/values/themes.xml, android/app/src/main/res/values/styles_v6.xml, android/app/src/main/res/values/dimens.xml, android/app/src/main/java/com/sigebox/juez/ui/TopBar.java, android/app/src/main/java/com/sigebox/juez/ui/BrandText.java, android/app/src/main/res/layout/view_top_bar.xml, android/app/src/main/res/layout/view_top_bar_brand.xml, android/app/src/test/java/com/sigebox/juez/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Tokens nuevos `arena`, `arena_2`, `arena_line`, `on_arena`, `on_arena_2`, `ring_done`, `ring_current`, `ring_pending` en claro y oscuro; sus pares de texto pasan AA (prueba nueva `ContrastV6Test`)
  - Ningún token v4/v5 cambia de valor: `ThemeV4Test`, `ThemeV5Test` y `ContrastV4Test` siguen verdes sin tocarse
  - Estilos `Widget.Sigebox.Pill` (llena) y `Widget.Sigebox.Pill.Outline` con alto ≥ 56 dp y radio completo (prueba)
  - La marca "SIGEBOX" de la barra lleva inclinación leve y a 390 dp se lee completa (hoy se corta en "SIGEBO…"); la barra conserva logo y dorado (`TopBarV4Test` verde)
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** `ContrastV6Test` con los pares arena y su prueba roja

## AND-028 · Puntuar v6: anillo de rounds y filas de esquina

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 007 §Acceptance (Puntuar)
- **Depends on:** AND-027
- **Paths:** android/app/src/main/res/layout/activity_score.xml, android/app/src/main/res/layout/view_corner_row.xml, android/app/src/main/res/drawable/arena_row.xml, android/app/src/main/res/color/pill_arena_bg.xml, android/app/src/main/res/color/pill_arena_text.xml, android/app/src/main/res/values/styles_v6.xml, android/app/src/main/res/values/dimens.xml, android/app/src/main/java/com/sigebox/juez/ui/RoundRing.java, android/app/src/main/java/com/sigebox/juez/ui/CornerCard.java, android/app/src/main/java/com/sigebox/juez/score/, android/app/src/main/res/values/strings_score.xml, android/app/src/test/java/com/sigebox/juez/score/, android/app/src/test/java/com/sigebox/juez/ui/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Puntuar se pinta sobre `arena` en claro y oscuro (prueba)
  - Un anillo con un segmento por round: cerrados `ring_done`, actual `ring_current`, futuros `ring_pending`; en su centro "Round N" y "de M" (prueba)
  - Una fila por esquina: número ≥ 96 sp, etiqueta "Roja"/"Azul" con su píldora, − y + circulares ≥ 56 dp; Roja arriba (prueba)
  - "Enviar round" es una píldora llena en el tercio inferior (prueba)
  - Con reducir movimiento el anillo y el número cambian sin animación (prueba)
  - Las pruebas actuales de `score/` siguen verdes sin tocarse: mismos ids, háptica, número que rueda y sin totales
  - Capturas claro y oscuro en `.uak-shots/AND-028/` revisadas por design-critic contra `docs/DESIGN.md`
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de `RoundRing` con 12 rounds y el 3 abierto

## AND-029 · Round enviado y Round tardío v6

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 007 §Acceptance
- **Depends on:** AND-028
- **Paths:** android/app/src/main/res/layout/activity_score.xml, android/app/src/main/res/layout/activity_late_score.xml, android/app/src/main/java/com/sigebox/juez/score/SentPanel.java, android/app/src/main/java/com/sigebox/juez/late/, android/app/src/test/java/com/sigebox/juez/score/, android/app/src/test/java/com/sigebox/juez/late/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Round enviado y Round tardío usan `arena`, el anillo de rounds y la píldora (prueba)
  - La palomita, "Round N enviado" y "Corregir esta tarjeta" siguen como hoy (pruebas actuales verdes)
  - Capturas claro y oscuro revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de que el panel enviado se pinta sobre `arena`

## AND-030 · Unirse, Esperando, Siguiente pelea y Términos v6

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 007 §Acceptance (misma familia)
- **Depends on:** AND-027
- **Paths:** android/app/src/main/res/layout/activity_join.xml, android/app/src/main/res/layout/activity_waiting.xml, android/app/src/main/res/layout/activity_next_fight.xml, android/app/src/main/res/layout/activity_terms.xml, android/app/src/main/res/values/styles_join.xml, android/app/src/main/res/layout/view_fight_card.xml, android/app/src/main/res/values/strings_fight_card.xml, android/app/src/main/java/com/sigebox/juez/ui/FightCard.java, android/app/src/main/java/com/sigebox/juez/join/WaitingActivity.java, android/app/src/main/java/com/sigebox/juez/join/JoinActivity.java, android/app/src/main/java/com/sigebox/juez/wait/NextFightActivity.java, android/app/src/test/java/com/sigebox/juez/join/, android/app/src/test/java/com/sigebox/juez/wait/, android/app/src/test/java/com/sigebox/juez/terms/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cada pantalla tiene un título display, una sola acción principal en píldora llena y el resto en píldora de contorno (prueba)
  - Unirse: "Escanear QR" es la principal y "Unirme" con los datos escritos la secundaria; sin cuadrícula de mosaicos
  - Esperando y Siguiente pelea muestran la pelea como una tarjeta con las dos esquinas y el número de rounds en chip
  - Las pruebas actuales de esas pantallas siguen verdes sin tocarse
  - Capturas claro y oscuro revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de que `join_scan` usa el estilo píldora llena

## AND-031 · Pulido v6: notas P2 de design-critic

- **Type:** feature
- **Priority:** P2
- **Estimate:** 1 d
- **Rubric / Spec:** spec 007 §Acceptance (notas P2 de design-critic en .uak-shots/AND-027..030/critic.txt)
- **Depends on:** AND-029, AND-030
- **Paths:** android/app/src/main/res/layout/, android/app/src/main/res/drawable/, android/app/src/main/res/values/styles_v6.xml, android/app/src/main/res/values/strings_score.xml, android/app/src/main/java/com/sigebox/juez/ui/CornerCard.java, android/app/src/main/java/com/sigebox/juez/ui/ConnectionChip.java, android/app/src/main/java/com/sigebox/juez/ui/BrandText.java, android/app/src/main/java/com/sigebox/juez/score/, android/app/src/main/java/com/sigebox/juez/late/, android/app/src/test/java/com/sigebox/juez/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Las capturas incluyen Puntuar y Round tardío con puntos (10 / 9) y la píldora dorada de Enviar habilitada, en claro y oscuro
  - Sin boxeador, cada fila de esquina no repite "Roja"/"Azul": el nombre se oculta si es igual a la etiqueta (prueba)
  - Round tardío no repite el número del round entre título, etiqueta y anillo (prueba)
  - Los chips de estado de Puntuar y Round tardío sobre arena tienen el mismo color en claro y oscuro (prueba)
  - El botón deshabilitado de Términos pasa 3:1 de contraste; "Volver a Unirse" en fin de evento es píldora llena (prueba)
  - Fuera de alcance (decisión de cris): el chip "Sin conexión" de la barra y el "?" siguen como v5, porque ConnectionChipTest y TopBarV4Test los fijan
  - En Esperando sin chip de rounds, las píldoras Roja y Azul quedan separadas al menos 8 dp (prueba)
  - Las pruebas actuales siguen verdes sin tocarse; capturas claro y oscuro revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de que la fila de esquina oculta el nombre cuando es igual a la etiqueta

## DSK-053 · Cerrar pelea no congela la central y el resultado se puede reabrir

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 008 §Resultado
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/result/
- **Freeze-Allowed:** no
- **Acceptance:**
  - La ventana de resultado no pide pantalla completa a una ventana con dueño en macOS: se abre maximizada; en Windows sigue a pantalla completa (prueba de la elección del modo)
  - Una pelea cerrada muestra «Ver resultado» en Resultado, que abre la ventana con Exportar PDF, CSV y Excel (prueba)
  - Las pruebas actuales de resultado siguen verdes sin tocarse
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** prueba de que en macOS el modo de la ventana de resultado es maximizada y no pantalla completa

## AND-032 · El teléfono pregunta si la pelea sigue y deja salir sin perder tarjetas

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 008 §Salida del teléfono
- **Depends on:** DSK-055, AND-034
- **Paths:** android/app/src/main/java/com/sigebox/juez/net/, android/app/src/main/java/com/sigebox/juez/join/, android/app/src/main/java/com/sigebox/juez/score/, android/app/src/main/java/com/sigebox/juez/wait/, android/app/src/main/java/com/sigebox/juez/ui/, android/app/src/main/res/layout/, android/app/src/main/res/values/, android/app/src/test/java/com/sigebox/juez/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Tras 10 min sin mensajes de la central, en Esperando, Puntuar sin round abierto, Round enviado o Siguiente pelea, aparece «¿La pelea sigue?» con «Seguir esperando» y «Salir de la pelea» (prueba con reloj falso)
  - Con un round abierto no aparece (prueba)
  - Cualquier mensaje de la central reinicia la cuenta (prueba)
  - Salir sin tarjetas pendientes desconecta, borra la sesión y vuelve a Unirme (prueba)
  - Salir con tarjetas sin ACK dice cuántas, no las borra y las reenvía si el juez vuelve a unirse a esa pelea (prueba)
  - Capturas claro y oscuro revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba con reloj falso de que a los 10 min sin mensajes aparece la pregunta

## DSK-054 · La central se llama Box Central

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 008 §Nombre
- **Depends on:** DSK-053
- **Paths:** central/src/main/java/com/sigebox/central/ui/, central/src/main/java/com/sigebox/central/export/, central/src/main/java/com/sigebox/central/App.java, central/src/main/resources/, central/build.gradle.kts, central/src/test/java/com/sigebox/central/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Marca de la barra, título de la ventana y encabezados de PDF, CSV y Excel dicen «Box Central» (prueba)
  - El instalador se llama «Box Central» (`jpackage --name`)
  - No cambian paquetes, el esquema `sigebox://`, ni la carpeta de datos (`%APPDATA%\SIGEBOX`, `~/.sigebox`) (prueba de la ruta)
- **Verify:** `central/gradlew -p central build`
- **Next step:** prueba de que la marca de la barra dice Box Central

## AND-033 · La app del juez se llama Box Juez

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 008 §Nombre
- **Depends on:** AND-032
- **Paths:** android/app/src/main/res/values/, android/app/src/main/java/com/sigebox/juez/ui/, android/app/src/test/java/com/sigebox/juez/
- **Freeze-Allowed:** no
- **Acceptance:**
  - El nombre de la app, la marca de la barra, los términos y los textos dicen «Box Juez» o «Box Central» donde nombran a la central (prueba)
  - La marca cabe junto a «Juez N», el chip y el «?» a 390 dp (prueba)
  - No cambian paquetes, el esquema `sigebox://` ni las `SharedPreferences`
  - Capturas claro y oscuro revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de que app_name es Box Juez

## DOC-002 · Docs con el nombre Box Central / Box Juez

- **Type:** docs
- **Priority:** P2
- **Estimate:** 0.25 d
- **Rubric / Spec:** spec 008 §Nombre
- **Depends on:** DSK-054, AND-033
- **Paths:** docs/runbook.md, docs/DESIGN.md, README.md, IDEA.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Runbook, DESIGN, README e IDEA nombran Box Central y Box Juez; IDEA §0 registra el cambio con la decisión de cris
- **Verify:** `grep -q "Box Central" docs/runbook.md`
- **Next step:** reemplazar los nombres en el runbook

## DSK-055 · Un juez desconectado puede volver a su lugar con un código nuevo

- **Type:** bug
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 008 §Volver al lugar
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/server/, central/src/main/java/com/sigebox/central/ui/setup/, central/src/main/java/com/sigebox/central/service/, central/src/main/java/com/sigebox/central/db/, central/src/test/java/com/sigebox/central/server/, central/src/test/java/com/sigebox/central/ui/setup/, central/src/test/java/com/sigebox/central/service/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Un lugar aprobado y desconectado muestra «Nuevo código» con código y QR en Jueces; el código anterior deja de servir (prueba)
  - El mismo teléfono con ese código recibe CODE_INFO y al JOIN vuelve aprobado a su lugar sin pedir aprobación (prueba)
  - Otro teléfono con ese código queda en espera; «Cambiar teléfono» muestra las dos huellas, al aprobar reemplaza la llave, lo registra en la bitácora y el teléfono anterior ya no entra con HELLO (prueba)
  - Un código viejo de un lugar registrado sigue respondiendo CODE_UNKNOWN (prueba)
  - Revisión de security-reviewer (cambia quién puede tomar un lugar)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.central.ui.setup.*'`
- **Next step:** prueba de JudgeHub: lugar aprobado y desconectado + código nuevo → CODE_INFO para el mismo dispositivo

## AND-034 · Un código equivocado no borra el lugar guardado del teléfono

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 008 §Volver al lugar
- **Depends on:** None
- **Paths:** android/app/src/main/java/com/sigebox/juez/net/, android/app/src/main/java/com/sigebox/juez/data/, android/app/src/main/java/com/sigebox/juez/join/, android/app/src/test/java/com/sigebox/juez/net/, android/app/src/test/java/com/sigebox/juez/join/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Unirse con código no borra el lugar guardado hasta recibir CODE_INFO (prueba)
  - Con CODE_UNKNOWN el teléfono conserva el lugar anterior y su Outbox, y Unirme dice que el código no sirve (prueba)
  - Con CODE_INFO de la misma pelea y lugar, las tarjetas sin ACK se reenvían tras el JOIN (prueba)
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.net.*' --tests 'com.sigebox.juez.join.*'`
- **Next step:** prueba de JudgeConnection: join con código + CODE_UNKNOWN deja el SessionStore como estaba

## AND-035 · El puntaje a medio poner sobrevive a un cierre forzado

- **Type:** bug
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** spec 009
- **Depends on:** None
- **Paths:** android/app/src/main/java/com/sigebox/juez/data/, android/app/src/main/java/com/sigebox/juez/score/, android/app/src/main/java/com/sigebox/juez/late/, android/app/src/test/java/com/sigebox/juez/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Tocar − o + guarda el puntaje en Room antes de mostrarlo; tras recrear la pantalla y el ViewModel con la misma base, el round abierto muestra el mismo puntaje (prueba)
  - Tras el ACK de ese round, o con el round cerrado, el borrador no se restaura (prueba)
  - Una esquina sin tocar sigue en «—» (prueba)
  - Migración de Room sin perder sesión ni Outbox (prueba de migración)
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de ScoreViewModel: puntaje 9–10 sin enviar, recrear con la misma base → 9–10

## AND-036 · Vibración y TalkBack dicen si la central recibió la tarjeta

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 009
- **Depends on:** AND-035
- **Paths:** android/app/src/main/java/com/sigebox/juez/score/, android/app/src/main/java/com/sigebox/juez/late/, android/app/src/main/java/com/sigebox/juez/ui/, android/app/src/main/res/values/, android/app/src/test/java/com/sigebox/juez/
- **Freeze-Allowed:** no
- **Acceptance:**
  - ACK correcto: CONFIRM en API 30+ y VIRTUAL_KEY en API 26–29, y anuncio «Round N enviado» (prueba con sdk 29 y 34)
  - ACK con error: REJECT y anuncio del error (prueba)
  - Al perder la conexión se anuncia «Sin conexión» una sola vez (prueba)
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de ScoreActivity: ACK ok en sdk 34 → háptico CONFIRM y anuncio

## AND-037 · Código de 6 dígitos agrupado que se consulta solo

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 009
- **Depends on:** None
- **Paths:** android/app/src/main/java/com/sigebox/juez/join/, android/app/src/main/res/layout/, android/app/src/main/res/values/, android/app/src/test/java/com/sigebox/juez/join/, android/app/src/test/java/com/sigebox/juez/shots/
- **Freeze-Allowed:** no
- **Acceptance:**
  - El campo muestra «123 456» y entrega 123456 (prueba)
  - Pegar «123-456» o «123 456» deja 123456 (prueba)
  - Con nombre escrito, el sexto dígito consulta sin pulsar Unirme; sin nombre, pide el nombre (prueba)
  - Capturas claro y oscuro revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de JoinActivity: escribir 123456 → texto visible «123 456»

## AND-038 · Mantén para enviar en lugar de la hoja ¿Enviar este round?

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** spec 009
- **Depends on:** AND-036
- **Paths:** android/app/src/main/java/com/sigebox/juez/score/, android/app/src/main/java/com/sigebox/juez/late/, android/app/src/main/java/com/sigebox/juez/ui/, android/app/src/main/res/layout/, android/app/src/main/res/values/, android/app/src/main/res/drawable/, android/app/src/test/java/com/sigebox/juez/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Enviar muestra el resumen grande de la tarjeta y «Mantén para enviar»: mantener 0,8 s envía, soltar antes no envía (prueba con reloj de animación)
  - Acción de accesibilidad «Enviar round» envía sin mantener (prueba)
  - Con animaciones apagadas el anillo no se anima y el tiempo se respeta (prueba)
  - Las pruebas que fijan la hoja de confirmación solo cambian con uak allow de cris
  - Capturas claro y oscuro revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de ScoreActivity: soltar a los 0,4 s no envía

## AND-039 · − y + sin rebote y con estado presionado visible

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 009
- **Depends on:** AND-038
- **Paths:** android/app/src/main/java/com/sigebox/juez/ui/, android/app/src/main/res/values/, android/app/src/main/res/color/, android/app/src/main/res/drawable/, android/app/src/test/java/com/sigebox/juez/
- **Freeze-Allowed:** no
- **Acceptance:**
  - − y + usan el esquema estándar, sin OvershootInterpolator (prueba)
  - El estado presionado cambia el fondo con contraste ≥ 3:1 frente al reposo (prueba)
  - Capturas claro y oscuro revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba de CornerCard: el interpolador de presión no es Overshoot

## DSN-007 · DESIGN.md recoge las reglas de la investigación móvil

- **Type:** docs
- **Priority:** P2
- **Estimate:** 0.25 d
- **Rubric / Spec:** spec 009
- **Depends on:** None
- **Paths:** docs/DESIGN.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - DESIGN.md: movimiento estándar en controles de calificación, números críticos ≥ 7:1, hápticos según el ACK, texto hasta 200 %, anuncios de TalkBack, con enlace a spec 009
- **Verify:** `bash tools/smoke.sh`
- **Next step:** sección nueva en DESIGN.md §3

## AND-040 · Cada round cerrado sin tarjeta se puede enviar tarde, también el último

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** spec 002 (envío tardío), principio 1 de PROJECT.md
- **Depends on:** None
- **Paths:** android/app/src/main/java/com/sigebox/juez/score/, android/app/src/main/java/com/sigebox/juez/late/, android/app/src/main/java/com/sigebox/juez/finalcard/, android/app/src/test/java/com/sigebox/juez/score/, android/app/src/test/java/com/sigebox/juez/late/, android/app/src/test/java/com/sigebox/juez/finalcard/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reproducción (prueba manual de cris, 2026-11-30): la central cierra el round 1 sin tarjeta del juez, abre y cierra el round 2 (el último). La central pide las dos tardías antes de «Cerrar pelea», pero el teléfono solo deja enviar el round 1; al intentar el 2 dice «round no abierto» (ROUND_NOT_OPEN o el bloqueo local de la pantalla)
  - Con dos rounds cerrados sin tarjeta, el juez califica los dos en tardío, uno tras otro, sin perder ninguno aunque el segundo cierre llegue con la pantalla de tardío del primero abierta (prueba)
  - El cierre del último round (la pelea queda TERMINADA) no salta a la tarjeta final ni descarta el tardío pendiente: la tarjeta final se firma después de enviar los tardíos (prueba)
  - Cada tardío llega a la central como TARDIA con ACK; nunca ROUND_NOT_OPEN para un round cerrado sin tarjeta del juez (prueba con la conexión falsa o judge-sim)
  - Si la causa resulta estar en la central (JudgeHub.onSubmitRound), mensaje de contrato a zoe antes de tocar central/
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba que reproduce: ScoreViewModel recibe RoundClosed(1, mustSubmit), RoundOpened(2), RoundClosed(2, mustSubmit) y FightEnded, con la tardía del 1 abierta; deben quedar pedidas las dos. Sospechas a revisar: el único `lateRequest` de ScoreViewModel se sobrescribe; LateScoreActivity es `singleTop` y un segundo intent caería en la instancia del round 1 (sin onNewIntent); AutoFinalCard marca `ended` al cerrar el último round y la pantalla puede irse a la tarjeta final antes del tardío del 2

## DSK-056 · Ctrl+Enter solo abre el round; cerrar pide otro gesto

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** reports/Diseño escritorio Box Central.md E-01
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/rounds/, central/src/test/java/com/sigebox/central/ui/rounds/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Ctrl+Enter abre el round siguiente (o lleva al tablero) y nunca cierra un round (prueba)
  - Cerrar el round usa un atajo distinto o mantener pulsado; con todas las tarjetas sigue sin diálogo (prueba)
  - Tras una acción por atajo, el mismo atajo se ignora ~1 s: dos Ctrl+Enter seguidos o la tecla mantenida (repetición del sistema) no encadenan dos acciones (prueba)
  - El botón o su tooltip muestra el atajo: «Abrir round 4 · Ctrl+Enter» (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*'`
- **Next step:** prueba: Ctrl+Enter dos veces con el round 2 abierto y todas las tarjetas → el round 2 sigue abierto

## DSK-057 · «Cerrar pelea» confirma qué se sella, sin mostrar el ganador

- **Type:** feature
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** reports/Diseño escritorio Box Central.md E-02
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/result/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Pulsar «Cerrar pelea» abre un diálogo con pelea, esquinas, tarjetas finales firmadas y descuentos vigentes, y la frase «Después no se puede cambiar»; no muestra ganador ni decisión (prueba)
  - Botones «Cerrar pelea N» y «Seguir revisando»; ninguno es predeterminado y el foco inicial está en «Seguir revisando» (prueba)
  - «Seguir revisando» no cierra nada; «Cerrar pelea N» cierra y abre el resultado como hoy (prueba)
  - Captura del diálogo revisada por design-critic
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** prueba: pulsar #cerrar-pelea → aparece el diálogo y la pelea sigue sin cerrar

## DSK-058 · Diálogos con verbos concretos en vez de Aceptar/Cancelar

- **Type:** feature
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** reports/Diseño escritorio Box Central.md E-03
- **Depends on:** DSK-056
- **Paths:** central/src/main/java/com/sigebox/central/ui/rounds/, central/src/main/java/com/sigebox/central/ui/termination/, central/src/test/java/com/sigebox/central/ui/rounds/, central/src/test/java/com/sigebox/central/ui/termination/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Ningún diálogo de En vivo, Terminación ni Descuentos usa ButtonType.OK/CANCEL: dicen lo que pasa («Cerrar round 3 sin el juez 2» / «Esperar»; «Terminar pelea» / «Volver»; «Aplicar −1 a Roja en el round 2» / «No aplicar») (prueba)
  - El foco inicial de cada uno está en la opción segura (prueba)
  - La palabra escrita (AVANZAR, TERMINAR) sigue solo donde ya estaba
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*' --tests 'com.sigebox.central.ui.termination.*'`
- **Next step:** buscar ButtonType.OK y ButtonType.CANCEL en ui/rounds y ui/termination y escribir la prueba del primero

## DSK-059 · El estado de cada teléfono dice desde cuándo es cierto

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** reports/Diseño escritorio Box Central.md E-04
- **Depends on:** DSK-058
- **Paths:** central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/java/com/sigebox/central/ui/rounds/, central/src/main/java/com/sigebox/central/ui/setup/, central/src/main/java/com/sigebox/central/ui/theme/SideNav.java, central/src/test/java/com/sigebox/central/server/, central/src/test/java/com/sigebox/central/ui/rounds/, central/src/test/java/com/sigebox/central/ui/setup/
- **Freeze-Allowed:** no
- **Acceptance:**
  - JudgeHub guarda la hora del último mensaje de cada sesión (los PING de 5 s cuentan); sin cambio de protocolo (prueba con reloj falso)
  - Tres estados con forma y texto: Conectado (punto lleno), Reconectando… (anillo discontinuo, ~10 s sin tráfico), Sin conexión (anillo); con histéresis, sin parpadeo (prueba)
  - Con el round abierto y un juez caído, aviso fijo bajo el encabezado «Juez 2 sin conexión desde hace 25 s» que no se cierra a mano y se va solo al reconectar (prueba)
  - Junto al estado, «visto hace N s» en En vivo y Jueces (prueba; si hay que recortar, esto pasa a P1 y el aviso fijo se queda)
  - Capturas revisadas por design-critic
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.central.ui.rounds.*' --tests 'com.sigebox.central.ui.setup.*'`
- **Next step:** prueba en JudgeHub: sesión aprobada sin mensajes 11 s con reloj falso → estado RECONECTANDO

## DSK-060 · En vivo cabe en 1280 × 720 sin desplazar las acciones

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** reports/Diseño escritorio Box Central.md E-05, docs/DESIGN.md §7
- **Depends on:** DSK-059, DSK-065
- **Paths:** central/src/main/java/com/sigebox/central/ui/rounds/, central/src/main/java/com/sigebox/central/ui/theme/, docs/DESIGN.md, central/src/test/java/com/sigebox/central/ui/rounds/, central/src/test/java/com/sigebox/central/ui/theme/, docs/runbook.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con la ventana a 1280 × 720 (y a 1280 × 680 por la barra de tareas), la barra de acciones de En vivo (abrir/cerrar, −1 roja, −1 azul, Terminar) se ve entera sin desplazar (prueba)
  - Las tarjetas de juez pasan a filas compactas antes de que aparezca una barra de desplazamiento (prueba)
  - El elemento con foco nunca queda tapado por la barra fija (WCAG 2.2 2.4.11)
  - DESIGN.md §7 actualiza el mínimo; capturas a 1280 × 720 revisadas por design-critic
  - Medición en la laptop del evento a 100, 125 y 150 % (la hace un humano; la cifra del informe es un cálculo sin verificar)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*' --tests 'com.sigebox.central.ui.theme.*'`
- **Next step:** prueba: escena de En vivo a 1280 × 720 → los botones de acción quedan dentro del viewport

## QA-005 · CI corre central y android antes de cada merge

- **Type:** ops
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** reports/Mejoras flujo de desarrollo.md R1, principio 5 de PROJECT.md
- **Depends on:** None
- **Paths:** .github/workflows/ci.yml
- **Freeze-Allowed:** no
- **Acceptance:**
  - Job central en ubuntu-latest con `xvfb-run central/gradlew -p central build` (las pruebas abren JavaFX) y otro en windows-latest; se prueba en el PR si Windows abre JavaFX sin ajustes extra (sin verificar)
  - Job android en ubuntu-latest con `android/gradlew -p android :app:assembleDebug :app:testDebugUnitTest` (Robolectric, sin emulador)
  - Filtro por rutas: cada job corre cuando cambia su build o core/
  - Los reportes de prueba se suben como artifacts, como hoy con core
  - Un humano revisa el workflow y marca los checks como requeridos en la protección de main (principio 5)
- **Verify:** el PR muestra los jobs central y android en verde
- **Next step:** copiar el job core de ci.yml como base del job android

## QA-006 · Escenario judge-sim: tardío de dos rounds, el último incluido

- **Type:** test
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** reports/Mejoras flujo de desarrollo.md R2, AND-040
- **Depends on:** None
- **Paths:** central/src/test/java/com/sigebox/central/it/, demo_data/, docs/specs/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Script de judge-sim y prueba en central/.../it/ contra la central real: un juez no califica el round 1 ni el último; la central los cierra; el juez envía los dos tardíos; los dos llegan como TARDIA con ACK, la tarjeta final se acepta después y «Cerrar pelea» queda habilitada (prueba)
  - Tabla «escenario → script → prueba» en docs/specs/ con este primer renglón, para que cada bug de flujo encontrado a mano traiga su escenario
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.it.*'`
- **Next step:** copiar demo_data/pelea_referencia.json y quitar las tarjetas del juez 1 en los rounds 1 y 3

## QA-007 · La JVM de cada build se fija desde el repo

- **Type:** ops
- **Priority:** P0
- **Estimate:** 3 h
- **Rubric / Spec:** reports/Mejoras flujo de desarrollo.md R3
- **Depends on:** None
- **Paths:** core/gradle/, android/gradle/, central/gradle/, core/settings.gradle.kts, android/settings.gradle.kts
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cada build tiene `gradle/gradle-daemon-jvm.properties` generado con `gradlew updateDaemonJvm` (17 para core, la de AGP para android, 25 para central), con prioridad sobre JAVA_HOME
  - Los builds que descargan el JDK tienen el plugin foojay en settings.gradle.kts, como central
  - `bash tools/smoke.sh` pasa en una terminal sin JAVA_HOME; queda documentado que el wrapper aún necesita algún java en el PATH
  - Mensaje de contrato a impact:core antes de empujar el cambio de core (ADR 0001/0003)
- **Verify:** `bash tools/smoke.sh`
- **Next step:** `core/gradlew -p core updateDaemonJvm --jvm-version=17` y revisar el archivo generado

## DSK-061 · El tooltip del atajo no se recrea en cada refresco del tablero

- **Type:** bug
- **Priority:** P1
- **Estimate:** 2 h
- **Rubric / Spec:** seguimiento de DSK-056 (nota del revisor en #175)
- **Depends on:** DSK-056
- **Paths:** central/src/main/java/com/sigebox/central/ui/rounds/, central/src/test/java/com/sigebox/central/ui/rounds/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reproducción: `RoundsScreen.shortcut()` crea un `Tooltip` nuevo en cada refresco de 500 ms; con el cursor encima del botón el tooltip puede parpadear o no llegar a mostrarse
  - Mientras el texto del botón y su atajo no cambian, el botón conserva la misma instancia de `Tooltip` entre refrescos (prueba)
  - Cuando el botón cambia de «Abrir round N» a «Cerrar round N», el tooltip dice el atajo nuevo (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*'`
- **Next step:** prueba: dos refrescos seguidos con el round abierto → `getTooltip()` devuelve la misma instancia

## DSK-062 · La confirmación de «Cerrar pelea» sigue DESIGN §5.10: fondo, aire y frase irreversible

- **Type:** feature
- **Priority:** P1
- **Estimate:** 3 h
- **Rubric / Spec:** seguimiento de DSK-057 (P2 de design-critic en #178), docs/DESIGN.md §5.10
- **Depends on:** DSK-057
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/, central/src/test/java/com/sigebox/central/ui/result/
- **Freeze-Allowed:** no
- **Acceptance:**
  - El contenido de la confirmación usa el fondo `surface_2` en los dos temas (prueba)
  - Los botones quedan a 24 px del texto, no a 12 (prueba)
  - Firmadas y descuentos pasan a texto de apoyo; «Después no se puede cambiar» es el único renglón de cuerpo además de las esquinas (prueba)
  - `CierreScreenshots` captura el diálogo en una ventana mostrada, con el anillo de foco visible en «Seguir revisando», y añade la captura sin número ni descuentos
  - Capturas nuevas revisadas por design-critic
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** prueba: el contenido de `confirmacion(...)` tiene el fondo `surface_2` y 24 px sobre los botones

## QA-008 · El smoke corre central en macOS sin JDK 25 registrado

- **Type:** ops
- **Priority:** P1
- **Estimate:** 1 h
- **Rubric / Spec:** seguimiento de QA-007 (deuda anotada en #176)
- **Depends on:** QA-007
- **Paths:** tools/smoke.sh
- **Freeze-Allowed:** no
- **Acceptance:**
  - `tools/smoke.sh` corre central siempre que exista `central/gradlew`: ya no depende de `/usr/libexec/java_home -v 25`, porque `central/gradle/gradle-daemon-jvm.properties` y foojay resuelven el JDK
  - En un Mac cuyo único JDK no está registrado en `java_home`, `bash tools/smoke.sh` imprime `== central` y termina en `SMOKE_PRODUCT_OK`
  - El comentario de cabecera del script dice cuándo corre cada build
- **Verify:** `bash tools/smoke.sh`
- **Next step:** quitar la condición `java_home -v 25` y correr el smoke con JAVA_HOME en el JBR de Android Studio

## QA-009 · El recorrido de pantallas no falla por la huella aleatoria del juez

- **Type:** bug
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** lección 15 (zoe-1, DSK-044); bloquea QA-008
- **Depends on:** None
- **Paths:** central/src/test/java/com/sigebox/central/ui/ScreensTourTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reproducción: `ScreensTourTest.noUppercaseCodeIsVisible` falla al azar cuando la huella corta del juez del recorrido trae un grupo de cuatro letras (p. ej. «lugares copiados: 1=BBCE 2BB8» en la Bitácora): el patrón de códigos lo toma por un código en mayúsculas
  - La huella corta del juez del recorrido se admite igual que ya se admiten los ids de la pelea y del evento; el patrón y la aserción de la prueba no cambian
  - Una prueba fija el caso sin azar: un texto con una huella de cuatro letras admitida no cuenta como código, y el mismo texto sin admitirla sí (prueba)
  - `central/gradlew -p central test --tests com.sigebox.central.ui.ScreensTourTest` pasa 10 veces seguidas
- **Verify:** `central/gradlew -p central test --tests com.sigebox.central.ui.ScreensTourTest`
- **Next step:** prueba: `check` con «1=BBCE 2BB8» y la huella admitida no agrega nada a `codes`

## DSK-063 · El anillo de foco de los botones secundarios es dorado

- **Type:** bug
- **Priority:** P1
- **Estimate:** 2 h
- **Rubric / Spec:** docs/DESIGN.md (foco: anillo de 2 px en `accent`); P2 de design-critic en #185
- **Depends on:** None
- **Paths:** central/src/main/resources/com/sigebox/central/app.css, central/src/test/java/com/sigebox/central/ui/theme/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reproducción: un botón secundario enfocado muestra el anillo con `field_border` (gris) porque `.button.secondary` le gana a `.button:focused` en `app.css`
  - Con foco, los botones primario y secundario muestran el anillo de 2 px en `accent`, separado 2 px, en los dos temas (prueba que aplica el CSS y lee el color del borde)
  - Sin foco, el borde del secundario no cambia
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*'`
- **Next step:** prueba: botón secundario enfocado en una escena con el tema → el borde es `accent`

## DSK-064 · «? Cómo reconectar» rediseñado en la central: botón y guía por pasos

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/DESIGN.md §5.8; pedido de cris (2026-11-30): el botón y su contenido se ven mal (el botón, muro de texto, estilo descuidado)
- **Depends on:** DSK-063
- **Paths:** docs/DESIGN.md, docs/design/guia-conexion.md, central/src/main/java/com/sigebox/central/ui/help/, central/src/main/resources/com/sigebox/central/ui/help/, central/src/main/resources/com/sigebox/central/app.css, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/main/java/com/sigebox/central/ui/setup/SetupScreen.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/help/, central/src/test/java/com/sigebox/central/ui/rounds/, central/src/test/java/com/sigebox/central/ui/setup/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Antes de tocar código, una propuesta de diseño (botón + guía) con sus capturas «antes» en claro y oscuro; `docs/DESIGN.md` §5.8 y `docs/design/guia-conexion.md` quedan actualizados con el diseño elegido, con los tokens y la tipografía existentes (sin colores ni fuentes nuevas)
  - El botón «? Cómo reconectar» se lee como una acción de ayuda junto a «Sin conexión» en Jueces y En vivo: ícono y texto alineados, 36 px de alto, foco visible, y no compite con el botón principal de la pantalla (prueba)
  - La guía deja de ser un muro de texto: un título, el estado actual arriba (IP de la central y estado de conexión), y pasos numerados con un título corto de una línea y una explicación de dos líneas como máximo cada uno; primero lo que hace el operador de la central (prueba: cada paso tiene título y cuerpo, y ningún cuerpo pasa de 160 caracteres)
  - La guía no pierde información: todos los pasos de la guía actual siguen presentes (prueba contra `docs/design/guia-conexion.md`)
  - Se opera con teclado y se cierra con Esc; cabe en 1100 × 700 sin desplazamiento horizontal (prueba)
  - La tarjeta de un juez desconectado dice «Sin conexión» una sola vez en En vivo y en Jueces (prueba)
  - El panel muestra arriba la dirección para los jueces y cuántos jueces están conectados (prueba)
  - Capturas «después» del botón y del panel, en claro y oscuro, revisadas por design-critic
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.help.*'`
- **Next step:** capturar el botón y el panel actuales en los dos temas y escribir la propuesta en §5.8

## AND-041 · «? Cómo reconectar» rediseñado en el teléfono del juez: botón y guía por pasos

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/DESIGN.md §5.8 (tras DSK-064); pedido de cris (2026-11-30)
- **Depends on:** DSK-064
- **Paths:** android/app/src/main/java/com/sigebox/juez/help/, android/app/src/main/java/com/sigebox/juez/ui/TopBar.java, android/app/src/main/java/com/sigebox/juez/ui/ConnectionChip.java, android/app/src/main/java/com/sigebox/juez/score/ScoreActivity.java, android/app/src/main/res/layout/dialog_help.xml, android/app/src/main/res/layout/activity_score.xml, android/app/src/main/res/values/strings_help.xml, android/app/src/main/res/values/styles_help.xml, android/app/src/main/res/drawable/, android/app/src/test/java/com/sigebox/juez/help/, android/app/src/test/java/com/sigebox/juez/ui/, android/app/src/test/java/com/sigebox/juez/score/, android/app/src/test/java/com/sigebox/juez/shots/
- **Freeze-Allowed:** no
- **Acceptance:**
  - El botón de ayuda de la barra y el «? Cómo reconectar» junto a «Sin conexión» siguen §5.8 actualizado por DSK-064: ícono y texto alineados, área táctil ≥ 48 dp, descripción para TalkBack (prueba)
  - El aviso sin conexión de Puntuar lleva el botón «Cómo reconectar» de 48 dp, que abre la hoja (prueba)
  - La hoja de ayuda muestra arriba la IP de la central y el estado, y debajo pasos numerados con título corto y explicación breve; primero lo que hace el juez en su teléfono; el texto es la copia de `docs/design/guia-conexion.md` (prueba)
  - Ningún paso se corta con el texto del sistema al 200 % y la hoja se desplaza en pantallas pequeñas (prueba)
  - Capturas de la hoja en claro y oscuro (Robolectric, `shots/`) revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** captura «antes» de la hoja con `shots/` y prueba de la estructura por pasos

## QA-010 · Una aserción que falla dentro de FxTest.onFx hace fallar la prueba

- **Type:** bug
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** hallazgo de DSK-064 (#194): `FxTest.onFx` solo atrapa `Exception`
- **Depends on:** DSK-064
- **Paths:** central/src/test/java/com/sigebox/central/ui/theme/FxTest.java, central/src/test/java/com/sigebox/central/ui/theme/FxTestTest.java, central/src/test/java/com/sigebox/central/ui/theme/ComponentsTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reproducción: `FxTest.onFx(() -> { assertTrue(false); return null; })` termina sin error: el `AssertionError` (un `Error`, no una `Exception`) se pierde en el hilo de JavaFX y la prueba pasa
  - Un `AssertionError` o cualquier otro `Error` lanzado dentro de `onFx` se relanza en el hilo de la prueba (prueba)
  - Las excepciones siguen relanzándose como hoy y el valor devuelto no cambia (prueba)
  - Con el arreglo, la suite completa de central pasa. Hoy lo único que destapa es `ComponentsTest.theBarCarriesTheLogoAndTheHelpButton`, que busca la etiqueta «SIGEBOX» en la barra aunque la marca es «Box Central» desde DOC-002: esa aserción se corrige al nombre actual (cambio de prueba autorizado por cris)
- **Verify:** `central/gradlew -p central test`
- **Next step:** prueba: `onFx` con una aserción falsa dentro debe lanzar `AssertionError`

## DSN-008 · DESIGN.md describe el aviso sin conexión del teléfono tal como quedó

- **Type:** docs
- **Priority:** P2
- **Estimate:** 1 h
- **Rubric / Spec:** P2 de design-critic en AND-041 (#197); pedido de cris
- **Depends on:** AND-041
- **Paths:** docs/DESIGN.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - §5.8 dice la excepción del teléfono: a 390 dp «Cómo reconectar» va en la misma fila que el aviso, sin ícono, 48 dp; con letra ≥ 1,3 o ancho < 360 dp baja a su propia línea con ícono
  - §5.10 describe la franja real del aviso sin conexión de Puntuar: `arena_2`, bajo las esquinas, anillo + texto + botón «Cómo reconectar» (ya no «? Cómo reconectar» ni `surface_2` arriba)
  - Ninguna otra sección cambia
- **Verify:** `bash tools/smoke.sh`
- **Next step:** leer `activity_score.xml` y `ScoreActivity.renderMessage` en main y reescribir las dos viñetas

## DSK-065 · En vivo de la app trae la tarjeta Descuentos

- **Type:** bug
- **Priority:** P0
- **Estimate:** 2 h
- **Rubric / Spec:** ADR 0005 · docs/runbook.md §Descuentos · docs/DESIGN.md §7.3; pedido de zoe (2026-12-01): en la app no hay cómo quitar un punto a una esquina
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/test/java/com/sigebox/central/ui/rounds/, docs/runbook.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reproducción: en la app, En vivo no tiene «−1 roja» ni «−1 azul». `App` registra `RoundsScreen` sin `DescuentoService` (ninguna versión de `App.java` lo ha creado), así que la tarjeta Descuentos de DSK-031 solo se arma en las pruebas
  - La pantalla En vivo que registra `App` trae la tarjeta Descuentos junto con «Terminar pelea» y el estado de cada teléfono (prueba sobre el mismo método que usa la app)
  - En esa pantalla, con la pelea en curso «−1 roja» y «−1 azul» están encendidos; sin pelea activa, apagados (prueba)
  - Con «Terminar pelea» y el estado de los teléfonos presentes, «−1 roja» pide el round, guarda el descuento de esa esquina y lo lista (prueba)
  - El runbook dice dónde está la tarjeta y los pasos en el orden real: pulsar «−1 roja» o «−1 azul», elegir el round y aplicar
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*'`
- **Next step:** prueba: la pantalla En vivo que registra `App` contiene `#descuento-roja` y `#descuento-azul`

## DSK-066 · Un intruso en la red no puede bloquear el lugar de un juez

- **Type:** bug
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** prueba de estrés del 2026-12-01 (cris); PROJECT.md principio 1; revisión de seguridad de DSK-033
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/server/SeatTokens.java, central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/test/java/com/sigebox/central/server/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reproducción: con la invitación del lugar 1 emitida, 5 `JOIN` firmados con tokens inventados (cada uno en su conexión, con su propia llave) borran la invitación (`SeatTokens.java:146`); el juez legítimo recibe `TOKEN_INVALID` con su token y `CODE_UNKNOWN` con su código. Con 10 intrusos pasa en ~25 ms (lo mismo con el código de vuelta, `SeatTokens.java:113`)
  - Con 10 intrusos atacando el lugar 1 durante 30 s, el juez legítimo entra con su token y con su código en menos de 2 s desde su primer intento (prueba)
  - La fuerza bruta sigue sin servir: en 30 s de ataque desde 10 conexiones ningún token ni código inventado se acepta, y el número de intentos que la central llega a comprobar está acotado (prueba que lo cuenta)
  - Los fallos se anotan en la bitácora a lo más una vez por minuto por lugar, como hoy los bloqueos por código
  - STRIDE breve (suplantación, denegación de servicio) en la descripción del PR, y revisión del `security-reviewer`
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*'`
- **Next step:** prueba: 5 JOIN con tokens inventados al lugar 1 y luego el JOIN legítimo → JOIN_APPROVED o JOIN_PENDING

## DSK-067 · Las búsquedas de código inventadas no hacen rechazar códigos válidos

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** prueba de estrés del 2026-12-01 (cris)
- **Depends on:** DSK-066
- **Paths:** central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/test/java/com/sigebox/central/server/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reproducción: el cupo global de 5 búsquedas por segundo (`JudgeHub.java:106`, `onCodeLookup`) se gasta con `CODE_LOOKUP` de códigos inventados y la central responde `CODE_UNKNOWN` a un código válido (19 de 20 búsquedas legítimas en ~1 s con 10 intrusos)
  - Con 10 conexiones mandando códigos inventados sin parar, un `CODE_LOOKUP` con un código válido recibe `CODE_INFO` en el primer intento (prueba)
  - Adivinar un código de 6 dígitos sigue siendo inviable: las búsquedas que se comprueban de verdad por segundo en toda la central siguen acotadas, y una conexión que falla `MAX_UNKNOWN_CODES` veces se sigue cerrando (prueba)
  - Revisión del `security-reviewer`
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*'`
- **Next step:** prueba: 10 conexiones con códigos inventados y un CODE_LOOKUP válido → CODE_INFO

## DSK-068 · Los PDF llevan hoja membretada: el logo de fondo, desvanecido

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** pedido de cris (2026-12-01): «como las hojas membretadas»; logo `docs/design/logo/guantes-colgando.svg`
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/export/, central/src/test/java/com/sigebox/central/export/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cada página de todo PDF que exporta la central lleva el logo de Box Central centrado detrás del contenido, grande (≈ 60 % del ancho útil) y desvanecido (opacidad ≤ 10 %), sin tapar ni bajar el contraste del texto (prueba que lee el PDF: la marca de agua está en todas las páginas y por debajo del texto)
  - Encabezado de membrete en cada página: logo pequeño y «Box Central» arriba, y una línea fina; pie con número de página y fecha de emisión
  - El texto del PDF sigue siendo seleccionable y las cifras no cambian (las pruebas existentes de exportación pasan)
  - Capturas de una página del PDF (convertida a imagen) revisadas por design-critic
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba: el PDF de la pelea de referencia tiene la imagen del logo con transparencia en cada página

## DSK-069 · Reporte del evento: todas las peleas en un PDF, CSV y Excel

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** pedido de cris (2026-12-01): al final de todas las peleas, un archivo para ver e imprimir el registro de todos los resultados; mismos formatos que la pelea individual
- **Depends on:** DSK-068
- **Paths:** central/src/main/java/com/sigebox/central/export/, central/src/test/java/com/sigebox/central/export/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `ExportService` arma el reporte de un evento en PDF, CSV y Excel a partir de las hojas (`ResultSheet`) de sus peleas cerradas, en el orden de la cartelera; ningún número se calcula fuera de `core` (prueba)
  - PDF membretado (DSK-068): primero un resumen con todas las peleas (orden, esquinas, ganador, decisión o terminación, descuentos), y después el detalle de cada pelea igual que su PDF individual (prueba)
  - Las peleas saltadas aparecen como «Saltada» sin resultado; una pelea sin cerrar no entra y el reporte lo dice (prueba)
  - CSV y Excel con los mismos datos que el PDF: una hoja de resumen y una por pelea en Excel; en CSV, el resumen y luego cada pelea (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba: un evento de 3 peleas (2 cerradas y 1 saltada) da un PDF con resumen de 3 filas y 2 detalles

## DSK-070 · El reporte del evento es la exportación principal; la de cada pelea queda discreta

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** pedido de cris (2026-12-01): «mantener ambos»; DESIGN §7.4
- **Depends on:** DSK-069
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/, central/src/main/java/com/sigebox/central/ui/funcion/, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/result/, central/src/test/java/com/sigebox/central/ui/funcion/, docs/DESIGN.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - La ventana de resultado de una pelea ya no tiene «Exportar PDF» como botón principal: las exportaciones de la pelea quedan en un solo botón secundario «Exportar esta pelea» (PDF, CSV, Excel) (prueba)
  - Cuando todas las peleas del evento están cerradas o saltadas, Resultado y Evento muestran «Reporte del evento» como acción principal, con PDF, CSV y Excel (prueba)
  - Antes de eso, «Reporte del evento» se ve deshabilitado con su motivo («Faltan 2 peleas por cerrar») (prueba)
  - El reporte se puede volver a generar después, desde Evento (prueba)
  - `docs/DESIGN.md` §7.4 describe el cambio; capturas revisadas por design-critic
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*' --tests 'com.sigebox.central.ui.funcion.*'`
- **Next step:** prueba: con la última pelea cerrada, Resultado muestra «Reporte del evento» como botón principal

## CORE-009 · Mensajes de desempate en el protocolo v1

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/010-desempate/spec.md, ADR 0006
- **Depends on:** None
- **Paths:** core/src/main/java/com/sigebox/core/protocol/, core/schemas/, demo_data/mensajes/, core/src/test/java/com/sigebox/core/protocol/
- **Reads:** docs/adr/0006-desempate.md, core/schemas/README.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - ADR 0006 aceptado por cris el 2026-12-14 (spec 010 §Decisiones de cris)
  - `TIEBREAK_REQUEST` y `SUBMIT_TIEBREAK` con schema, record y fixture juntos (core/schemas/README.md); `ProtocolSchemaTest` los cubre y `Messages.decode` rechaza `winner` distinto de ROJA/AZUL (prueba)
  - `STATE` acepta el campo opcional `tiebreakPending`; un `STATE` viejo sin él se sigue decodificando (prueba)
  - `DeviceProof.tiebreakText` canónico; una elección con firma de otra llave no verifica (prueba)
  - Mensaje de contrato a impact:CORE-009 antes de empujar
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba: `Messages.decode` del fixture `SUBMIT_TIEBREAK` da el record con winner ROJA

## CORE-010 · El ganador sale de las elecciones de desempate de los jueces

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/010-desempate/spec.md §Resultado y acta, ADR 0006
- **Depends on:** CORE-009
- **Paths:** core/src/main/java/com/sigebox/core/scoring/, core/src/main/java/com/sigebox/core/model/, core/src/test/java/com/sigebox/core/scoring/
- **Reads:** core/src/main/java/com/sigebox/core/protocol/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `ResultCalculator` dice que la pelea requiere desempate solo cuando la suma de los totales de todos los jueces (con descuentos) es igual para Roja y Azul; el empate de un solo juez no basta (prueba con casos calculados a mano)
  - Con desempate requerido y mayoría de elecciones, gana esa esquina en `Desempate.Veredicto` (prueba; `TipoDecision` no cambia, ver ADR 0006)
  - Con elecciones divididas a la mitad (2 o 4 jueces), gana la esquina que decide la central (`esquinaCentral`), marcado `porCentral`; sin esa decisión el resultado no queda listo (prueba)
  - Una elección capturada por el supervisor cuenta igual y queda marcada `CAPTURADA` (prueba)
  - Sin desempate requerido, las elecciones no cambian nada y los casos de referencia existentes dan lo mismo (prueba)
  - Mensaje de contrato a impact:CORE-010 antes de empujar
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba: la pelea de referencia empatada con elecciones 2 Roja / 1 Azul da ROJA por desempate

## DSK-071 · La central pide el desempate y guarda las elecciones antes del ACK

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/010-desempate/spec.md, ADR 0006
- **Depends on:** CORE-010
- **Paths:** central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/java/com/sigebox/central/db/, central/src/main/java/com/sigebox/central/service/ResultService.java, central/src/test/java/com/sigebox/central/server/, central/src/test/java/com/sigebox/central/db/, central/src/test/java/com/sigebox/central/service/, central/src/main/resources/db/V4__desempate.sql, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/main/java/com/sigebox/central/ui/result/ResultStepScreen.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/main/java/com/sigebox/central/ui/result/ResultStepScreen.java, central/src/test/java/com/sigebox/central/it/EventoTest.java, central/src/test/java/com/sigebox/central/ui/JudgeSimRig.java, central/src/test/java/com/sigebox/central/ui/LabelsTest.java, central/src/test/java/com/sigebox/central/it/EventoTest.java, central/src/test/java/com/sigebox/central/ui/JudgeSimRig.java, central/src/test/java/com/sigebox/central/ui/FuncionUiFlowTest.java, central/src/test/java/com/sigebox/central/ui/ScreensTourTest.java
- **Reads:** core/src/main/java/com/sigebox/core/protocol/, central/src/main/java/com/sigebox/central/db/ProcessedMessages.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - La suite completa de central pasa: etiquetas de los eventos nuevos en `ui/Labels`; `ResultStepScreen` no se rompe con el estado de desempate (después de DSK-070); `EventoTest` y `JudgeSimRig` usan tarjetas cuya suma no empata (autorizado por cris con `uak allow --tests`)
  - `ResultService.pedirDesempate(f)` solo con la pelea terminada, todas las tarjetas finales y la suma total empatada según `core`; manda `TIEBREAK_REQUEST` a los jueces aprobados y lo registra en la bitácora (prueba)
  - `SUBMIT_TIEBREAK` se guarda en la tabla `desempate` (migración solo de expansión) antes del `ACK`; un reenvío con el mismo `id` recibe el mismo `ACK`; `seat` y `fightId` salen de la sesión, no del mensaje; firma inválida se rechaza (prueba)
  - Un juez que vuelve con `HELLO` recibe `STATE` con `tiebreakPending` mientras no haya elegido (prueba)
  - `ResultService` pasa las elecciones a `core` (`Desempate.resolver`) y `canClose` es falso mientras el veredicto no esté `listo`; una elección repetida o de un juez que no es de la pelea se rechaza sin romper la central (`resolver` lanza `IllegalArgumentException`) (prueba)
  - `ResultService.capturarDesempate(f, juez, esquina)` guarda la elección de un juez que no contesta como `CAPTURADA`, con bitácora (prueba)
  - `ResultService.decidirDesempate(f, esquina)` solo con elecciones divididas a la mitad; la central decide y queda en la bitácora (prueba)
  - `RecoveryService` restaura las elecciones tras un cierre forzado (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.central.db.*' --tests 'com.sigebox.central.service.*'`
- **Next step:** prueba en JudgeHub: SUBMIT_TIEBREAK firmado de un juez aprobado → ACK ok y fila en desempate

## DSK-072 · Resultado avisa el empate y pide el desempate con un clic

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/010-desempate/spec.md §Aviso en la central
- **Depends on:** DSK-071
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/, central/src/test/java/com/sigebox/central/ui/result/
- **Reads:** central/src/main/java/com/sigebox/central/service/ResultService.java, central/src/main/java/com/sigebox/central/ui/rounds/Confirmacion.java, docs/DESIGN.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con la pelea terminada en `EMPATE`, Resultado muestra un aviso fijo «Empate: los jueces deben elegir ganador» con el botón «Pedir desempate a los jueces» y sin «Cerrar pelea» (prueba)
  - El clic pide confirmación con `Confirmacion.of` («Pedir desempate» / «Volver») y llama a `pedirDesempate` (prueba)
  - Mientras faltan elecciones muestra «2 de 3 jueces eligieron», nunca qué eligió cada uno; con mayoría aparece «Cerrar pelea» (prueba)
  - Junto a cada juez que no ha elegido, «Capturar su elección» (Roja/Azul con confirmación) para el teléfono perdido (prueba)
  - Con elecciones divididas a la mitad, «La central decide»: Roja o Azul con `Confirmacion.of`, y el acta lo dirá (prueba)
  - Capturas claro y oscuro del aviso y del progreso revisadas por design-critic
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** prueba: hoja con resultado EMPATE → existe el botón «Pedir desempate a los jueces» y no «Cerrar pelea»

## DSK-073 · El acta y el reporte del evento muestran el desempate

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/010-desempate/spec.md §Resultado y acta
- **Depends on:** DSK-071
- **Paths:** central/src/main/java/com/sigebox/central/export/, central/src/test/java/com/sigebox/central/export/, central/src/main/java/com/sigebox/central/service/ResultService.java, central/src/test/java/com/sigebox/central/service/
- **Reads:** core/src/main/java/com/sigebox/core/scoring/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con desempate, el PDF dice «Gana Roja por desempate (2–1)» y lista la elección de cada juez; CSV y Excel traen las mismas filas (prueba)
  - El reporte del evento (DSK-069) muestra «Desempate» en la columna de decisión (prueba)
  - El acta marca la elección capturada por el supervisor y, si hubo empate de elecciones, «Desempate decidido por la central» (prueba)
  - Sin desempate el acta no cambia: las pruebas de exportación existentes pasan
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba: hoja con desempate (`Veredicto` requerido y listo) → el PDF contiene «por desempate» y una fila por juez

## AND-042 · El juez elige ganador cuando la pelea queda empatada

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/010-desempate/spec.md §En el teléfono del juez
- **Depends on:** CORE-009
- **Paths:** android/app/src/main/java/com/sigebox/juez/tiebreak/, android/app/src/main/java/com/sigebox/juez/score/ScoreActivity.java, android/app/src/main/java/com/sigebox/juez/score/ScoreViewModel.java, android/app/src/main/AndroidManifest.xml, android/app/src/main/res/layout/, android/app/src/main/res/values/, android/app/src/test/java/com/sigebox/juez/tiebreak/, android/app/src/test/java/com/sigebox/juez/shots/
- **Reads:** android/app/src/main/java/com/sigebox/juez/late/, android/app/src/main/java/com/sigebox/juez/net/JudgeConnection.java, android/app/src/main/java/com/sigebox/juez/data/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Al llegar `TIEBREAK_REQUEST` (o un `STATE` con `tiebreakPending`), el teléfono vibra y abre la pantalla de desempate aunque haya otra encima (lección de AND-040: escuchar también en segundo plano) (prueba)
  - Primero dice por qué se le pregunta; después «Gana Roja» y «Gana Azul», sin puntos; se confirma manteniendo para enviar y no se puede salir sin elegir (prueba)
  - La elección va firmada a la Outbox y se reenvía hasta el `ACK`; tras un cierre forzado la pantalla vuelve si aún no hay `ACK` (prueba)
  - Va en una sola tarea porque es una pantalla de punta a punta (recibir, avisar, elegir, enviar): partirla dejaría una pantalla sin datos o datos sin pantalla
  - TalkBack lee el motivo y las dos opciones; capturas claro, oscuro y texto al 200 % revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba: ScoreViewModel recibe TIEBREAK_REQUEST con la tardía abierta → pide la pantalla de desempate

## QA-011 · Escenario judge-sim: pelea empatada que se resuelve por desempate

- **Type:** test
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/010-desempate/spec.md, docs/specs/escenarios.md
- **Depends on:** DSK-071
- **Paths:** central/judge-sim/, central/src/test/java/com/sigebox/central/it/, demo_data/escenarios/, docs/specs/escenarios.md
- **Reads:** core/src/main/java/com/sigebox/core/protocol/
- **Freeze-Allowed:** no
- **Acceptance:**
  - judge-sim contesta `TIEBREAK_REQUEST` con la elección del guion (`desempate` por juez) firmada
  - Prueba contra la central real: pelea empatada, la mesa pide desempate, 2 jueces eligen Roja y 1 Azul, gana Roja por desempate y la pelea se cierra; un juez desconectado elige al volver (prueba)
  - Fila nueva en `docs/specs/escenarios.md`
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.it.*'`
- **Next step:** guion: copiar demo_data/escenarios/tardio_ultimo_round.json con tarjetas que sumen empate

## QA-012 · El job gates guarda en caché las dependencias de Gradle

- **Type:** ops
- **Priority:** P1
- **Estimate:** 1 h
- **Rubric / Spec:** PR 208, PR 197 y PR 188: el job `gates` falló por `429 Too Many Requests` de Maven Central al bajar dependencias (gson, Robolectric)
- **Depends on:** None
- **Paths:** .github/workflows/uak.yml
- **Reads:** .github/workflows/ci.yml
- **Freeze-Allowed:** no
- **Acceptance:**
  - Reproducción: `uak.yml` no tiene `gradle/actions/setup-gradle`, así que cada corrida de `gates` baja todas las dependencias de core, android y central desde Maven Central, y con varias corridas a la vez Maven responde 429 y el job falla sin que el cambio tenga la culpa
  - `gates` usa `gradle/actions/setup-gradle@v4` después de configurar Java, igual que `ci.yml`, y en la segunda corrida restaura la caché (el log dice «Cache hit»)
  - El smoke del producto sigue corriendo lo mismo: core, android y central con xvfb (QA-008)
  - Un humano revisa y mezcla el cambio del workflow (principio 5)
- **Verify:** dos corridas seguidas del job `gates` en el PR, la segunda con «Cache hit» en el paso de setup-gradle
- **Next step:** copiar de ci.yml el paso `uses: gradle/actions/setup-gradle@v4` y ponerlo tras «Java 21» en el job gates de uak.yml

## CORE-011 · El concentrado se normaliza y se agrupa en divisiones para cualquier número de inscritos

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §A, ADR 0007
- **Depends on:** —
- **Paths:** core/src/main/java/com/sigebox/core/torneo/Concentrado.java, core/src/main/java/com/sigebox/core/torneo/FilaConcentrado.java, core/src/main/java/com/sigebox/core/torneo/ClaveDivision.java, core/src/main/java/com/sigebox/core/torneo/Observacion.java, core/src/main/java/com/sigebox/core/torneo/package-info.java, core/src/test/java/com/sigebox/core/torneo/ConcentradoTest.java
- **Reads:** core/src/main/java/com/sigebox/core/model/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `Concentrado.normalizar` quita espacios duros (NBSP), espacios dobles y espacios al inicio o al final, y pasa a mayúsculas sin perder acentos ni Ñ (prueba con datos inventados; ningún nombre real del concentrado de cris en el repo)
  - Une las variantes de una categoría («SUB 15 (2012-2013)», « SUB 15 (2012 - 2013)») en una sola, y convierte los pesos completos («MAS 80 KG», «mas 81 kg», «mas de 90 kg») en «+80», «+81», «+90»; un peso numérico queda igual (prueba)
  - Una fila sin nombre, rama, categoría o peso sale con `Observacion.INCOMPLETA` y no entra en ninguna división; un nombre repetido en el evento sale con `Observacion.REPETIDA`; una rama que no es Femenil ni Varonil o un peso que no es número ni «+N» sale con `Observacion.NO_RECONOCIDA` (prueba)
  - `Concentrado.agrupar` da una `ClaveDivision(rama, categoria, peso)` por combinación, con sus inscritos en el orden del archivo; funciona con 0, 1 y 5 000 filas y con divisiones de un solo inscrito (prueba); 500 filas se agrupan en ≤ 2 s (prueba)
  - Las divisiones salen ordenadas por rama, categoría y peso, con el peso como número (48 antes de 100; «+90» al final) (prueba)
  - Es una sola tarea porque las cinco clases son la misma unidad (fila, observación, clave y el agrupador con su `package-info`) y ninguna se usa sin las otras
  - Mensaje de contrato a impact:CORE-011 antes de empujar
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba: tres filas con NBSP y variantes de categoría dan una sola `ClaveDivision`

## CORE-012 · La llave de N peleadores tiene sus descansos donde los pone GRAFICA BOX, para cualquier N

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §B, ADR 0007
- **Depends on:** —
- **Paths:** core/src/main/java/com/sigebox/core/torneo/Llave.java, core/src/main/java/com/sigebox/core/torneo/Ronda.java, core/src/test/java/com/sigebox/core/torneo/LlaveTest.java, core/src/test/resources/torneo/grafica-box-lugares.json
- **Reads:** docs/specs/011-torneos/plan.md, .uak/bin/lib/messages.sh
- **Freeze-Allowed:** no
- **Acceptance:**
  - `Llave.para(n)` da tamaño = la potencia de 2 que sigue (o N si ya lo es), descansos = tamaño − N y los cruces de la primera ronda por lugar del sorteo (prueba para N = 1, 2, 3, 5, 6, 7, 8, 9, 16, 17, 23, 31, 33, 64, 100, 128)
  - Un fixture `grafica-box-lugares.json` (solo números de lugar, sin nombres) trae los cruces y descansos de la primera ronda de cada hoja de `GRAFICA BOX 2.2` (2 a 25, 32 y 64), sacados con cuidado de cada plantilla, incluido el lugar 1. `Llave.para(n)` coincide con todas; si una hoja contradice la regla general, la prueba lo dice y se avisa a cris (read: `uak msg human`) antes de elegir (prueba)
  - Con N = 1 no hay combates y el único lugar es campeón; con N = 2 hay un solo combate, la final (prueba)
  - `Ronda.nombre` cuenta desde la final: Final, Semifinal, Cuartos, Octavos, Dieciseisavos, «Ronda de 64», «Ronda de 128» (prueba)
  - Los descansos de la mitad de arriba y de la de abajo difieren a lo más en uno, y nunca hay dos descansos en el mismo combate (prueba de propiedad para N de 1 a 128)
  - Mensaje de contrato a impact:CORE-012 antes de empujar
- **Verify:** `core/gradlew -p core build`
- **Next step:** sacar de `GRAFICA BOX 2.2.xlsm` (cris lo tiene) los lugares de cada hoja al fixture y escribir la prueba de N = 6 (descansos en 3 y 6)

## CORE-013 · El sorteo acomoda al azar con una semilla que lo reproduce, y se puede mover a mano

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §C, ADR 0007
- **Depends on:** CORE-012
- **Paths:** core/src/main/java/com/sigebox/core/torneo/Sorteo.java, core/src/main/java/com/sigebox/core/torneo/Acomodo.java, core/src/test/java/com/sigebox/core/torneo/SorteoTest.java
- **Reads:** core/src/main/java/com/sigebox/core/torneo/Llave.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `Sorteo.sortear(inscritos, semilla)` pone a cada inscrito en un lugar de `Llave.para(n)` sin repetir ni dejar huecos; misma lista y misma semilla dan el mismo `Acomodo` (prueba)
  - Semillas distintas dan acomodos distintos; en 10 000 sorteos de 8 inscritos cada inscrito cae en cada lugar con frecuencia de 1/8 ± 2 % (prueba)
  - No separa por club: dos del mismo club pueden quedar en el mismo combate (prueba)
  - `Sorteo.intercambiar(acomodo, a, b)` cambia dos lugares y deja el resto igual; un lugar fuera de la llave lanza `IllegalArgumentException` (prueba)
  - Un sorteo de 128 inscritos tarda ≤ 100 ms (prueba)
  - Mensaje de contrato a impact:CORE-013 antes de empujar
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba: 5 inscritos con semilla 42 dos veces dan el mismo `Acomodo`

## CORE-014 · El avance de la llave sale de los resultados: descansos, WO, DWO y campeón

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §D, ADR 0007
- **Depends on:** CORE-013
- **Paths:** core/src/main/java/com/sigebox/core/torneo/Avance.java, core/src/main/java/com/sigebox/core/torneo/ResultadoCombate.java, core/src/main/java/com/sigebox/core/torneo/Metodo.java, core/src/test/java/com/sigebox/core/torneo/AvanceTest.java, core/src/test/java/com/sigebox/core/torneo/ResultadoCombateTest.java
- **Reads:** core/src/main/java/com/sigebox/core/model/, core/src/main/java/com/sigebox/core/scoring/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `ResultadoCombate(ganador ROJA|AZUL|NINGUNO, metodo, round, votos, origen SISTEMA|PAPEL)` valida: WP exige votación (5:0 … 3:2, 2:1, 1:0) y ganador; RSC y KO exigen round; DWO exige ganador NINGUNO; WO, DSQ y ABD exigen ganador (prueba)
  - `ResultadoCombate.desde(Resultado, Terminacion)` traduce una pelea en vivo: por tarjetas → WP con la votación de `core`; KO/KOT → KO; MEDICO/DECISION_TECNICA → RSC con su round; DESCALIFICACION → DSQ; ABANDONO → ABD; el desempate (ADR 0006) da el ganador del veredicto (prueba)
  - `Avance.calcular(llave, acomodo, resultados)` pasa al ganador a la ronda siguiente; un descanso avanza solo; con DWO no avanza nadie y el rival que espera gana por WO; dos lugares vacíos dan un combate sin ganador y la regla sigue hacia arriba (prueba con llaves de 3, 5, 8 y 23)
  - Da el campeón de la final, los perdedores de semifinal (para un tercer lugar futuro) y qué combates están listos para pelearse (prueba)
  - Un resultado para un combate que aún no tiene sus dos esquinas lanza `IllegalArgumentException`; calcular dos veces con lo mismo da lo mismo (prueba)
  - Mensaje de contrato a impact:CORE-014 antes de empujar
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba: llave de 5 (un combate preliminar) con WP en el preliminar y DWO en una semifinal da la final con un WO

## CORE-015 · Las sesiones se proponen por ronda en todo el evento, con número de pelea corrido

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §E, ADR 0007
- **Depends on:** CORE-014, CORE-011
- **Paths:** core/src/main/java/com/sigebox/core/torneo/Sesiones.java, core/src/test/java/com/sigebox/core/torneo/SesionesTest.java
- **Reads:** core/src/main/java/com/sigebox/core/torneo/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `Sesiones.proponer(divisiones)` pone en la sesión k los combates de la ronda k de todas las divisiones, ordenados por rama, categoría y peso, con número de pelea corrido en todo el evento (prueba con 3 divisiones de 3, 8 y 23)
  - Un combate cuyo rival viene de un descanso entra en la sesión de su ronda; un combate sin sus dos esquinas no entra todavía; los descansos no son combates (prueba)
  - Los cambios a mano (sesión u orden fijados) se respetan y los números se recorren alrededor de ellos (prueba)
  - Mensaje de contrato a impact:CORE-015 antes de empujar
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba: dos divisiones de 4 dan sesión 1 con 4 combates numerados 1–4 y sesión 2 con las 2 finales

## DSK-074 · La central guarda torneos: migración V5 y repositorios

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/plan.md §Data and migrations, ADR 0007
- **Depends on:** —
- **Paths:** central/src/main/resources/db/V5__torneos.sql, central/src/main/java/com/sigebox/central/db/Database.java, central/src/main/java/com/sigebox/central/db/ConcentradoRepository.java, central/src/main/java/com/sigebox/central/db/PeleadorRepository.java, central/src/main/java/com/sigebox/central/db/DivisionRepository.java, central/src/main/java/com/sigebox/central/db/LlaveRepository.java, central/src/main/java/com/sigebox/central/db/CombateRepository.java, central/src/main/java/com/sigebox/central/db/ResultadoPapelRepository.java, central/src/test/java/com/sigebox/central/db/TorneoRepositoriesTest.java
- **Reads:** central/src/main/resources/db/, central/src/main/java/com/sigebox/central/db/FuncionRepository.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `V5__torneos.sql` solo agrega las tablas del plan (`concentrado_fila`, `peleador`, `division`, `llave`, `llave_lugar`, `sorteo_log`, `combate`, `resultado_papel`); una base con V1–V4 y datos de una cartelera plana migra sin perder nada (prueba)
  - Un repositorio por tabla guarda y lee cada fila; `combate.fight_id` apunta a `fight`; un resultado de papel se anula con motivo y nunca se borra (prueba)
  - Después de cerrar y abrir la base, todo se lee igual (prueba)
  - Es una sola tarea porque la migración y sus seis repositorios (uno por tabla, como pide CLAUDE.md) solo se prueban juntos contra la misma base
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.db.*'`
- **Next step:** prueba: abrir una base V4 con una función y migrarla a V5 conserva la función y sus peleas

## DSK-075 · La central lee el concentrado .xlsx y crea las divisiones después de la revisión

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §A, ADR 0007 (dependencia aprobada por cris el 2026-12-18)
- **Depends on:** CORE-011, DSK-074
- **Paths:** central/build.gradle.kts, central/src/main/java/com/sigebox/central/service/ConcentradoImport.java, central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/test/java/com/sigebox/central/service/ConcentradoImportTest.java, central/src/test/java/com/sigebox/central/service/TorneoServiceTest.java, central/src/test/java/com/sigebox/central/ui/LabelsTest.java
- **Reads:** core/src/main/java/com/sigebox/core/torneo/, central/src/main/java/com/sigebox/central/db/, .uak/bin/uak-coordination
- **Freeze-Allowed:** no
- **Acceptance:**
  - `org.dhatim:fastexcel-reader` pasa de `testImplementation` a `implementation`, con una decisión registrada (read: `uak decision`) que cita la aprobación de cris (prueba: el build compila con la clase en el código principal)
  - `ConcentradoImport` lee las cinco columnas por encabezado, sin importar el orden, las mayúsculas, los acentos ni los espacios, de un `.xlsx` generado en la prueba con datos inventados; un archivo de más de 5 MB, de más de 5 000 filas o que no es `.xlsx` se rechaza sin cambiar nada (prueba)
  - `TorneoService.revisar(evento, filas)` guarda las filas con sus observaciones de `core`; `confirmar(evento)` crea divisiones e inscritos solo con las filas OK; las apartadas siguen visibles (prueba)
  - Volver a subir un concentrado reemplaza el anterior solo si ninguna división está bloqueada; si alguna lo está, se rechaza (prueba)
  - Agregar, editar, mover de división y dar de baja un inscrito, y crear, renombrar o unir divisiones, a mano; cada cambio queda en `funcion_log` con su etiqueta en `ui/Labels` (prueba)
  - Ningún nombre del concentrado se imprime en la consola (prueba sobre el log)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.ui.LabelsTest'`
- **Next step:** prueba: un `.xlsx` de 6 filas inventadas (una sin peso) da 2 divisiones y 1 fila apartada

## DSN-009 · DESIGN.md trae las recetas de Concentrado, Divisiones, Llave, Sorteo y Sesiones

- **Type:** docs
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §A–§F
- **Depends on:** —
- **Paths:** docs/DESIGN.md
- **Reads:** docs/specs/006-rediseno-v5/, central/src/main/java/com/sigebox/central/ui/theme/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Una receta por pantalla nueva (Concentrado con revisión, Divisiones, Llave, Sesiones, diálogo de resultado de papel) con los tokens existentes: jerarquía, estados vacío, con error y bloqueado, y la acción principal de cada una
  - La gráfica de la llave: esquinas roja y azul, descanso, ganador explícito (nombre en negrita, método y decisión), campeón, y cómo se ve una llave bloqueada
  - La animación del sorteo: duración ≤ 4 s para 32, orden (nombres al lugar, luego los cruces), botón «Saltar» y el comportamiento con movimiento reducido (sin animación)
  - Ninguna sección existente cambia de sentido
- **Verify:** `bash tools/smoke.sh`
- **Next step:** leer §5 de DESIGN.md y escribir la receta de Llave primero

## DSK-076 · Pantallas Concentrado y Divisiones: subir, revisar, corregir y generar

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §A, docs/DESIGN.md (receta de DSN-009)
- **Depends on:** DSK-075, DSN-009
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/ConcentradoScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/TorneoQuery.java, central/src/main/java/com/sigebox/central/ui/inicio/Nav.java, central/src/main/java/com/sigebox/central/ui/Screens.java, central/src/test/java/com/sigebox/central/ui/torneo/ConcentradoScreenTest.java, central/src/test/java/com/sigebox/central/ui/torneo/DivisionesScreenTest.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/torneo/TorneoScreenshots.java
- **Reads:** central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/main/java/com/sigebox/central/ui/theme/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Dentro de un evento hay una entrada «Torneo». Sin concentrado, invita a subirlo; con concentrado, muestra las divisiones (prueba TestFX)
  - La revisión lista las filas con sus observaciones (incompleta, repetida, no reconocida), deja corregir una fila en su lugar o descartarla, y «Generar divisiones» solo crea con las filas OK (prueba)
  - Divisiones muestra cada división con rama, categoría, peso, número de inscritos y estado (sin sortear, sorteada, bloqueada, en curso, con campeón); una división de un solo inscrito aparece igual (prueba)
  - Agregar, editar, mover y dar de baja un inscrito, y crear o unir divisiones, desde la pantalla (prueba)
  - Es una sola tarea porque Concentrado y Divisiones son un mismo flujo (generar lleva directo a Divisiones) y la entrada en `Nav`/`Screens` es una línea cada una
  - Capturas en `.uak-shots/DSK-076/` y design-critic SHIP
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba TestFX: un evento sin concentrado muestra «Subir concentrado»

## DSK-077 · La gráfica de cada división se dibuja antes del sorteo, para cualquier N

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §B, docs/DESIGN.md (receta de DSN-009)
- **Depends on:** CORE-012, DSK-076
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveView.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveViewTest.java
- **Reads:** core/src/main/java/com/sigebox/core/torneo/Llave.java, central/src/main/java/com/sigebox/central/ui/theme/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `LlaveView` dibuja con nodos JavaFX las rondas de `Llave.para(n)`, con su nombre, los lugares numerados, los descansos marcados y las líneas a la ronda siguiente (prueba con N = 1, 3, 6, 17 y 33)
  - Antes del sorteo los lugares muestran «Lugar n» y la lista de inscritos sin acomodar; con N = 1, el inscrito aparece como campeón (prueba)
  - Una llave de 64 cabe con desplazamiento y zoom sin cortar nombres (prueba de que ningún texto queda truncado)
  - Capturas en `.uak-shots/DSK-077/` (N = 3, 6, 23) y design-critic SHIP
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: `LlaveView` de N = 6 tiene 3 rondas y 2 descansos marcados

## DSK-078 · Sorteo, bloqueo y movimientos a mano en la central, con bitácora

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §C, ADR 0007
- **Depends on:** CORE-013, DSK-075
- **Paths:** central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/test/java/com/sigebox/central/service/TorneoSorteoTest.java, central/src/test/java/com/sigebox/central/ui/LabelsTest.java
- **Reads:** core/src/main/java/com/sigebox/core/torneo/, central/src/main/java/com/sigebox/central/db/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `TorneoService.sortear(division)` usa `core` con una semilla nueva, guarda el acomodo, la semilla y el número de sorteo en `sorteo_log`, y deja una entrada `SORTEO` en la bitácora; se puede repetir mientras no esté bloqueada (prueba)
  - `bloquear(division)` impide sortear de nuevo; crear la pelea del primer combate de la división también bloquea (lo llama DSK-080) (prueba)
  - `mover(division, a, b, motivo)` intercambia dos lugares con la llave bloqueada, solo si ningún combate afectado tiene resultado; sin motivo se rechaza; queda `LUGAR_MOVIDO` en la bitácora (prueba)
  - `desbloquear(division, motivo)` solo sin resultados en la división, con bitácora (prueba)
  - Reproducir: el acomodo guardado es igual a `Sorteo.sortear` con la semilla guardada (prueba)
  - `RecoveryService` no se rompe con divisiones sorteadas tras un cierre forzado (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.ui.LabelsTest'`
- **Next step:** prueba: sortear dos veces guarda dos filas en `sorteo_log` con semillas distintas; tras `bloquear`, sortear lanza

## DSK-079 · El sorteo se ve: animación, volver a sortear y botón Bloquear sorteo

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §C, docs/DESIGN.md (receta de DSN-009)
- **Depends on:** DSK-077, DSK-078
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveView.java, central/src/main/java/com/sigebox/central/ui/torneo/SorteoAnimacion.java, central/src/main/java/com/sigebox/central/ui/torneo/MoverLugarDialog.java, central/src/test/java/com/sigebox/central/ui/torneo/SorteoAnimacionTest.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveScreenTest.java
- **Reads:** central/src/main/java/com/sigebox/central/ui/theme/Motion.java, central/src/main/java/com/sigebox/central/service/TorneoService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - «Sortear» anima: cada nombre viaja de la lista a su lugar y los cruces se forman uno por uno; dura ≤ 4 s para 32 y tiene «Saltar»; con movimiento reducido el acomodo aparece sin animación (prueba)
  - Con la llave sin bloquear, «Volver a sortear» repite; con la llave bloqueada, no hay botón de sortear y se ve el candado con hora y motivo (prueba)
  - «Bloquear sorteo» pide confirmación (DESIGN §5.10) y llama a `TorneoService.bloquear` (prueba)
  - «Mover» con la llave bloqueada abre `MoverLugarDialog` (dos lugares y motivo obligatorio) y llama a `TorneoService.mover`; el rechazo por resultado existente se explica en pantalla (prueba)
  - Capturas en `.uak-shots/DSK-079/` (antes, durante y después del sorteo, bloqueada) y design-critic SHIP
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: con movimiento reducido, `SorteoAnimacion` termina en 0 ms con todos los nombres en su lugar

## DSK-080 · Un combate se pelea en vivo o se captura desde papel, y la llave avanza

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §D, ADR 0007
- **Depends on:** CORE-014, DSK-078
- **Paths:** central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/service/ResultService.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/test/java/com/sigebox/central/service/CombateServiceTest.java, central/src/test/java/com/sigebox/central/ui/LabelsTest.java
- **Reads:** core/src/main/java/com/sigebox/core/torneo/, central/src/main/java/com/sigebox/central/service/FightService.java, central/src/main/java/com/sigebox/central/db/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `CombateService.pelearEnVivo(combate)` crea una pelea de SIGEBOX con los nombres de las esquinas y la configuración del evento, la liga en `combate.fight_id` y bloquea el sorteo de la división (prueba)
  - Al cerrarse esa pelea, su resultado (`ResultadoCombate.desde`) alimenta la llave, y el ganador aparece en su lugar de la ronda siguiente (prueba)
  - `capturarPapel(combate, resultado)` guarda ganador, método, round, votación y, si se quiere, totales y árbitros, marcado `PAPEL`, con bitácora; un resultado que `core` no acepta (WP sin votación, DWO con ganador) se rechaza (prueba)
  - WO y DWO avanzan según `core`: con DWO el rival de la ronda siguiente gana por WO y la bitácora lo dice (prueba)
  - `anular(combate, motivo)` anula sin borrar y rehace el avance; se rechaza si el ganador ya tiene un resultado posterior (prueba)
  - Los combates en vivo y de papel conviven en la misma división (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.ui.LabelsTest'`
- **Next step:** prueba: capturar WP 3:2 Roja en papel pone a la Roja en la ronda siguiente

## DSK-081 · El ganador de cada combate se ve explícito, y el resultado de papel se captura en un diálogo

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §D, docs/DESIGN.md (receta de DSN-009)
- **Depends on:** DSK-079, DSK-080
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/ResultadoPapelDialog.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveView.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/test/java/com/sigebox/central/ui/torneo/ResultadoPapelDialogTest.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveViewTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/CombateService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - En la llave, cada combate con resultado muestra al ganador en negrita con su esquina, el método y la decisión (5:0, RSC R3, WO, DWO); el campeón se marca al final (prueba)
  - Un combate listo ofrece «Pelear en vivo» y «Capturar resultado de papel» (prueba)
  - `ResultadoPapelDialog` pide ganador, método y lo que el método exija (round, votación); los totales y los árbitros son opcionales; no deja guardar un resultado incompleto (prueba)
  - «Anular resultado» pide motivo (prueba)
  - Capturas en `.uak-shots/DSK-081/` y design-critic SHIP
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: el diálogo con método WP no habilita Guardar sin votación

## DSK-082 · Sesiones: la ronda de todo el evento en orden, reacomodable a mano

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §E
- **Depends on:** CORE-015, DSK-080
- **Paths:** central/src/main/java/com/sigebox/central/service/SesionService.java, central/src/main/java/com/sigebox/central/ui/torneo/SesionesScreen.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/test/java/com/sigebox/central/service/SesionServiceTest.java, central/src/test/java/com/sigebox/central/ui/torneo/SesionesScreenTest.java, central/src/test/java/com/sigebox/central/ui/LabelsTest.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/inicio/Nav.java
- **Reads:** core/src/main/java/com/sigebox/core/torneo/Sesiones.java, central/src/main/java/com/sigebox/central/service/CombateService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `SesionService` guarda la propuesta de `core` (sesión, orden, número de pelea) y la actualiza cuando aparecen combates nuevos, sin tocar los fijados a mano (prueba)
  - Mover un combate a otra sesión o cambiar su orden lo fija a mano y queda en la bitácora (prueba)
  - `SesionesScreen` muestra cada sesión con sus combates en orden: número, división, Roja, Azul, estado y ganador explícito; desde ahí se pelea en vivo o se captura papel (prueba)
  - Capturas en `.uak-shots/DSK-082/` y design-critic SHIP
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.ui.torneo.*' --tests 'com.sigebox.central.ui.LabelsTest'`
- **Next step:** prueba: dos divisiones de 4 dan una sesión 1 de 4 combates; mover el 3 al lugar 1 lo deja fijado

## DSK-083 · Reporte de una sesión, compacto, en PDF y Excel

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §F.1 (referencia: «Resultados sesión 5», sin copiar su formato)
- **Depends on:** DSK-082
- **Paths:** central/src/main/java/com/sigebox/central/export/ReporteSesion.java, central/src/main/java/com/sigebox/central/ui/torneo/SesionesScreen.java, central/src/test/java/com/sigebox/central/export/ReporteSesionTest.java, central/src/test/java/com/sigebox/central/ui/torneo/SesionesScreenTest.java
- **Reads:** central/src/main/java/com/sigebox/central/export/HojaMembretada.java, central/src/main/java/com/sigebox/central/export/ExportService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - El PDF, con hoja membretada, trae encabezado (evento, sesión, fecha y hora) y una fila por combate: orden, pelea, división, Roja (nombre y club), Azul (nombre y club), ganador, método y decisión; los totales de los jueces caben en una línea corta o se omiten (prueba)
  - Una sesión de 16 combates como la de referencia (8 WO/DWO, 7 WP, 1 RSC; datos inventados) cabe en ≤ 2 hojas carta (prueba)
  - Leyenda de siglas (WP, RSC, KO, WO, DWO, DSQ, ABD, Rn) y marca «papel» en los resultados capturados (prueba)
  - El Excel trae los mismos datos en una hoja con encabezados (prueba)
  - Botón «Descargar sesión (PDF / Excel)» en Sesiones (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba: una sesión de 16 combates inventados da un PDF de ≤ 2 páginas

## DSK-084 · Exportar la llave, el avance de una división y el avance del evento

- **Type:** feature
- **Priority:** P2
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §F.2–§F.4
- **Depends on:** DSK-081, DSK-083
- **Paths:** central/src/main/java/com/sigebox/central/export/ReporteLlave.java, central/src/main/java/com/sigebox/central/export/ReporteAvance.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/torneo/TorneoQuery.java, central/src/test/java/com/sigebox/central/ui/torneo/DivisionesScreenTest.java, central/src/test/java/com/sigebox/central/export/ReporteLlaveTest.java, central/src/test/java/com/sigebox/central/export/ReporteAvanceTest.java
- **Reads:** central/src/main/java/com/sigebox/central/export/HojaMembretada.java, core/src/main/java/com/sigebox/core/torneo/
- **Freeze-Allowed:** no
- **Acceptance:**
  - La llave de una división, sorteada o no, sale en PDF (una hoja horizontal hasta 32 y dos para 64) y en Excel, con resultados y campeón si los hay (prueba)
  - El avance de una división lista sus combates por ronda con ganador explícito, método y decisión, y el campeón o «en curso» (prueba)
  - El avance del evento lista por división la ronda en la que va y el campeón, con totales de combates jugados, en vivo, en papel, WO y DWO (prueba)
  - Botones de descarga en Divisiones (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba: el avance de un evento de 2 divisiones (una con campeón) da 2 filas con su ronda

## QA-013 · Escenario de extremo a extremo: concentrado inventado → sorteo → resultados mezclados → reporte de sesión

- **Type:** test
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos/plan.md §Rollout
- **Depends on:** DSK-083, DSK-084
- **Paths:** central/src/test/java/com/sigebox/central/it/TorneoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/, central/judge-sim/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Un concentrado `.xlsx` inventado de más de 200 inscritos (generado en la prueba, con filas sucias: NBSP, variantes de categoría, «mas de 90 kg», una fila sin peso) da las divisiones esperadas, incluida una de un solo inscrito (prueba)
  - Se sortean y bloquean todas las divisiones; la sesión 1 se juega con combates en vivo (`judge-sim` contra la central real), en papel, WO y DWO; la llave avanza sola y la sesión 2 se arma (prueba)
  - El reporte de la sesión 1 y el avance del evento cuadran con los resultados jugados (prueba)
  - Tras un cierre forzado a mitad de la sesión, todo se recupera igual (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.it.TorneoTest'`
- **Next step:** prueba: generar el `.xlsx` inventado y comprobar el número de divisiones

## DSK-085 · Mover o desbloquear la llave también se niega si un combate en vivo ya tiene resultado

- **Type:** bug
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §C; revisión de DSK-080 (cris-2): `TorneoService.combatesConResultado` solo mira `resultado_papel`
- **Depends on:** DSK-080
- **Paths:** central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/test/java/com/sigebox/central/service/TorneoMoverEnVivoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/service/ResultService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con un combate peleado en vivo y su pelea cerrada (sin resultado de papel), `TorneoService.mover` que toca uno de sus lugares se rechaza con «el lugar N ya peleó un combate con resultado» (prueba)
  - `TorneoService.desbloquear` se rechaza si algún combate de la división tiene resultado en vivo o de papel (prueba)
  - Un combate en vivo cuya pelea sigue abierta no cuenta como resultado: mover sus lugares se rechaza igual porque el sorteo ya se bloqueó, pero desbloquear se permite solo sin peleas creadas (prueba)
  - Las pruebas existentes de `TorneoSorteoTest` siguen pasando sin tocarlas
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*'`
- **Next step:** prueba: pelearEnVivo + cerrar con KO, luego mover el lugar del ganador → IllegalStateException

## DSK-086 · La llave se abre desde Divisiones

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §B–§C, DESIGN §7.8–§7.9; hueco que dejaron DSK-077 y DSK-079: `LlaveScreen` no se alcanza desde la app
- **Depends on:** DSK-079
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/torneo/DivisionesLlaveTest.java
- **Reads:** central/src/main/java/com/sigebox/central/ui/torneo/, central/src/main/java/com/sigebox/central/service/TorneoService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Desde Divisiones, abrir una división (clic en su fila o ⋯ › «Ver llave») lleva a su Llave; la acción de expandir inscritos sigue disponible (prueba)
  - La Llave tiene «Volver a Divisiones» y conserva el contexto de la división en el encabezado (prueba)
  - `App.java` registra la Llave para que se alcance en la app real (prueba de registro en `Screens`)
  - Capturas de Divisiones → Llave en claro y oscuro, revisadas por design-critic
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: en Divisiones, «Ver llave» de una división muestra la pantalla Llave con su título

## CORE-016 · core/torneo corre en Android 8: sin APIs de Java 9 a 17

- **Type:** bug
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** CLAUDE.md §Constraints (core/src/main corre en API 26)
- **Depends on:** —
- **Paths:** core/src/main/java/com/sigebox/core/torneo/Acomodo.java, core/src/main/java/com/sigebox/core/torneo/Avance.java, core/src/main/java/com/sigebox/core/torneo/Concentrado.java, core/src/main/java/com/sigebox/core/torneo/FilaConcentrado.java, core/src/main/java/com/sigebox/core/torneo/Llave.java, core/src/main/java/com/sigebox/core/torneo/Sorteo.java, core/src/test/java/com/sigebox/core/ApiAndroid26Test.java
- **Reads:** core/src/main/java/com/sigebox/core/
- **Freeze-Allowed:** no
- **Acceptance:**
  - `ApiAndroid26Test` recorre `core/src/main/java` y falla si encuentra `List.of`, `List.copyOf`, `Set.of`, `Set.copyOf`, `Map.of`, `Map.copyOf`, `Map.entry`, `.toList()`, `.isBlank()`, `.strip()`, `.repeat(` o `HexFormat` en código (no en comentarios), nombrando archivo y línea (prueba; hoy falla en torneo/)
  - Acomodo, Avance, Concentrado, FilaConcentrado, Llave y Sorteo usan `Collections.unmodifiableList(new ArrayList<>(…))`, `Collections.emptyList()`, `Collectors.toList()` y `trim()` con el mismo comportamiento: las listas devueltas siguen sin poder modificarse y las pruebas de torneo existentes siguen verdes sin cambiar aserciones (prueba)
  - Sin cambios de API pública ni de resultados: `pelea_referencia.json` y las pruebas de `scoring` siguen verdes
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba: ApiAndroid26Test señala torneo/Acomodo.java:18 (List.copyOf)

## DSK-087 · Sesiones no relee el WO que calcula la llave: un DWO no rompe la vista de sesiones

- **Type:** bug
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §D–§E, ADR 0007 (el avance se calcula, no se guarda); hallado por QA-013 (cris-v6): `IllegalArgumentException: el combate IdCombate[ronda=2, posicion=9] no tiene sus dos esquinas` en `Avance.calcular` (Avance.java:176) ← `SesionService.leer` (SesionService.java:281)
- **Depends on:** DSK-082
- **Paths:** central/src/main/java/com/sigebox/central/service/SesionService.java, central/src/test/java/com/sigebox/central/service/SesionServiceDwoTest.java
- **Reads:** core/src/main/java/com/sigebox/core/torneo/Avance.java, central/src/main/java/com/sigebox/central/service/CombateService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con un DWO en la ronda 1 y el combate hermano ya decidido, `SesionService.sesiones(evento)` no lanza y la ronda 2 muestra el WO que calcula `core` a favor del ganador del hermano (prueba)
  - `SesionService.leer` arma los resultados para `Avance.calcular` solo con los resultados guardados (en vivo cerrados y de papel, como `CombateService.llave` con `resultadoDe`), nunca con los WO que `Avance` sintetiza (prueba)
  - Capturar papel en otro combate del mismo evento después de ese DWO sigue funcionando (prueba)
  - Las pruebas existentes de `SesionServiceTest` siguen pasando sin tocarlas
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*'`
- **Next step:** prueba: división de 4, DWO en (1,1), papel WP en (1,2), luego sesiones(evento) → hoy lanza IllegalArgumentException

## DSK-088 · Las peleas del evento: una sola lista, en orden de sesión y con un solo número

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §A, docs/adr/0008-evento-es-torneo.md §2
- **Depends on:** —
- **Paths:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/test/java/com/sigebox/central/service/PeleasDelEventoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/SesionService.java, central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/service/FuncionService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Un evento inventado de 3 divisiones y 2 sesiones da sus peleas en el orden de las sesiones, con el mismo número que `SesionService`, su división, esquinas, estado (por pelear, por definir, en vivo, resultado en vivo, resultado de papel) y `peleaId` si la tiene (prueba)
  - `siguiente()` da la primera pelea sin resultado, sin pelea en vivo y con sus dos esquinas; `progreso()` da «N de M» (prueba)
  - `numero(peleaId)` da el número del evento de la pelea en vivo de un combate, y vacío si la pelea no es del evento (prueba)
  - Un evento anterior (cartelera a mano, sin divisiones) devuelve su cartelera, con su orden como número (prueba)
  - 300 divisiones y 5 000 inscritos inventados se leen en menos de 50 ms (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*'`
- **Next step:** prueba: evento de 2 divisiones → la pelea 3 es la primera de la división B en la sesión 1

## CORE-017 · Mensaje DIVISION_ENDED: la central avisa al teléfono que su división terminó

- **Type:** feature
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §B–§C, docs/adr/0008-evento-es-torneo.md §3
- **Depends on:** —
- **Paths:** core/schemas/division_ended.schema.json, core/schemas/README.md, core/src/main/java/com/sigebox/core/protocol/DivisionEnded.java, core/src/main/java/com/sigebox/core/protocol/MessageType.java, core/src/main/java/com/sigebox/core/protocol/Messages.java, demo_data/mensajes/DIVISION_ENDED.json, core/src/test/java/com/sigebox/core/protocol/DivisionEndedTest.java, core/src/main/java/com/sigebox/core/protocol/Message.java, core/src/test/java/com/sigebox/core/protocol/ProtocolSchemaTest.java
- **Reads:** core/src/main/java/com/sigebox/core/protocol/EventEnded.java, core/src/main/java/com/sigebox/core/protocol/NextFight.java, core/src/test/java/com/sigebox/core/protocol/ProtocolSchemaTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `DIVISION_ENDED { v, type, id, fightId, division }` con schema, record y fixture; `ProtocolSchemaTest` pasa con el fixture nuevo sin cambiar sus aserciones (prueba)
  - `Messages.decode` es estricto: sin `division`, con `division` vacía o con `v != 1` lanza `ProtocolException`; ida y vuelta igual (prueba)
  - Sin APIs fuera de Android 8 (`ApiAndroid26Test` verde)
  - Antes de empujar: `uak msg impact:CORE-017 --kind contract` (lo consumen DSK-090 y AND-043)
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba: decodificar el fixture DIVISION_ENDED.json da fightId y division

## DSK-090 · La central avisa DIVISION_ENDED a los teléfonos de la pelea que cierra una división

- **Type:** feature
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §B, docs/adr/0008-evento-es-torneo.md §3, docs/adr/0002-mensaje-next-fight.md
- **Depends on:** CORE-017
- **Paths:** central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/test/java/com/sigebox/central/server/JudgeHubDivisionTest.java, central/judge-sim/src/main/java/com/sigebox/judgesim/SimJudge.java, central/judge-sim/src/test/java/com/sigebox/judgesim/SimJudgeDivisionTest.java, central/src/main/java/com/sigebox/central/ui/Labels.java
- **Reads:** core/src/main/java/com/sigebox/core/protocol/DivisionEnded.java, central/src/test/java/com/sigebox/central/server/JudgeHubNextFightTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `divisionTerminada(fightId, division)` manda `DIVISION_ENDED` a cada teléfono aprobado de esa pelea y deja `DIVISION_ENDED_SENT` en `event_log` por teléfono; los de otras peleas no reciben nada (prueba)
  - Un `DIVISION_ENDED` que llega de un teléfono se rechaza y queda en la bitácora, como `NEXT_FIGHT` (prueba)
  - `SimJudge` acepta `DIVISION_ENDED`: entrega lo pendiente, cierra su sesión y lo reporta, sin error (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.judgesim.*'`
- **Next step:** prueba: dos jueces aprobados en la pelea A reciben DIVISION_ENDED con «Femenil · Sub 15 · 50 kg»

## AND-043 · Al terminar su división, el teléfono vuelve a Unirse con su nombre y la IP ya escritos

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §C, docs/adr/0008-evento-es-torneo.md §3
- **Depends on:** CORE-017
- **Paths:** android/app/src/main/java/com/sigebox/juez/wait/, android/app/src/main/java/com/sigebox/juez/join/JoinActivity.java, android/app/src/main/res/values/strings_wait.xml, android/app/src/main/res/values/strings_join.xml, android/app/src/test/java/com/sigebox/juez/wait/FightEndDivisionTest.java, android/app/src/test/java/com/sigebox/juez/join/JoinDivisionTest.java, android/app/src/test/java/com/sigebox/juez/shots/
- **Reads:** android/app/src/main/java/com/sigebox/juez/net/, android/app/src/main/java/com/sigebox/juez/data/, android/app/src/test/java/com/sigebox/juez/wait/FightEndFlowTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con `DIVISION_ENDED` y tarjetas pendientes en la bandeja, el teléfono espera sus `ACK` antes de salir, igual que con `EVENT_ENDED` (prueba)
  - Muestra «Terminó tu división», el nombre de la división y «Únete con el código de tu lugar en la siguiente división.» (prueba)
  - Vuelve a Unirse con Nombre e IP de la central ya escritos y el Código vacío y con el foco (prueba)
  - `EVENT_ENDED` y `NEXT_FIGHT` siguen igual: `FightEndFlowTest` y `NextFightActivityTest` verdes sin tocarlas
  - TalkBack lee el aviso; capturas claro, oscuro y texto al 200 % revisadas por design-critic
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest`
- **Next step:** prueba: FightEndFlow con DIVISION_ENDED y 1 envío pendiente no sale hasta el ACK

## DSK-089 · Un solo camino para pelear en vivo: los jueces siguen su división

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §B, docs/adr/0008-evento-es-torneo.md §3
- **Depends on:** DSK-088, DSK-090
- **Paths:** central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/service/FuncionService.java, central/src/main/java/com/sigebox/central/service/LugaresCopiados.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/service/CombateEnVivoJuecesTest.java
- **Reads:** central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, docs/adr/0002-mensaje-next-fight.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Pelear en vivo un combate de la misma división que la pelea en vivo anterior del evento copia sus lugares aprobados y avisa `NEXT_FIGHT` con su lugar (prueba con hub falso)
  - Si la anterior es de otra división, no copia lugares, avisa `DIVISION_ENDED` a la anterior con el nombre de su división y la nueva pelea tiene códigos nuevos (prueba)
  - Un combate capturado en papel entre dos en vivo no cuenta como pelea anterior (prueba)
  - Copiar lugares sale de `FuncionService` a `LugaresCopiados` sin cambiar su comportamiento: `FuncionServiceTest`, `FuncionCambioTest` y `it.FuncionFlowTest` verdes sin tocarlas
  - `COMBATE_EN_VIVO` en la bitácora dice «misma división» o «cambio de división» (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.it.FuncionFlowTest'`
- **Next step:** prueba: dos combates seguidos de la división A en vivo → la segunda pelea tiene los 3 lugares aprobados copiados

## DSK-091 · Resultado sigue con la siguiente pelea del evento, no con la cartelera

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §D
- **Depends on:** DSK-089
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/ResultStepScreen.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionFlow.java, central/src/test/java/com/sigebox/central/ui/result/ResultadoTorneoTest.java, central/src/test/java/com/sigebox/central/ui/result/ResultStepScreenTest.java, central/src/main/java/com/sigebox/central/App.java
- **Reads:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/main/java/com/sigebox/central/service/CombateService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - «Cerrar pelea N» y el encabezado de Resultado usan el número de pelea del evento (prueba)
  - Tras cerrar, si la siguiente pelea del evento va en vivo, «Iniciar pelea N» la crea por el camino de DSK-089 y lleva a Jueces; si se quiere en papel, «Capturar en papel» lleva a Sesiones con esa pelea (prueba)
  - Con todas las peleas resueltas, ofrece «Reporte del evento» (prueba)
  - Un evento anterior sigue igual. Si `ResultStepScreenTest` afirma textos de la cartelera a mano, cris corre `allow DSK-091 --tests` antes de cambiarlos
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** prueba: cerrar la pelea 4 (división A) ofrece «Iniciar pelea 5» y no la pelea 1 de la cartelera

## DSK-092 · Nuevo evento sin número de peleas; Evento es la puerta del torneo

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §E, docs/DESIGN.md §7.2 y §7.6
- **Depends on:** DSK-091
- **Paths:** central/src/main/java/com/sigebox/central/ui/inicio/NuevoEventoScreen.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionScreen.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionView.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/funcion/FuncionTorneoTest.java, central/src/test/java/com/sigebox/central/ui/inicio/NuevoEventoTorneoTest.java, central/src/test/java/com/sigebox/central/ui/funcion/FuncionV5Test.java, central/src/test/java/com/sigebox/central/ui/inicio/InicioTest.java, central/src/test/java/com/sigebox/central/ui/inicio/InicioV5Test.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionFlow.java
- **Reads:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/main/java/com/sigebox/central/ui/torneo/TorneoQuery.java, central/src/main/java/com/sigebox/central/service/FuncionService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - «Nuevo evento» pide nombre, fecha, rounds y jueces; crea el evento sin cartelera y lleva a Evento (prueba)
  - Evento sin concentrado: «Subir concentrado» es la acción principal y lleva a Concentrado (prueba)
  - Evento con divisiones: resumen (cuántas, sorteadas, bloqueadas, con campeón), la sesión en curso con su avance, y la siguiente pelea con «Iniciar pelea N» o «Capturar en papel» (prueba)
  - Un evento anterior muestra su cartelera de consulta como hoy (prueba)
  - Las aserciones de `FuncionV5Test` e `InicioTest` sobre «Número de peleas» y la cartelera a mano cambian: cris corre `allow DSK-092 --tests` antes
  - Capturas 1280 y 390 y design-critic SHIP
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.funcion.*' --tests 'com.sigebox.central.ui.inicio.*'`
- **Next step:** prueba: crear un evento nuevo no deja filas en funcion_card

## DSK-093 · La barra lateral sigue el orden del evento: Evento → Divisiones → Sesiones → Jueces → En vivo → Resultado

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §E
- **Depends on:** DSK-092
- **Paths:** central/src/main/java/com/sigebox/central/ui/inicio/Nav.java, central/src/main/java/com/sigebox/central/App.java, docs/DESIGN.md, central/src/test/java/com/sigebox/central/ui/inicio/NavTest.java, central/src/test/java/com/sigebox/central/ui/inicio/NavModeTest.java, central/src/test/java/com/sigebox/central/ui/inicio/NavTorneoTest.java, central/src/test/java/com/sigebox/central/ui/torneo/ConcentradoScreenTest.java, central/src/test/java/com/sigebox/central/ui/torneo/SesionesScreenTest.java, central/src/main/java/com/sigebox/central/ui/theme/SideNav.java, central/src/main/java/com/sigebox/central/ui/theme/Icons.java
- **Reads:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Pasos en orden: Evento, Divisiones, Sesiones, Jueces, En vivo, Resultado; enlaces Inicio y Bitácora (prueba)
  - «Divisiones» abre Concentrado si no hay concentrado y Divisiones si lo hay; en Concentrado y en una Llave, «Divisiones» queda activa (prueba)
  - «N de M» cuenta las peleas del evento con `PeleasDelEvento.progreso()` (prueba)
  - DESIGN.md §5.11 y §7.6 dicen el orden nuevo
  - `NavTest` y `NavModeTest` afirman el orden actual: cris corre `allow DSK-093 --tests` antes
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.inicio.*'`
- **Next step:** prueba: STEPS_CON_TORNEO da Evento, Divisiones, Sesiones, Jueces, En vivo, Resultado

## DSK-094 · Inicio muestra el avance de cada evento con sus peleas del torneo

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §F
- **Depends on:** DSK-093
- **Paths:** central/src/main/java/com/sigebox/central/ui/inicio/InicioQuery.java, central/src/main/java/com/sigebox/central/ui/inicio/InicioScreen.java, central/src/test/java/com/sigebox/central/ui/inicio/InicioTorneoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cada evento dice «Sin empezar», «En curso» o «Terminado» según sus peleas del evento (prueba)
  - El resumen dice «12 de 40 peleas · 6 divisiones» (prueba)
  - Un evento anterior se ve como hoy (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.inicio.*'`
- **Next step:** prueba: un evento con 1 combate en papel y 3 por pelear sale «En curso · 1 de 4 peleas»

## DSK-095 · La Bitácora es la del evento: peleas y torneo juntos, con el número de pelea del evento

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §F, docs/specs/011-torneos/spec.md §F
- **Depends on:** DSK-088
- **Paths:** central/src/main/java/com/sigebox/central/ui/log/LogQuery.java, central/src/main/java/com/sigebox/central/ui/log/LogScreen.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/test/java/com/sigebox/central/ui/log/LogEventoTest.java, central/src/test/java/com/sigebox/central/ui/log/LogNombresTest.java, central/src/test/java/com/sigebox/central/ui/LiveRefreshTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/service/SesionService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Muestra solo el evento abierto: el `event_log` de sus peleas y su `funcion_log`, juntos por hora (prueba)
  - Cada pelea sale «Pelea N · Roja vs Azul» con el número del evento (prueba)
  - Filtros por pelea, por división y por tipo (prueba)
  - Cada tipo que escriben TorneoService, CombateService y SesionService tiene su nombre en español en `Labels` (prueba que recorre los tipos)
  - Si `LogNombresTest` afirma el número de la cartelera a mano, cris corre `allow DSK-095 --tests` antes
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.log.*'`
- **Next step:** prueba: tras sortear y bloquear una llave, la Bitácora del evento muestra «Sorteo» y «Sorteo bloqueado»

## DSK-096 · El Reporte del evento trae todas las peleas del torneo y los campeones

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §F
- **Depends on:** DSK-091
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/ReporteDelEvento.java, central/src/main/java/com/sigebox/central/export/ReporteEvento.java, central/src/main/java/com/sigebox/central/export/ExportService.java, central/src/test/java/com/sigebox/central/ui/result/ReporteDelEventoTorneoTest.java, central/src/test/java/com/sigebox/central/export/ReporteEventoTorneoTest.java, central/src/test/java/com/sigebox/central/ui/result/ReporteDelEventoTest.java, central/src/test/java/com/sigebox/central/export/ReporteEventoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/main/java/com/sigebox/central/export/ReporteSesion.java, central/src/main/java/com/sigebox/central/export/ReporteAvance.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cada pelea del evento sale con número, división, Roja y Azul (con club), ganador, método, decisión y la marca «papel», y al final el campeón de cada división (prueba)
  - Se genera cuando todas las peleas tienen resultado; antes, el botón dice «Faltan N peleas» (prueba)
  - PDF, CSV y Excel traen las mismas filas (prueba)
  - Un evento anterior sale como hoy. Si `ReporteDelEventoTest` o `ReporteEventoTest` afirman la cartelera a mano, cris corre `allow DSK-096 --tests` antes
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*' --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** prueba: un evento de 2 divisiones terminadas da 2 campeones y todas sus peleas en orden

## DSK-097 · Desbloquear el sorteo desde la Llave, con motivo

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §G, docs/specs/011-torneos/spec.md §C
- **Depends on:** —
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveDesbloquearTest.java, central/src/test/java/com/sigebox/central/ui/torneo/DivisionesScreenTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/TorneoService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - En una llave bloqueada, ⋯ › «Desbloquear sorteo» pide confirmación y motivo, llama a `TorneoService.desbloquear` y vuelve a ofrecer «Sortear» (prueba)
  - Si un combate de la división tiene resultado o pelea en vivo, la opción está deshabilitada con su motivo (prueba)
  - El desbloqueo queda en la bitácora con su motivo (prueba)
  - El aviso de Divisiones con la llave bloqueada dice dónde desbloquearla («Ábrela y usa ⋯ › Desbloquear sorteo»). Si `DivisionesScreenTest` afirma el texto viejo, cris corre `allow DSK-097 --tests` antes
  - Capturas y design-critic SHIP
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: llave bloqueada sin resultados → «Desbloquear sorteo» con motivo deja la llave sorteada sin bloquear

## DSK-098 · «Pelear en vivo» desde la Llave lleva a Jueces, igual que desde Sesiones

- **Type:** bug
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §B
- **Depends on:** DSK-093, DSK-097
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveEnVivoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/ui/torneo/SesionesScreen.java, central/src/main/java/com/sigebox/central/service/CombateService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - «Pelear en vivo» en la Llave crea la pelea por el camino de DSK-089 y lleva a Jueces (prueba)
  - Si no se puede (ya hay una pelea en vivo), se queda en la Llave con el aviso y nada cambia (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: pelear en vivo desde la Llave cambia la pantalla a «jueces»

## QA-014 · Un evento de punta a punta como una sola cosa: jueces por división, un número y una bitácora

- **Type:** test
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md (todo), docs/specs/012-evento-torneo/plan.md §Tasks
- **Depends on:** DSK-094, DSK-095, DSK-096, DSK-098, AND-043
- **Paths:** central/src/test/java/com/sigebox/central/it/EventoTorneoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/, central/judge-sim/, central/src/test/java/com/sigebox/central/it/TorneoTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Un evento nuevo (sin cartelera) con un concentrado inventado de 3 divisiones se sortea, se bloquea y se juega en el orden de sus sesiones, en vivo (`SimJudge` contra la central real) y en papel (prueba)
  - Dentro de una división, los jueces se unen una sola vez: las peleas en vivo siguientes los reciben con `NEXT_FIGHT`, sin código nuevo (prueba: cuenta de `JOIN` = jueces × divisiones jugadas en vivo)
  - Al cambiar de división, cada `SimJudge` recibe `DIVISION_ENDED` y se une con el código nuevo (prueba)
  - El número de cada pelea es el mismo en Sesiones, en «Cerrar pelea N», en la Bitácora y en el Reporte del evento (prueba)
  - «N de M» de la barra e Inicio cuadran con lo jugado; la Bitácora del evento trae sorteo, bloqueo, papel y en vivo (prueba)
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.it.EventoTorneoTest'`
- **Next step:** prueba: evento nuevo con 3 divisiones → 0 filas en funcion_card y PeleasDelEvento da todas las peleas de la sesión 1

## DSN-010 · Guía v7 «Rojo, blanco y azul»: tokens, Montserrat, componentes y recetas

- **Type:** design
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Qué cambia, §Open questions · plan.md §Design · ref: marca p.1 y las 16 pantallas
- **Depends on:** —
- **Paths:** docs/design/v7.md
- **Reads:** docs/specs/013-rediseno-v7/referencias/, docs/DESIGN.md, docs/specs/012-evento-torneo/spec.md
- **Freeze-Allowed:** no
- **Test-First:** no (guía de diseño, sin código)
- **Acceptance:**
  - `docs/design/v7.md` es la guía v7 (DSK-093 tiene `docs/DESIGN.md`; QA-015 la enlaza desde ahí al final) y dice que la v7 reemplaza a la v5 (central) y a la v6 (juez) pantalla por pantalla, a medida que migran
  - Tokens v7 con nombre nuevo, en claro y en oscuro: Rojo esquina `#B22234`, Azul esquina `#1F4FA8`, Marino `#0A1F44`, Blanco `#FFFFFF`, Niebla `#F3F5F9`, y los derivados medidos de las referencias (superficie suave de cada esquina, línea, texto secundario, estados verde, ámbar y gris), cada par usado con su contraste AA medido en una tabla
  - Montserrat ExtraBold (títulos en mayúsculas y números con cifras tabulares) y Medium (texto), con tamaños por app
  - Logo, íconos de las dos apps y la regla «la marca es un dibujo, nunca texto en cursiva»
  - Componentes v7: barra lateral con chip de conexión, encabezado «PASO N DE 4», cifra grande, tabla con franjas de esquina, estado con punto, estado con ícono sin texto, casillas de código, barra segmentada de rounds, botón mantener, insignia de método (WP, RSC, WO, papel, En vivo)
  - Una fila de receta por pantalla (`Recipe: … · Hero: …`) con su página de referencia, **y lo que la spec 012 cambia de esa maqueta**: el orden de la barra lateral (Evento → Divisiones → Sesiones → Jueces → En vivo → Resultado), Evento como puerta del torneo (sin cartelera a mano ni «+ Agregar pelea» en eventos nuevos) y Desbloquear desde la Llave
  - Las preguntas abiertas de la spec 013 quedan escritas con la respuesta de cris y zoe (o con la lectura por defecto, marcada «por confirmar»)
- **Verify:** `test -s docs/design/v7.md && grep -q 'B22234' docs/design/v7.md && grep -q 'Recipe:' docs/design/v7.md && bash .uak/bin/uak lint`
- **Next step:** abrir `referencias/marca.pdf` y escribir la tabla de tokens de `docs/design/v7.md`

## DSN-011 · Logo SIGEBOX: SVG maestro, ícono de Box Juez y de Box Central

- **Type:** design
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Qué cambia (logo) · ref: marca p.1
- **Depends on:** —
- **Paths:** docs/design/logo/
- **Reads:** docs/specs/013-rediseno-v7/referencias/marca.pdf
- **Freeze-Allowed:** no
- **Test-First:** no (archivos de dibujo)
- **Acceptance:**
  - `docs/design/logo/sigebox.svg`: el ring visto desde arriba (cuadrado con cuerdas) con el punto rojo arriba a la izquierda y el azul abajo a la derecha, más la palabra SIGEBOX en trazos (SIGE en marino o blanco, BOX en rojo), sin fuentes incrustadas
  - `box-juez-icono.svg` (ring blanco sobre rojo esquina) y `box-central-icono.svg` (ring marino sobre blanco), cuadrados, con zona segura para el ícono adaptable de Android
  - Versión sobre fondo claro y sobre marino; un `README.md` con los colores y el uso mínimo
  - Todo con los hex de la marca, sin otros colores
- **Verify:** `test -s docs/design/logo/sigebox.svg && test -s docs/design/logo/box-juez-icono.svg && test -s docs/design/logo/box-central-icono.svg && ! grep -q '<text' docs/design/logo/*.svg`
- **Next step:** dibujar el ring de `marca.pdf` p.1 como `<path>` en `sigebox.svg`

## CORE-018 · Club opcional de cada esquina en JOIN_APPROVED, STATE y NEXT_FIGHT

- **Type:** contract
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** ADR 0009 (propuesto) · docs/specs/013-rediseno-v7/spec.md §Open questions (club)
- **Depends on:** CORE-017
- **Paths:** core/schemas/join_approved.schema.json, core/schemas/state.schema.json, core/schemas/next_fight.schema.json, core/src/main/java/com/sigebox/core/protocol/JoinApproved.java, core/src/main/java/com/sigebox/core/protocol/State.java, core/src/main/java/com/sigebox/core/protocol/NextFight.java, demo_data/mensajes/JOIN_APPROVED.json, demo_data/mensajes/STATE.json, demo_data/mensajes/NEXT_FIGHT.json, core/src/test/java/com/sigebox/core/protocol/ClubOpcionalTest.java
- **Reads:** core/src/main/java/com/sigebox/core/protocol/Fields.java, core/src/main/java/com/sigebox/core/protocol/Messages.java, core/schemas/README.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Solo con ADR 0009 aceptado por cris y zoe; si se rechaza, la tarea se cancela
  - `redClub` y `blueClub` opcionales (1 a 60 caracteres, las mismas reglas de texto que los nombres) en los tres Schema y records; ausentes se omiten al codificar (prueba)
  - Los constructores que ya usan la central y el teléfono siguen compilando: se agrega un constructor con club y se conserva el que no lo tiene (prueba de compilación en `ClubOpcionalTest`)
  - Un mensaje sin club, como los que manda hoy cualquier app, sigue decodificando igual; `ProtocolSchemaTest` sigue verde sin tocarlo (prueba)
  - Sin APIs de Java 9+ (core corre en Android 8, CORE-016)
- **Tests:** elClubEsOpcionalYSeOmiteSiFalta, unClubVacioOConCaracteresDeControlSeRechaza, unMensajeSinClubSigueDecodificandoIgual, losEjemplosConClubPasanSuSchema
- **Verify:** `core/gradlew -p core build`
- **Next step:** prueba: `NEXT_FIGHT` con `"redClub": "Tlalpan"` decodifica y vuelve a codificar igual

## AND-044 · Tokens v7 y Montserrat en la app del juez

- **Type:** feature
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Acceptance (tokens, AA, Montserrat) · plan.md §Design · docs/design/v7.md
- **Depends on:** DSN-010
- **Paths:** android/app/src/main/res/values/colors_v7.xml, android/app/src/main/res/values-night/colors_v7.xml, android/app/src/main/res/values/styles_v7_brand.xml, android/app/src/main/res/font/montserrat.xml, android/app/src/main/res/font/montserrat_extrabold.ttf, android/app/src/main/res/font/montserrat_medium.ttf, android/app/src/main/res/raw/montserrat_ofl.txt, android/app/src/test/java/com/sigebox/juez/ui/ThemeV7Test.java, android/app/src/test/java/com/sigebox/juez/ui/ContrastV7Test.java
- **Reads:** android/app/src/main/res/values/colors.xml, android/app/src/main/res/values/themes.xml, android/app/src/main/res/values/styles_v6.xml
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: — (solo tokens; la usan AND-045 a AND-054)
  - Tokens v7 de docs/design/v7.md con nombres nuevos en `colors_v7.xml` (claro) y `values-night/colors_v7.xml` (oscuro); ningún valor de `colors.xml`, `styles_v6.xml` ni de las pruebas v4, v5 y v6 cambia (prueba: ThemeV4Test, ThemeV5Test, ContrastV4Test y ContrastV6Test siguen verdes sin tocarlas)
  - Estilos de texto v7 (`TextAppearance.Sigebox.V7.*`) con Montserrat ExtraBold y Medium, y números con `fontFeatureSettings="tnum"`
  - Los TTF de Montserrat (OFL, de la fuente oficial de Google Fonts) y su licencia van dentro del APK; descargarlos lo autoriza el humano que aprueba la spec
- **Tests:** tokensV7ClaroComoDesign, tokensV7OscuroComoDesign, cadaParV7QueUsaUnaPantallaCumpleAA, montserratYSuLicenciaVanEnElApk, losNumerosV7UsanCifrasTabulares
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.ui.*'`
- **Next step:** prueba: `R.color.v7_marino` vale `#0A1F44` en claro

## AND-045 · Barra superior v7 con el logo e ícono de Box Juez

- **Type:** feature
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario (Marca) · ref: marca p.1, juez p.1–p.4 y p.8
- **Depends on:** DSN-010, DSN-011, AND-044
- **Paths:** android/app/src/main/java/com/sigebox/juez/ui/TopBar.java, android/app/src/main/res/layout/view_top_bar.xml, android/app/src/main/res/layout/view_top_bar_brand.xml, android/app/src/main/res/drawable/logo_v7.xml, android/app/src/main/res/drawable/ic_launcher_foreground.xml, android/app/src/main/res/drawable/ic_launcher_background.xml, android/app/src/main/res/mipmap-anydpi/ic_launcher.xml, android/app/src/main/res/mipmap-anydpi/ic_launcher_round.xml, android/app/src/test/java/com/sigebox/juez/ui/TopBarV7Test.java, android/app/src/test/java/com/sigebox/juez/ui/TopBarV6Test.java, android/app/src/test/java/com/sigebox/juez/ui/LogoTest.java, android/app/src/test/java/com/sigebox/juez/ui/TopBarV4Test.java, android/app/src/main/java/com/sigebox/juez/ui/ConnectionChip.java
- **Reads:** docs/design/, android/app/src/main/java/com/sigebox/juez/ui/ConnectionChip.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: barra marino con el logo
  - Sin unirse: barra marino con el logo v7 y «BOX JUEZ» (dibujo, no texto en cursiva). Unido: logo, «JUEZ N», el estado de conexión como ícono sin texto (verde, ámbar o gris) y «?» (prueba)
  - El ícono de la app es el ring blanco sobre rojo esquina (vector drawable desde `docs/design/logo/box-juez-icono.svg`) (prueba de recurso)
  - Los ids `top_judge`, `top_help` y el chip de conexión se conservan; si `TopBarV6Test` o `LogoTest` fijan el logo o la marca anterior, esas aserciones se retiran con `UAK_HUMAN=cris bash .uak/bin/uak allow AND-045 --tests --reason "spec 013: logo v7"` y se nombran en el PR
  - Capturas en `.uak-shots/AND-045/` (claro y oscuro) y design-critic SHIP
- **Tests:** sinUnirseLaBarraLlevaElLogoYBoxJuez, unidoLaBarraDiceJuezNConIconoDeConexionSinTexto, elIconoDeLaAppEsElRingSobreRojo, laMarcaEsUnDibujoNoTextoEnCursiva
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.ui.*'`
- **Next step:** prueba: `TopBar` sin juez muestra `logo_v7` y no un `TextView` en cursiva

## AND-046 · «Antes de empezar» v7: cuatro tarjetas y términos completos

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · ref: juez p.1
- **Depends on:** DSN-010, AND-045
- **Paths:** android/app/src/main/java/com/sigebox/juez/terms/TermsActivity.java, android/app/src/main/res/layout/activity_terms.xml, android/app/src/main/res/values/strings_terms_v7.xml, android/app/src/test/java/com/sigebox/juez/terms/TermsV7Test.java, android/app/src/test/java/com/sigebox/juez/join/TermsPolishV6Test.java, android/app/src/main/res/drawable/ic_monitor.xml, android/app/src/main/res/drawable/ic_key_round.xml, android/app/src/main/res/drawable/ic_ban.xml, android/app/src/main/res/color/v7_boton_principal_bg.xml, android/app/src/main/res/color/v7_boton_principal_texto.xml, android/app/src/test/java/com/sigebox/juez/shots/TermsV7Shot.java, android/app/src/test/java/com/sigebox/juez/join/FlowV6Test.java, android/app/src/main/res/layout/view_terms_full.xml
- **Reads:** android/app/src/main/java/com/sigebox/juez/terms/TermsStore.java, android/app/src/main/res/values/strings_join.xml
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: las cuatro tarjetas
  - Encabezado marino «ANTES DE EMPEZAR» y «Lee esto una vez. Solo aparece la primera vez que abres la app.»; cuatro tarjetas con ícono: datos en el evento, sin internet, llave propia, prohibido para apuestas (esta con borde rojo suave) (prueba)
  - «Leer los términos completos» abre el texto completo que hoy muestra `terms_body` (prueba)
  - «Leí y acepto» + «Aceptar y continuar»: sin marcar no continúa; los ids `terms_check` y `terms_accept` y `TermsStore` no cambian (prueba)
  - Aserciones de color o superficie de `join/TermsPolishV6Test` que contradiga: se retiran con `uak allow AND-046 --tests` de cris, nombradas en el PR
  - Capturas en `.uak-shots/AND-046/` y design-critic SHIP
- **Tests:** muestraCuatroTarjetasConSuIcono, laTarjetaDeApuestasVaConBordeRojo, elEnlaceAbreLosTerminosCompletos, sinMarcarLaCasillaNoSeContinua
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.terms.*' --tests 'com.sigebox.juez.join.*'`
- **Next step:** prueba: `TermsActivity` tiene 4 tarjetas con ícono dentro de `terms_cards`

## AND-047 · Unirme v7: el código en 6 casillas

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Acceptance (6 casillas) · ref: juez p.2
- **Depends on:** DSN-010, AND-045, AND-043
- **Paths:** android/app/src/main/java/com/sigebox/juez/join/JoinActivity.java, android/app/src/main/java/com/sigebox/juez/join/CodeBoxes.java, android/app/src/main/res/layout/activity_join.xml, android/app/src/main/res/values/strings_join_v7.xml, android/app/src/test/java/com/sigebox/juez/join/CodeBoxesTest.java, android/app/src/test/java/com/sigebox/juez/join/JoinV7Test.java, android/app/src/test/java/com/sigebox/juez/join/JoinCodeGroupTest.java, android/app/src/test/java/com/sigebox/juez/join/JoinCodeTest.java, android/app/src/test/java/com/sigebox/juez/join/FlowV6Test.java, android/app/src/test/java/com/sigebox/juez/ui/FieldLabelTest.java, android/app/src/test/java/com/sigebox/juez/shots/JoinV7Shot.java
- **Reads:** android/app/src/main/java/com/sigebox/juez/join/JoinRequest.java, android/app/src/main/java/com/sigebox/juez/join/QrParser.java, android/app/src/main/java/com/sigebox/juez/join/CodeGapSpan.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: Escanear QR
  - Aviso ámbar «Primero conéctate al Wi‑Fi de la función», botón principal «Escanear QR», separador «o escribe los datos», Nombre, «Código de 6 dígitos» en 6 casillas, «IP de la central» y «Unirme» (prueba)
  - Escribir un dígito pasa a la siguiente casilla; borrar en una casilla vacía regresa a la anterior; pegar 6 dígitos llena las 6; solo acepta dígitos (prueba)
  - Unirme manda exactamente el mismo `JoinRequest` que hoy con el código de 6 dígitos; un QR escaneado llena las casillas (prueba)
  - Las aserciones de `JoinCodeGroupTest` y `JoinCodeTest` que lean `join_code` como un solo campo agrupado se retiran con `uak allow AND-047 --tests` de cris, nombradas en el PR; su comportamiento (6 dígitos, sin letras) lo cubren las pruebas nuevas
  - Accesible: cada casilla se anuncia «Dígito N de 6»
  - Capturas en `.uak-shots/AND-047/` y design-critic SHIP
- **Tests:** escribirUnDigitoAvanzaALaSiguienteCasilla, borrarEnCasillaVaciaRegresaALaAnterior, pegarSeisDigitosLlenaLasSeisCasillas, unirmeMandaElMismoCodigoQueAntes, unQrEscaneadoLlenaLasCasillas
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.join.*'`
- **Next step:** prueba: `CodeBoxes` con «4», «8», «1» deja el foco en la casilla 4

## AND-048 · Esperando aprobación v7: tu lugar, huella en 4 grupos y puntos animados

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario, plan.md §Threat model (Spoofing) · ref: juez p.3
- **Depends on:** DSN-010, AND-045
- **Paths:** android/app/src/main/java/com/sigebox/juez/join/WaitingActivity.java, android/app/src/main/java/com/sigebox/juez/join/WaitingText.java, android/app/src/main/res/layout/activity_waiting.xml, android/app/src/main/res/values/strings_waiting_v7.xml, android/app/src/test/java/com/sigebox/juez/join/WaitingV7Test.java, android/app/src/main/res/drawable/ic_fingerprint.xml, android/app/src/test/java/com/sigebox/juez/shots/WaitingV7Shot.java, android/app/src/test/java/com/sigebox/juez/join/FlowV6Test.java
- **Reads:** core/src/main/java/com/sigebox/core/protocol/DeviceProof.java, android/app/src/main/java/com/sigebox/juez/ui/Motion.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: la huella
  - «TU LUGAR», «JUEZ N» grande y «Nombre · Pelea N» (prueba)
  - Tarjeta «Huella de este teléfono» con 4 grupos de 4 caracteres en cuadrícula de 2×2; los 4 grupos unidos son exactamente `DeviceProof.fingerprint` (prueba)
  - Tres puntos (rojo, gris, azul) que laten junto a «El organizador debe aprobarte en la central.»; con movimiento reducido no se animan (prueba)
  - «Cancelar» y el ícono de reloj ámbar en la barra; ids actuales conservados
  - Capturas en `.uak-shots/AND-048/` y design-critic SHIP
- **Tests:** muestraTuLugarJuezNNombreYPelea, laHuellaSeMuestraEnCuatroGruposDeCuatro, losGruposUnidosSonLaHuellaDeDeviceProof, losPuntosNoSeAnimanConMovimientoReducido
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.join.*'`
- **Next step:** prueba: `WaitingText.grupos("7F3AC21E09B4D85A")` da 4 grupos

## AND-049 · Puntuar v7: esquinas lado a lado, Borrar los dos y rounds enviados

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Acceptance (Borrar los dos, rounds enviados, principio 3) · ref: juez p.4
- **Depends on:** DSN-010, AND-045
- **Paths:** android/app/src/main/java/com/sigebox/juez/score/ScoreActivity.java, android/app/src/main/java/com/sigebox/juez/score/ScoreViewModel.java, android/app/src/main/java/com/sigebox/juez/score/SentPanel.java, android/app/src/main/java/com/sigebox/juez/score/SentRounds.java, android/app/src/main/java/com/sigebox/juez/ui/CornerCard.java, android/app/src/main/res/layout/activity_score.xml, android/app/src/main/res/layout/view_corner_card.xml, android/app/src/main/res/values/strings_score_v7.xml, android/app/src/test/java/com/sigebox/juez/score/ScoreV7Test.java, android/app/src/test/java/com/sigebox/juez/score/ScoreV6Test.java, android/app/src/test/java/com/sigebox/juez/score/PolishV6Test.java, android/app/src/test/java/com/sigebox/juez/score/ScoreOfflineNoticeTest.java, android/app/src/test/java/com/sigebox/juez/shots/ScoreV7Shot.java, android/app/src/main/res/drawable/ic_delete_left.xml
- **Reads:** android/app/src/main/java/com/sigebox/juez/score/OwnCards.java, android/app/src/main/java/com/sigebox/juez/score/RoundSegments.java, android/app/src/main/java/com/sigebox/juez/ui/RoundProgress.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: los dos números
  - Barra marino con «PELEA N · ROUND ABIERTO», «Round N de M» y una barra segmentada (un segmento por round: enviado, actual, pendiente) (prueba)
  - Dos tarjetas lado a lado sobre Niebla: ROJA (superficie roja suave) y AZUL (azul suave), número grande Montserrat tabular, nombre del peleador, − y + de al menos 56 dp (prueba)
  - «Borrar los dos» vacía las dos esquinas del round abierto y desactiva Enviar (prueba)
  - Lista de los rounds que este juez ya envió con sus dos números («✓ Round 1 10 – 9»), nunca totales ni ganador (prueba; `nuncaHayTotales` sigue verde)
  - «Revisa los dos números antes de enviar.» sobre «ENVIAR ROUND N» (marino, abajo)
  - Retira con `UAK_HUMAN=cris bash .uak/bin/uak allow AND-049 --tests --reason "spec 013: Puntuar sobre Niebla"`: `score/ScoreV6Test#puntuarSePintaSobreArena`, `#enOscuroTambienEsArena`, las del anillo que la barra segmentada reemplaza, y las de `score/PolishV6Test` que pidan arena; cada una nombrada en el PR
  - Los ids `corner_value`, `corner_minus`, `corner_plus`, `score_send` se conservan; borrador, reenvío y tardío siguen igual (pruebas actuales)
  - Capturas en `.uak-shots/AND-049/` (claro y oscuro) y design-critic SHIP
- **Tests:** lasDosEsquinasVanLadoALadoConNombreYColor, borrarLosDosVaciaLasDosEsquinasYDesactivaEnviar, listaLosRoundsEnviadosConSusDosNumerosSinTotales, laBarraTieneUnSegmentoPorRound, puntuarSePintaSobreNiebla
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.score.*' --tests 'com.sigebox.juez.ui.*'`
- **Next step:** prueba: con 10 y 9 puestos, «Borrar los dos» deja las dos esquinas vacías y `score_send` desactivado

## AND-050 · «Tu tarjeta» v7: hoja de confirmación y botón mantener que se llena

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · ref: juez p.5
- **Depends on:** DSN-010, AND-045
- **Paths:** android/app/src/main/java/com/sigebox/juez/ui/ConfirmSheet.java, android/app/src/main/java/com/sigebox/juez/ui/HoldToSendButton.java, android/app/src/main/res/layout/view_confirm_sheet.xml, android/app/src/test/java/com/sigebox/juez/ui/ConfirmSheetV7Test.java, android/app/src/main/res/values/strings_confirm_v7.xml, android/app/src/test/java/com/sigebox/juez/shots/ConfirmSheetV7Shot.java
- **Reads:** android/app/src/main/java/com/sigebox/juez/ui/Motion.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: MANTÉN PARA ENVIAR
  - Hoja inferior «TU TARJETA», «Pelea N · Round N de M», las dos esquinas con su número y nombre (prueba)
  - «MANTÉN PARA ENVIAR»: mientras se mantiene, la barra se llena de rojo sobre marino; un toque no envía; soltar antes de llenarse no envía (pruebas actuales de `HoldToSendTest` siguen verdes)
  - Con movimiento reducido la barra no se anima pero sigue exigiendo mantener (prueba)
  - «Revisar» cierra la hoja sin enviar
  - Capturas en `.uak-shots/AND-050/` y design-critic SHIP
- **Tests:** laHojaDiceTuTarjetaPeleaYRound, laBarraSeLlenaMientrasSeMantiene, conMovimientoReducidoNoSeAnimaPeroExigeMantener, revisarCierraSinEnviar
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.ui.*'`
- **Next step:** prueba: a mitad del tiempo de mantener, la parte roja ocupa cerca de la mitad del botón

## AND-051 · Round tardío v7: encabezado ámbar y aviso a la mesa

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · ref: juez p.6
- **Depends on:** DSN-010, AND-045
- **Paths:** android/app/src/main/java/com/sigebox/juez/late/LateScoreActivity.java, android/app/src/main/res/layout/activity_late_score.xml, android/app/src/main/res/values/strings_late_v7.xml, android/app/src/test/java/com/sigebox/juez/late/LateV7Test.java, android/app/src/test/java/com/sigebox/juez/late/LateV6Test.java, android/app/src/test/java/com/sigebox/juez/late/LatePolishV6Test.java
- **Reads:** android/app/src/main/java/com/sigebox/juez/late/LateGate.java, android/app/src/main/java/com/sigebox/juez/ui/CornerCard.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: CALIFICA EL ROUND N
  - Encabezado ámbar con la píldora «ROUND N CERRADO», «CALIFICA EL ROUND N» y «Se cerró sin tu calificación y es obligatoria. Califica ahora este round.» (prueba)
  - «Pelea N · Juez N»; una fila por esquina con borde de su color, nombre, − valor + (vacío se ve «—») (prueba)
  - «La mesa no puede seguir la pelea hasta recibir este round.» y «ENVIAR ROUND TARDÍO» desactivado hasta tener las dos esquinas (prueba)
  - Aserciones visuales de `late/LateV6Test` y `late/LatePolishV6Test` que contradiga: se retiran con `uak allow AND-051 --tests` de cris, nombradas en el PR; `LateGate` y `LateScoreTest` no cambian
  - Capturas en `.uak-shots/AND-051/` y design-critic SHIP
- **Tests:** elEncabezadoAmbarDiceRoundCerradoYCalifica, unaFilaPorEsquinaConSuBordeYGuionSiFalta, avisaQueLaMesaNoPuedeSeguir, enviarSigueDesactivadoHastaTenerLasDos
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.late.*'`
- **Next step:** prueba: la pantalla muestra `late_blocks_table` con el texto de la mesa

## AND-052 · Desempate v7: «GANA ROJA» y «GANA AZUL» como tarjetas grandes

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · ADR 0006 · ref: juez p.7
- **Depends on:** DSN-010, AND-050
- **Paths:** android/app/src/main/java/com/sigebox/juez/tiebreak/TiebreakActivity.java, android/app/src/main/res/layout/activity_tiebreak.xml, android/app/src/main/res/layout/view_tiebreak_option.xml, android/app/src/test/java/com/sigebox/juez/tiebreak/TiebreakV7Test.java, android/app/src/main/res/values/strings_tiebreak_v7.xml, android/app/src/test/java/com/sigebox/juez/shots/TiebreakV7Shot.java
- **Reads:** android/app/src/main/java/com/sigebox/juez/ui/HoldToSendButton.java, android/app/src/main/java/com/sigebox/juez/tiebreak/TiebreakViewModel.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: la opción elegida
  - «PELEA N · PELEA EMPATADA», «DESEMPATE» y la razón (prueba)
  - Dos tarjetas altas: «ESQUINA ROJA · GANA ROJA · nombre» y «ESQUINA AZUL · GANA AZUL · nombre»; la elegida lleva borde y superficie de su color y una palomita (prueba)
  - El botón mantener dice «MANTÉN: GANA ROJA» o «… AZUL» según la elección; sin elección está desactivado (prueba; `TiebreakFlowTest` sigue verde)
  - Capturas en `.uak-shots/AND-052/` y design-critic SHIP
- **Tests:** cadaOpcionEsUnaTarjetaGrandeConGanaYElNombre, laElegidaLlevaPalomitaYSuColor, elBotonDiceManténGanaLaEsquinaElegida
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.tiebreak.*'`
- **Next step:** prueba: elegir Azul cambia `tiebreak_send` a «Mantén: gana Azul»

## AND-053 · «Espera la siguiente pelea» v7: tarjetas entregadas y la pelea que sigue

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · ref: juez p.8
- **Depends on:** DSN-010, AND-045, AND-043
- **Paths:** android/app/src/main/java/com/sigebox/juez/wait/NextFightActivity.java, android/app/src/main/java/com/sigebox/juez/ui/FightCard.java, android/app/src/main/res/layout/activity_next_fight.xml, android/app/src/main/res/layout/view_fight_card.xml, android/app/src/main/res/values/strings_wait_v7.xml, android/app/src/test/java/com/sigebox/juez/wait/NextFightV7Test.java, android/app/src/test/java/com/sigebox/juez/wait/WaitPolishV6Test.java, android/app/src/test/java/com/sigebox/juez/wait/FightCardV6Test.java, android/app/src/test/java/com/sigebox/juez/wait/NextFightV5Test.java, android/app/src/test/java/com/sigebox/juez/wait/NextFightActivityTest.java, android/app/src/test/java/com/sigebox/juez/shots/NextFightV7Shot.java, android/app/src/test/java/com/sigebox/juez/join/FlowV6Test.java
- **Reads:** android/app/src/main/java/com/sigebox/juez/wait/FightEndFlow.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: la tarjeta de la siguiente pelea
  - Aviso verde «Pelea N terminada. Tus tarjetas ya llegaron a la central.» solo cuando la tarjeta final tiene su ACK; antes, el aviso dice que se están enviando (prueba)
  - «ESPERA LA SIGUIENTE PELEA»; tarjeta «PELEA N · M rounds» con ROJA (franja roja) VS AZUL (franja azul) y sus nombres (prueba)
  - «La central la abrirá cuando esté lista. Deja la app abierta.»; con fin de evento se conserva el texto actual (`next_fight_event_ended_support`)
  - «Terminó tu división» (AND-043, spec 012 §C) usa la misma familia v7: aviso, título y la acción de volver a Unirse
  - Aserciones visuales de `wait/WaitPolishV6Test` y `wait/FightCardV6Test` que contradiga: se retiran con `uak allow AND-053 --tests` de cris, nombradas en el PR
  - Capturas en `.uak-shots/AND-053/` y design-critic SHIP
- **Tests:** conElAckDeLaTarjetaFinalAvisaQueLlegaron, sinAckAvisaQueSeEstanEnviando, laTarjetaMuestraPeleaRoundsYLasDosEsquinasConVs, pideDejarLaAppAbierta
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.wait.*'`
- **Next step:** prueba: `NextFightActivity` con la tarjeta final confirmada muestra `next_fight_delivered`

## AND-054 · El teléfono muestra el club de cada esquina cuando llega

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** ADR 0009 · docs/specs/013-rediseno-v7/spec.md §Inventario (club) · ref: juez p.8
- **Depends on:** CORE-018, AND-053
- **Paths:** android/app/src/main/java/com/sigebox/juez/ui/CornerNames.java, android/app/src/main/java/com/sigebox/juez/ui/FightCard.java, android/app/src/test/java/com/sigebox/juez/ui/CornerClubsTest.java
- **Reads:** core/src/main/java/com/sigebox/core/protocol/NextFight.java, core/src/main/java/com/sigebox/core/protocol/State.java, core/src/main/java/com/sigebox/core/protocol/JoinApproved.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: la tarjeta de la siguiente pelea
  - `CornerNames` guarda `redClub` y `blueClub` de JOIN_APPROVED, STATE y NEXT_FIGHT junto a los nombres (prueba)
  - La tarjeta de la siguiente pelea muestra el club bajo cada nombre; sin club no deja hueco (prueba)
  - Con una central sin club (mensajes viejos) todo se ve como antes (prueba)
- **Tests:** guardaElClubDeLosTresMensajes, laTarjetaMuestraElClubBajoElNombre, sinClubNoDejaHueco
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.ui.*' --tests 'com.sigebox.juez.wait.*'`
- **Next step:** prueba: NEXT_FIGHT con `redClub` «Club Tlalpan» deja ese texto en `fight_red_club`

## DSK-099 · Tokens v7, Montserrat y hojas v7 en la central

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Acceptance (tokens, AA, Montserrat), §Pruebas (regla del rojo) · plan.md §Design · docs/design/v7.md
- **Depends on:** DSN-010
- **Paths:** central/src/main/java/com/sigebox/central/ui/theme/Theme.java, central/src/main/java/com/sigebox/central/ui/theme/Cifra.java, central/src/main/resources/com/sigebox/central/light.css, central/src/main/resources/com/sigebox/central/dark.css, central/src/main/resources/com/sigebox/central/app.css, central/src/main/resources/com/sigebox/central/v7.css, central/src/main/resources/com/sigebox/central/v7-shell.css, central/src/main/resources/com/sigebox/central/v7-inicio.css, central/src/main/resources/com/sigebox/central/v7-evento.css, central/src/main/resources/com/sigebox/central/v7-jueces.css, central/src/main/resources/com/sigebox/central/v7-envivo.css, central/src/main/resources/com/sigebox/central/v7-resultado.css, central/src/main/resources/com/sigebox/central/v7-divisiones.css, central/src/main/resources/com/sigebox/central/v7-llave.css, central/src/main/resources/com/sigebox/central/v7-sesiones.css, central/src/main/resources/com/sigebox/central/fonts/Montserrat-ExtraBold.ttf, central/src/main/resources/com/sigebox/central/fonts/Montserrat-Medium.ttf, central/src/main/resources/com/sigebox/central/fonts/Montserrat-OFL.txt, central/src/test/java/com/sigebox/central/ui/theme/ThemeV7Test.java
- **Reads:** central/src/test/java/com/sigebox/central/ui/theme/ThemeTest.java, central/src/test/java/com/sigebox/central/ui/ConsistencyTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: dashboard · Hero: — (solo tokens; la usan DSK-100 a DSK-110)
  - Tokens v7 de `docs/design/v7.md` con nombres nuevos (`-sg7-*`) **agregados** a `light.css` y `dark.css`; ningún token existente cambia de valor (ThemeTest, DarkContrastTest y ThemeToggleTest siguen verdes sin tocarlos)
  - `Theme.stylesheets` no cambia (ThemeTest#stylesheetsPutTheThemeBeforeTheComponents fija dos hojas): `app.css` importa `v7.css` y las hojas de pantalla con `@import`, como hoy las `v5-*.css`; las de pantalla se crean vacías aquí y cada tarea de pantalla es dueña de la suya (prueba)
  - Las hojas v7 pasan las pruebas que leen todas las hojas (ConsistencyTest, ScreensTourTest, FocusRingTest, NoItalicTest, V5ComponentsTest): solo variables, sin colores sueltos ni cursiva, con anillo de foco
  - Cada par v7 usado cumple AA en claro y oscuro (prueba)
  - Regla v7: en `v7*.css`, `-sg7-rojo` solo aparece en selectores de la esquina roja (`red`) o de la acción principal (`.accion-principal`), y `-sg7-azul` solo en los de la azul (prueba). `guindaIsOnlyTheRedCorner` sigue igual: lee solo `app.css`
  - Montserrat ExtraBold y Medium, con su OFL, en `fonts/` y en `Theme.FONTS`, descargados de la fuente oficial con la aprobación de la spec (`fontsAndTheirLicensesAreBundled` sigue verde y una prueba nueva cubre Montserrat)
  - `Cifra`: un número de Montserrat con ancho fijo por cifra (JavaFX no tiene `font-feature-settings`): «1» y «8» ocupan el mismo ancho (prueba)
- **Tests:** tokensV7ClaroYOscuroComoLaGuia, cadaParV7CumpleAA, appCssImportaLasHojasV7, elRojoV7SoloPintaLaEsquinaRojaYLaAccionPrincipal, montserratYSuLicenciaVanIncluidas, cadaCifraOcupaElMismoAncho
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*' --tests 'com.sigebox.central.ui.ConsistencyTest' --tests 'com.sigebox.central.ui.ScreensTourTest'`
- **Next step:** prueba: `light.css` define `-sg7-marino: #0A1F44` y `app.css` importa `v7.css`

## DSK-100 · Shell v7 de la central: barra lateral, chip de conexión, encabezado y logo

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario (Shell), §Acceptance (chip) · spec 012 §E (orden de la barra) · ref: central p.2–p.5, torneo p.1–p.3
- **Depends on:** DSN-010, DSN-011, DSK-099, DSK-093, DSK-098
- **Paths:** central/src/main/java/com/sigebox/central/ui/theme/SideNav.java, central/src/main/java/com/sigebox/central/ui/theme/PageHeader.java, central/src/main/java/com/sigebox/central/ui/theme/Logo.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/resources/com/sigebox/central/v7-shell.css, central/src/test/java/com/sigebox/central/ui/theme/ShellV7Test.java, central/src/test/java/com/sigebox/central/ui/theme/SideNavTest.java, central/src/test/java/com/sigebox/central/ui/theme/V5ComponentsTest.java, central/src/test/java/com/sigebox/central/ui/theme/ThemeV7Test.java, central/src/test/java/com/sigebox/central/ui/theme/ThemeToggleTest.java
- **Reads:** central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/java/com/sigebox/central/ui/inicio/Nav.java, central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, docs/design/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: dashboard · Hero: la barra lateral
  - Barra lateral blanca con el look de la referencia y **el orden de la spec 012** (DSK-093): logo SIGEBOX (dibujo con `Path`, no texto en cursiva), bloque «EVENTO · nombre», Evento → Divisiones → Sesiones → Jueces → En vivo → Resultado con ✓ en los pasos terminados y franja roja en el activo, y abajo Inicio y Bitácora (prueba)
  - Chip de conexión abajo: ícono wifi, «conectados/esperados» y `IP:puerto`; cambia al conectarse o caerse un juez, sin consultar la base de datos (prueba con `JudgeHub` falso). Si hace falta un método nuevo de solo lectura en `JudgeHub`, lo agrega DSK-103 y esta tarea lo espera
  - Encabezado de página: «PASO N DE 4 · PELEA N» (el número de pelea del evento, spec 012) y el título en Montserrat ExtraBold mayúsculas, con las acciones a la derecha (prueba)
  - Aserciones visuales de `SideNavTest` y `V5ComponentsTest` que contradiga: se retiran con `UAK_HUMAN=zoe bash .uak/bin/uak allow DSK-100 --tests --reason "spec 013: shell v7"`, nombradas en el PR; la navegación, su orden y sus atajos no cambian
  - Capturas en `.uak-shots/DSK-100/` (claro y oscuro) y design-critic SHIP
- **Tests:** laBarraSigueElOrdenDelEventoConPalomitas, elChipDiceConectadosSobreEsperadosYLaDireccion, elChipCambiaAlConectarseUnJuez, elEncabezadoDicePasoNDe4YPelea, elLogoEsUnDibujoNoTexto
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*' --tests 'com.sigebox.central.ui.inicio.*'`
- **Next step:** prueba: con 3 lugares y 2 jueces conectados el chip dice «2/3 192.168.43.1:8765»

## DSK-101 · Eventos (Inicio) v7: el evento en curso con sus cifras y los anteriores

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · ref: central p.1
- **Depends on:** DSN-010, DSK-100, DSK-094
- **Paths:** central/src/main/java/com/sigebox/central/ui/inicio/InicioScreen.java, central/src/main/java/com/sigebox/central/ui/inicio/InicioQuery.java, central/src/main/resources/com/sigebox/central/v7-inicio.css, central/src/test/java/com/sigebox/central/ui/inicio/InicioV7Test.java, central/src/test/java/com/sigebox/central/ui/inicio/InicioV5Test.java, central/src/test/java/com/sigebox/central/ui/inicio/InicioTest.java, central/src/test/java/com/sigebox/central/ui/ScreensTourTest.java
- **Reads:** central/src/main/java/com/sigebox/central/db/FuncionRepository.java, central/src/main/java/com/sigebox/central/ui/inicio/CarteleraScreen.java, central/src/main/java/com/sigebox/central/ui/terms/TermsScreen.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: la tarjeta «En curso»
  - Barra superior con el logo, «Box Central», «Términos» y «?»; título «EVENTOS», «Abre un evento o crea uno nuevo.» y «+ Nuevo evento» como acción principal (prueba)
  - Tarjeta «En curso» con franja roja: nombre, fecha · rounds · jueces por pelea, y tres cifras de `PeleasDelEvento` (DSK-094): peleas, con resultado y pelea actual (en rojo); abrirla lleva al evento (prueba)
  - «ANTERIORES»: una fila por evento cerrado con nombre, fecha, estado con punto y «Ver cartelera», que abre su cartelera (prueba)
  - Sin evento en curso no se muestra la tarjeta; sin eventos, el estado vacío actual (prueba)
  - Aserciones visuales de `InicioV5Test` que contradiga: se retiran con `uak allow DSK-101 --tests` de zoe, nombradas en el PR
  - Capturas en `.uak-shots/DSK-101/` y design-critic SHIP
- **Tests:** elEventoEnCursoMuestraPeleasCerradasYPeleaActual, losAnterioresListanFechaEstadoYVerCartelera, verCarteleraAbreLaCarteleraDelEvento, sinEventoEnCursoNoHayTarjeta
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.inicio.*'`
- **Next step:** prueba: un evento de 12 peleas con 7 cerradas y la 8 abierta muestra «12», «7» y «8»

## DSK-102 · Evento v7: la puerta del torneo con la siguiente pelea y las peleas del evento

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · spec 012 §A, §E · ref: central p.2
- **Depends on:** DSN-010, DSK-100, DSK-092
- **Paths:** central/src/main/java/com/sigebox/central/ui/funcion/FuncionScreen.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionView.java, central/src/main/resources/com/sigebox/central/v7-evento.css, central/src/test/java/com/sigebox/central/ui/funcion/FuncionV7Test.java, central/src/test/java/com/sigebox/central/ui/funcion/FuncionV5Test.java, central/src/test/java/com/sigebox/central/ui/ScreensTourTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionFlow.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionQuery.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: la tarjeta «Siguiente pelea»
  - Se viste con la referencia el contenido que deja DSK-092 (spec 012 §E), sin cambiar su comportamiento: «PASO 1 DE 4 · EVENTO» con «Reporte del evento» (prueba)
  - Tarjeta «SIGUIENTE PELEA · N DE M» (de `PeleasDelEvento`) con las dos esquinas (cuadro de su color) y «INICIAR PELEA N →» como acción principal, o «Capturar en papel» (prueba)
  - Tarjeta «BASE DEL EVENTO»: rounds, jueces, «Cambiar» y «Cambiarla solo afecta las peleas que no han empezado.» (prueba)
  - Resumen del torneo de DSK-092 (divisiones, sorteadas, bloqueadas, con campeón, sesión en curso) en cifras grandes v7
  - «PELEAS DEL EVENTO» con el conteo por estado; columnas #, División, Roja (franja roja), Azul (franja azul), Estado con punto (Por pelear, Por definir, En vivo, Con resultado, Papel) y ⋯; la siguiente resaltada (prueba)
  - Un evento anterior (cartelera a mano) se ve con la misma tabla; «+ Agregar pelea» y «Saltada» de la referencia solo aparecen ahí (spec 012: los eventos nuevos no tienen cartelera a mano)
  - Aserciones visuales de `FuncionV5Test` que contradiga: se retiran con `uak allow DSK-102 --tests` de zoe, nombradas en el PR; `FuncionTorneoTest`, `FuncionAddRowTest` y `FuncionViewTest` siguen verdes
  - Capturas en `.uak-shots/DSK-102/` y design-critic SHIP
- **Tests:** laSiguientePeleaDiceNDeMYSeIniciaDesdeSuTarjeta, elConteoDeLasPeleasDelEventoPorEstado, cadaFilaLlevaFranjasDeEsquinaYEstadoConPunto, laSiguienteVaResaltada, unEventoAnteriorSeVeConLaMismaTabla
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.funcion.*'`
- **Next step:** prueba: un evento con 12 peleas y 7 con resultado muestra «Siguiente pelea · 8 de 12»

## DSK-103 · Conecta a los jueces v7: una tarjeta por juez, huella en 4 grupos y «Visto hace»

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario, plan.md §Threat model (Spoofing) · ref: central p.3
- **Depends on:** DSN-010, DSK-100, DSK-090
- **Paths:** central/src/main/java/com/sigebox/central/ui/setup/SetupScreen.java, central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/resources/com/sigebox/central/v7-jueces.css, central/src/test/java/com/sigebox/central/ui/setup/SetupV7Test.java, central/src/test/java/com/sigebox/central/ui/setup/SetupScreenTest.java, central/src/test/java/com/sigebox/central/ui/setup/SetupPresenciaTest.java, central/src/test/java/com/sigebox/central/ui/setup/SetupVueltaTest.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/ConsistencyTest.java
- **Reads:** core/src/main/java/com/sigebox/core/protocol/DeviceProof.java, central/src/main/java/com/sigebox/central/ui/setup/QrCode.java, central/src/main/java/com/sigebox/central/server/SeatTokens.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: dashboard · Hero: la tarjeta del juez pendiente
  - «PASO 2 DE 4 · PELEA N · CONECTA A LOS JUECES»; «INICIAR PELEA →» desactivado hasta que todos estén conectados y aprobados (prueba)
  - Tarjeta «DIRECCIÓN PARA LOS JUECES» con `IP : puerto` grande y «Los teléfonos deben estar en el mismo Wi‑Fi que esta laptop.»
  - Una tarjeta por lugar con su estado en ícono sin texto: conectado (iniciales, nombre, «Visto hace N s · huella XXXX·XXXX», «Nuevo código»), pendiente (borde ámbar, nombre, huella en 4 grupos, «Aprobar» y «Rechazar»), sin conectar (QR, «CÓDIGO 592 017», «Nuevo código») (prueba)
  - La huella mostrada es la misma cadena que `DeviceProof.fingerprint` y que muestra el teléfono (prueba)
  - «Visto hace N s» sale de `JudgeHub` (el último mensaje del lugar, `vistos`), expuesto con un método de solo lectura, sin consultas nuevas (prueba)
  - Línea «Falta conectar al Juez N y aprobar al Juez M para iniciar la pelea.» que cambia con el estado (prueba)
  - Capturas en `.uak-shots/DSK-103/` y design-critic SHIP
- **Tests:** cadaLugarTieneSuTarjetaConSuEstado, laHuellaPendienteVaEnCuatroGruposComoEnElTelefono, unJuezConectadoDiceVistoHaceNSegundos, laLineaDiceQueFaltaParaIniciar, iniciarSeHabilitaSoloConTodosAprobados
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.setup.*' --tests 'com.sigebox.central.server.*'`
- **Next step:** prueba: un lugar visto hace 2 s muestra «Visto hace 2 s» con un reloj falso

## DSK-104 · En vivo v7: Roja · Round · Azul y la matriz de tarjetas recibidas

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario, principio 3 · ref: central p.4
- **Depends on:** DSN-010, DSK-100
- **Paths:** central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/main/java/com/sigebox/central/ui/rounds/DescuentosPanel.java, central/src/main/resources/com/sigebox/central/v7-envivo.css, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoV7Test.java, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoCabeTest.java, central/src/main/java/com/sigebox/central/service/RoundService.java, central/src/test/java/com/sigebox/central/ui/LiveRefreshTest.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/ConsistencyTest.java, central/src/test/java/com/sigebox/central/service/RoundServiceTest.java, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoNumeroTest.java
- **Reads:** central/src/main/java/com/sigebox/central/ui/rounds/RoundShortcuts.java, central/src/main/java/com/sigebox/central/service/RoundService.java, central/src/main/java/com/sigebox/central/service/DescuentoService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: dashboard · Hero: ROUND ABIERTO N/M
  - «EN VIVO · PELEA N · PELEA EN CURSO» con «Terminar pelea» (contorno rojo) (prueba)
  - Tres tarjetas: Esquina roja (franja superior roja, nombre, DESCUENTOS con «−1 Round N · motivo» y deshacer, «Aplicar −1 a Roja»), centro «ROUND ABIERTO N/M» con barra segmentada, «CERRAR ROUND N» como acción principal y el atajo `Ctrl ⇧ Enter` dibujado debajo, Esquina azul igual (prueba)
  - «TARJETAS RECIBIDAS · Los puntos aparecen cuando termine la pelea.»: una fila por juez y una columna por round con ícono Enviado, Corregido, Tardío o Calificando, leyenda abajo y «Si cierras sin una tarjeta, se pide escribir AVANZAR.» (prueba)
  - Nunca muestra puntos ni ganador antes del cierre (prueba; las de `RoundsScreenTest` siguen verdes)
  - Capturas en `.uak-shots/DSK-104/` y design-critic SHIP
- **Tests:** tresTarjetasRojaRoundAzul, elAtajoSeVeBajoCerrarRound, laMatrizMuestraEnviadoCorregidoTardioYCalificando, nuncaMuestraPuntosNiGanadorAntesDelCierre
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*'`
- **Next step:** prueba: con el juez 2 calificando el round 2, su celda muestra el ícono «Calificando»

## DSK-105 · Resultado v7: banner del ganador, tabla R/A y exportar junto

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario, principio 2 · ref: central p.5
- **Depends on:** DSN-010, DSK-100, DSK-091
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/ResultStepScreen.java, central/src/main/java/com/sigebox/central/ui/result/ResultTable.java, central/src/main/java/com/sigebox/central/ui/result/Exportar.java, central/src/main/resources/com/sigebox/central/v7-resultado.css, central/src/test/java/com/sigebox/central/ui/result/ResultadoV7Test.java, central/src/test/java/com/sigebox/central/ui/result/ResultV5Test.java, central/src/test/java/com/sigebox/central/ui/result/ResultStepScreenTest.java, central/src/test/java/com/sigebox/central/ui/result/ResultadoTorneoTest.java, central/src/test/java/com/sigebox/central/ui/ConsistencyTest.java, central/src/test/java/com/sigebox/central/ui/ScreensTourTest.java, central/src/test/java/com/sigebox/central/ui/LiveRefreshTest.java, central/src/test/java/com/sigebox/central/it/EventoTorneoTest.java
- **Reads:** core/src/main/java/com/sigebox/core/scoring/ResultCalculator.java, central/src/main/java/com/sigebox/central/service/ResultService.java, central/src/main/java/com/sigebox/central/ui/result/DesempatePanel.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: detail · Hero: el banner del resultado
  - «PASO 4 DE 4 · PELEA N · ● Listo para cerrar», grupo de exportar (descarga · PDF · CSV · Excel) y «CERRAR PELEA N» (prueba)
  - Banner «RESULTADO FINAL · GANA ROJA» en el color de la esquina ganadora, con «X vence a Y por <método>» y el marcador de jueces «2:1»; con desempate, lo dice; con empate sin desempate, banner marino sin ganador (prueba)
  - «TARJETAS DE LOS JUECES» con «✓ Tarjetas finales firmadas: N de M»; columnas R/A por round, Desc., Total R/A y Ganador con punto; todos los números salen de `core` (prueba)
  - Después de cerrar, la acción y el pie son los de DSK-091 (spec 012 §D): «Iniciar pelea N» con la siguiente pelea del evento, Sesiones para capturar en papel, o el Reporte del evento
  - Aserciones visuales de `ResultV5Test` que contradiga: se retiran con `uak allow DSK-105 --tests` de zoe, nombradas en el PR
  - Capturas en `.uak-shots/DSK-105/` y design-critic SHIP
- **Tests:** elBannerVaEnElColorDelGanadorConElMarcador, laTablaTieneRAPorRoundDescuentosYTotales, diceTarjetasFinalesFirmadasNDeM, pdfCsvYExcelVanJuntos, empateSinDesempateNoPintaGanador
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** prueba: la pelea de referencia (dividida 2–1 Roja) pinta el banner con `-sg7-rojo` y «2:1»

## DSK-106 · PDF, CSV y Excel con la marca v7

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario (PDF y reportes) · DSK-068
- **Depends on:** DSN-011, DSK-099, DSK-096
- **Paths:** central/src/main/java/com/sigebox/central/export/HojaMembretada.java, central/src/main/java/com/sigebox/central/export/SvgLogo.java, central/src/test/java/com/sigebox/central/export/MarcaV7Test.java, central/src/main/java/com/sigebox/central/export/ExportService.java, central/src/main/java/com/sigebox/central/export/ReporteSesion.java, central/src/main/java/com/sigebox/central/export/ReporteLlave.java, central/src/test/java/com/sigebox/central/export/ExportServiceTest.java, central/src/test/java/com/sigebox/central/export/XlsxExportTest.java
- **Reads:** central/src/main/java/com/sigebox/central/export/ReporteEvento.java, central/src/main/java/com/sigebox/central/export/ReporteSesion.java, central/src/main/java/com/sigebox/central/export/ReporteLlave.java, docs/design/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: detail · Hero: el encabezado del PDF
  - La hoja membretada usa el logo SIGEBOX v7, desvanecido, y el encabezado en marino; las esquinas en Rojo y Azul de la marca (prueba)
  - Los reportes existentes siguen pasando sus pruebas; si alguna fija el logo anterior, se retira con `uak allow DSK-106 --tests` de zoe, nombrada en el PR
- **Tests:** laHojaMembretadaLlevaElLogoV7, losPdfUsanMarinoYLosColoresDeEsquina
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba: `SvgLogo` dibuja el ring con el punto rojo y el azul

## DSK-107 · Divisiones v7: cifras del torneo, filtros por rama, barra de avance y menú ⋯ con Desbloquear

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · spec 012 §G · ref: torneo p.1
- **Depends on:** DSN-010, DSK-100, DSK-097
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/TorneoQuery.java, central/src/main/resources/com/sigebox/central/v7-divisiones.css, central/src/test/java/com/sigebox/central/ui/torneo/DivisionesV7Test.java, central/src/test/java/com/sigebox/central/ui/torneo/DivisionesScreenTest.java, central/src/test/java/com/sigebox/central/ui/torneo/ConcentradoScreenTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: las cuatro cifras
  - «TORNEO · CONCENTRADO › DIVISIONES» con «Avance del evento» (descarga) y «+ Nueva división» como acción principal (prueba)
  - Cuatro cifras: divisiones, inscritos, llaves bloqueadas y campeones (en rojo) (prueba)
  - Buscador «Buscar división o inscrito» y filtros Todas · Varonil · Femenil · Sin sortear; En curso y Terminadas se conservan detrás (las usan las pruebas actuales) (prueba)
  - Columnas División (con «Llave de N»), Inscritos, Estado con punto (En curso, Bloqueada, Sorteada, Sin sortear, Terminada), Avance (barra con «N de M · ronda», «Falta bloquear», «Campeón: nombre») y ⋯ con Ver llave, Ver inscritos, Descargar llave y «Desbloquear llave…» (prueba)
  - «Desbloquear llave…» abre el mismo diálogo de DSK-097 (confirmación, motivo obligatorio, bitácora) para esa división; si un combate ya tiene resultado o pelea en vivo, la entrada está desactivada con su motivo (prueba)
  - `DivisionesScreenTest`, `DivisionesLlaveTest` y `LlaveDesbloquearTest` siguen verdes sin tocarlos
  - Capturas en `.uak-shots/DSK-107/` y design-critic SHIP
- **Tests:** lasCuatroCifrasCuentanDivisionesInscritosBloqueadasYCampeones, filtrarPorVaronilMuestraSoloEsaRama, elAvanceEsUnaBarraConNDeMYLaRonda, elMenuTraeVerLlaveInscritosDescargarYDesbloquear, desbloquearDesdeElMenuUsaElDialogoDeLaLlave
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: 3 divisiones con 1 campeón muestran «3» y «1» en sus cifras

## DSK-108 · Llave v7: línea de bloqueo, insignias de método y combate seleccionado

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · ref: torneo p.2
- **Depends on:** DSN-010, DSK-100, DSK-098
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveView.java, central/src/main/resources/com/sigebox/central/v7-llave.css, central/src/test/java/com/sigebox/central/ui/torneo/LlaveV7Test.java, central/src/test/java/com/sigebox/central/ui/torneo/DivisionesLlaveTest.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveScreenTest.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveViewTest.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveEnVivoTest.java, central/src/test/java/com/sigebox/central/ui/torneo/ConcentradoScreenTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/db/LlaveRepository.java, core/src/main/java/com/sigebox/core/torneo/Avance.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: map + panel · Hero: la llave
  - «← Divisiones», título de la división y, si está bloqueada, «🔒 Bloqueada el <fecha, hora> · sorteo N · motivo» desde `bloqueada_ms`, `numero_sorteo` y `motivo_bloqueo` (prueba)
  - Zoom − / + y «Mover de lugar» arriba a la derecha (comportamiento actual)
  - Columnas Cuartos · Semifinal · Final · Campeón; cada combate con título e insignia (WP 3:0, RSC R2, WP 2:1 · papel, WO, En vivo en rojo, Por pelear, Por definir), franja roja y azul, club bajo el nombre y ✓ en el ganador; el campeón en curso con el trofeo (prueba)
  - Barra inferior «COMBATE SELECCIONADO · ronda N · A VS B» con «PELEAR EN VIVO» (acción principal) y «Capturar resultado de papel» (prueba; `LlaveScreenTest` y `LlaveViewTest` siguen verdes)
  - Capturas en `.uak-shots/DSK-108/` y design-critic SHIP
- **Tests:** laLineaDeBloqueoDiceFechaSorteoYMotivo, cadaCombateLlevaSuInsigniaDeMetodo, elGanadorLlevaPalomitaYSuFranja, laBarraDelSeleccionadoOfrecePelearYCapturarPapel
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: una llave bloqueada el 18 dic a las 10:42 en el sorteo 3 muestra esa línea

## DSK-109 · Sesiones v7: tarjeta por sesión, resultado en el color del ganador e insignia de papel

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · ref: torneo p.3
- **Depends on:** DSN-010, DSK-100
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/SesionesScreen.java, central/src/main/resources/com/sigebox/central/v7-sesiones.css, central/src/test/java/com/sigebox/central/ui/torneo/SesionesV7Test.java, central/src/test/java/com/sigebox/central/ui/torneo/SesionesScreenTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/SesionService.java, central/src/main/java/com/sigebox/central/export/ReporteSesion.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: la tabla de la sesión
  - «TORNEO · SESIONES» y «La sesión 1 reúne la primera ronda…; la 2, la segunda. Reordena con Alt + flecha.» (prueba)
  - Una tarjeta por sesión: número, «Sesión N · <ronda> · N de M con resultado», y descarga · PDF · Excel (prueba)
  - Tabla #, División abreviada («Var · Juv · 60 kg»), Roja y Azul con franja y club, Resultado: «Gana Roja · WP 3:0» en el color del ganador, insignia «papel», «● En vivo», «● Por pelear», «Por definir» con «Espera el resultado que define esta esquina» (prueba)
  - Alt + flecha sigue reordenando (prueba actual de `SesionesScreenTest` verde)
  - Capturas en `.uak-shots/DSK-109/` y design-critic SHIP
- **Tests:** cadaSesionDiceNDeMConResultado, elResultadoVaEnElColorDelGanadorConMetodo, elResultadoDePapelLlevaSuInsignia, unaEsquinaPorDefinirExplicaQueEspera
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: una sesión de 5 combates con 3 resultados dice «3 de 5 con resultado»

## DSK-110 · Club de cada esquina en En vivo y en los mensajes al teléfono

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** ADR 0009 · docs/specs/013-rediseno-v7/spec.md §Inventario (club) · spec 012 (toda pelea del evento es un combate del torneo) · ref: central p.4
- **Depends on:** CORE-018, DSK-103, DSK-104
- **Paths:** central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/java/com/sigebox/central/service/RoundService.java, central/src/main/java/com/sigebox/central/ui/rounds/DescuentosPanel.java, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/test/java/com/sigebox/central/server/JudgeHubClubTest.java, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoClubTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/main/java/com/sigebox/central/db/PeleadorRepository.java, central/src/main/java/com/sigebox/central/service/CombateService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: dashboard · Hero: ROUND ABIERTO N/M
  - El club de cada esquina sale de `peleador.club` del combate de la pelea; un evento anterior (cartelera a mano) no tiene club y no lo manda. Sin migración (prueba)
  - `JudgeHub` manda `redClub` y `blueClub` en JOIN_APPROVED, STATE y NEXT_FIGHT cuando existen (prueba con conexión falsa)
  - En vivo muestra el club bajo cada nombre (prueba)
- **Tests:** elClubSaleDelPeleadorDelCombate, unEventoAnteriorNoMandaClub, elHubMandaElClubEnLosTresMensajes, enVivoMuestraElClubBajoElNombre
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.central.ui.rounds.*'`
- **Next step:** prueba: una pelea de un combate con Roja de «Club Tlalpan» manda `redClub` en NEXT_FIGHT

## QA-015 · Recorrido v7: capturas de las 17 pantallas contra las referencias y DESIGN.md enlaza la guía

- **Type:** qa
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Acceptance (capturas) · plan.md §Rollout
- **Depends on:** AND-046, AND-047, AND-048, AND-049, AND-050, AND-051, AND-052, AND-053, DSK-101, DSK-102, DSK-103, DSK-104, DSK-105, DSK-107, DSK-108, DSK-109, QA-014
- **Paths:** central/src/test/java/com/sigebox/central/ui/V7Recorrido.java, android/app/src/test/java/com/sigebox/juez/shots/V7Recorrido.java, docs/specs/013-rediseno-v7/recorrido.md, docs/DESIGN.md
- **Reads:** central/src/test/java/com/sigebox/central/ui/ScreenshotHarness.java, android/app/src/test/java/com/sigebox/juez/shots/ScreenshotHarness.java, docs/specs/013-rediseno-v7/referencias/, docs/design/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con `SIGEBOX_SCREENSHOTS` puesto, un recorrido por app guarda una captura por pantalla de las referencias (8 del juez, 5 de la central, 3 de torneo, más la marca en la barra), en claro y oscuro; sin la variable se salta (prueba)
  - `recorrido.md`: una fila por pantalla con su página de referencia, la captura y lo que difiere; lo que difiere por la spec 012 se anota como decidido; cada otra diferencia es una tarea nueva (`uak followup`) o una nota aceptada por cris o zoe
  - `docs/DESIGN.md` gana §15 «v7» que enlaza `docs/design/v7.md` y marca la v5 y la v6 como historia
  - design-critic revisa el recorrido completo contra `docs/design/v7.md` y las referencias: SHIP
- **Tests:** elRecorridoDelJuezGuardaOchoPantallas, elRecorridoDeLaCentralGuardaOchoPantallas, sinLaVariableSeSalta
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.V7Recorrido' && android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.shots.V7Recorrido'`
- **Next step:** prueba: `V7Recorrido` sin `SIGEBOX_SCREENSHOTS` se salta sin fallar


## DSK-111 · El reporte de un torneo se saca desde Evento y la Bitácora numera las peleas en papel

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/012-evento-torneo/spec.md §E y §F · una sola tarea: son los hallazgos de QA-014, pequeños y ligados
- **Depends on:** DSK-100
- **Paths:** central/src/main/java/com/sigebox/central/ui/funcion/FuncionScreen.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/ui/log/LogQuery.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/test/java/com/sigebox/central/ui/funcion/FuncionTorneoTest.java, central/src/test/java/com/sigebox/central/ui/log/LogEventoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/ui/result/ReporteDelEvento.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - En la app, el reporte de un evento con torneo ya resuelto se genera y no dice «El evento no tiene peleas»: `ReporteDelEvento.conTorneo` conectado en `App`, probado sobre el método que usa la ventana (prueba)
  - Con todas las peleas resueltas, la puerta del torneo en Evento ofrece «Reporte del evento» (prueba)
  - Un resultado capturado en papel sale en la Bitácora como «Pelea N · Roja vs Azul», con el mismo número que en Sesiones, no como «(sin pelea)» (prueba)
  - Un evento anterior, con cartelera, sigue igual
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.funcion.*' --tests 'com.sigebox.central.ui.log.*'`
- **Next step:** prueba: papel en un combate cuyo id no es su número sale «Pelea N · Roja vs Azul» en la Bitácora

## DSK-112 · Divisiones nombra «Desbloquear sorteo» igual que la Llave

- **Type:** fix
- **Priority:** P2
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7/spec.md §Inventario · decisión de cris (21/12): «Desbloquear sorteo es lo mejor» · menor que dejó el design-critic en DSK-107
- **Depends on:** DSK-107
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/test/java/com/sigebox/central/ui/torneo/DivisionesV7Test.java, docs/specs/013-rediseno-v7/spec.md, docs/specs/013-rediseno-v7/plan.md
- **Reads:** central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/test/java/com/sigebox/central/ui/torneo/DivisionesScreenTest.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveDesbloquearTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - La entrada del menú ⋯ de Divisiones dice «Desbloquear sorteo» (sin «llave…»), igual que la Llave y que la nota «Ábrela y usa ⋯ › Desbloquear sorteo» (prueba)
  - Sigue abriendo el mismo diálogo de DSK-097, y sigue desactivada con su motivo si no se puede desbloquear (las pruebas actuales)
  - Solo cambia el valor de la constante `DESBLOQUEAR` en `DivisionesV7Test` (línea 74); ninguna otra aserción de `DivisionesV7Test` cambia; `DivisionesScreenTest`, `DivisionesLlaveTest` y `LlaveDesbloquearTest` siguen verdes sin tocarlos
  - `spec.md` y `plan.md` de 013 nombran «Desbloquear sorteo» donde decían «Desbloquear llave…» (solo ese texto)
- **Tests:** elMenuDeDivisionesNombraLaAccionComoLaLlave
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** cris corre `uak allow DSK-112 --tests`; luego cambiar `DESBLOQUEAR` en `DivisionesV7Test.java:74` a «Desbloquear sorteo» (rojo) y la constante en `DivisionesScreen.java:61` (verde)

## DSK-113 · ThemeToggleTest deja el tema como lo encontró

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.1 d
- **Rubric / Spec:** docs/specs/013-rediseno-v7 · prueba que falla en una Mac con apariencia oscura
- **Depends on:** DSK-100
- **Paths:** central/src/test/java/com/sigebox/central/ui/theme/ThemeToggleTest.java
- **Reads:** central/src/main/java/com/sigebox/central/ui/theme/Theme.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con el sistema en oscuro, `ThemeToggleTest` seguido de `SesionesV7Test` pasa: el tema queda como estaba antes de la prueba (prueba)
  - Las aserciones que ya existen no cambian
- **Tests:** elTemaQuedaComoEstabaAlTerminar
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*' --tests 'com.sigebox.central.ui.torneo.SesionesV7Test'`
- **Next step:** prueba: empezar en el modo contrario al del sistema, correr la prueba existente y comprobar que el modo no cambió

## DSK-114 · El sorteo acomoda las peleas una por una, con zoom, hasta 5 s cada una

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos (cambia el límite de 4 s de la animación) · petición de cris del 22/12: «que se vea 1x1 como se acomoda cada pelea, no todas de golpe, incluso que juegue con el zoom, puede tardar hasta 5 segundos por pelea»
- **Depends on:** DSK-108
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/SorteoAnimacion.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveView.java, central/src/test/java/com/sigebox/central/ui/torneo/SorteoAnimacionTest.java, central/src/test/java/com/sigebox/central/ui/torneo/SorteoUnoPorUnoTest.java, docs/specs/011-torneos/spec.md
- **Reads:** central/src/main/java/com/sigebox/central/ui/theme/Motion.java, central/src/main/java/com/sigebox/central/ui/theme/Theme.java, docs/design/v7.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Las peleas se acomodan de una en una, en el orden de la llave: mientras se acomoda la pelea k, las peleas k+1 en adelante todavía no tienen sus dos nombres en su caja (prueba)
  - Cada pelea tarda entre 3 y 5 s en acomodarse; la duración total es la suma por pelea, sin el tope de 4 s de antes (prueba)
  - La cámara se acerca a la caja de la pelea que se acomoda (escala mayor que 1, centrada en esa caja) y al terminar la animación la llave queda en su escala y posición normales (prueba)
  - El botón para saltar sigue a la vista todo el tiempo: deja el acomodo final al momento, con la escala normal, y avisa una sola vez (prueba)
  - Con movimiento reducido no hay animación ni zoom: dura 0 ms y todo queda en su lugar (prueba)
  - La línea de «Non-functional» de la spec 011 dice el nuevo tiempo: hasta 5 s por pelea, se puede saltar, sin animación con movimiento reducido
- **Tests:** lasPeleasSeAcomodanDeUnaEnUna, cadaPeleaTardaEntre3y5Segundos, laCamaraSeAcercaALaPeleaQueSeAcomodaYVuelveAlFinal, saltarDejaElAcomodoFinalConLaEscalaNormal
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: `SorteoUnoPorUnoTest` con una llave de 8 que avanza el `Timeline` a mitad de la segunda pelea; `duraCuatroSegundosOMenosParaCualquierN` de `SorteoAnimacionTest` contradice el pedido y necesita `allow --tests` de cris

## DSK-115 · Modales dentro de la misma ventana: componente y pantallas de torneo

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/design/v7.md · petición de cris del 22/12: las ventanas que se abren aparte (por ejemplo mover de lugar una pelea) estorban; deben ser modales chicos que se abren ahí mismo
- **Depends on:** DSK-108, DSK-109
- **Paths:** central/src/main/java/com/sigebox/central/ui/theme/Modal.java, central/src/main/java/com/sigebox/central/ui/theme/Theme.java, central/src/main/resources/com/sigebox/central/v7-evento.css, central/src/main/java/com/sigebox/central/ui/torneo/MoverLugarDialog.java, central/src/main/java/com/sigebox/central/ui/torneo/ResultadoPapelDialog.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/TorneoQuery.java, central/src/main/java/com/sigebox/central/ui/torneo/SesionesScreen.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionScreen.java, central/src/test/java/com/sigebox/central/ui/theme/ModalTest.java, central/src/test/java/com/sigebox/central/ui/torneo/ModalesTorneoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/ui/theme/Motion.java, central/src/main/java/com/sigebox/central/ui/theme/Ui.java, docs/design/v7.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - `Modal` abre el contenido encima de la pantalla actual, en la misma ventana: un velo oscuro cubre la pantalla y no se crea ninguna ventana nueva (prueba)
  - El modal mide como mucho 560 px de ancho y no ocupa más del 80 % del alto de la ventana; si el contenido no cabe, se desplaza por dentro (prueba)
  - Esc o clic en el velo cancela sin cambios; Enter acepta la acción principal; el foco empieza en el primer campo y no sale del modal mientras está abierto (prueba)
  - Mover de lugar, resultado en papel, anular, desbloquear sorteo, las preguntas de `TorneoQuery`, el papel de Sesiones y agregar o editar pelea en Función usan `Modal` (prueba)
  - Quien llama recibe la misma respuesta que antes (lo elegido o vacío al cancelar), así que la lógica de cada pantalla no cambia (prueba)
  - Con movimiento reducido el modal aparece sin animación
- **Tests:** elModalSeAbreEnLaMismaVentanaSinCrearOtra, elModalMideComoMucho560DeAncho, escOElVeloCancelanSinCambios, moverLugarAbreUnModalEnLaMismaVentana, resultadoEnPapelAbreUnModalEnLaMismaVentana
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*' --tests 'com.sigebox.central.ui.torneo.*' --tests 'com.sigebox.central.ui.funcion.*'`
- **Next step:** prueba: `ModalTest` cuenta las ventanas abiertas (`Window.getWindows()`) antes y después de abrir; para no cambiar a quien llama, `Modal` puede esperar la respuesta con un bucle de eventos anidado (`Platform.enterNestedEventLoop`)

## DSK-116 · Modales dentro de la misma ventana: En vivo, cierre de round, terminar y resultado

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/design/v7.md · petición de cris del 22/12 (segunda parte de DSK-115)
- **Depends on:** DSK-115, DSK-110
- **Paths:** central/src/main/java/com/sigebox/central/ui/theme/Modal.java, central/src/main/java/com/sigebox/central/ui/rounds/Confirmacion.java, central/src/main/java/com/sigebox/central/ui/rounds/DescuentosPanel.java, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/main/java/com/sigebox/central/ui/termination/TerminationScreen.java, central/src/main/java/com/sigebox/central/ui/termination/TerminarEnVivo.java, central/src/main/java/com/sigebox/central/ui/result/DesempatePanel.java, central/src/main/java/com/sigebox/central/ui/result/ResultStepScreen.java, central/src/test/java/com/sigebox/central/ui/rounds/ModalesEnVivoTest.java, central/src/test/java/com/sigebox/central/ui/termination/ModalesTerminarTest.java, central/src/test/java/com/sigebox/central/ui/result/ModalesResultadoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/ui/theme/Modal.java, docs/design/v7.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cerrar un round (con o sin jueces), escribir la palabra de cierre, el round y el motivo de un descuento, terminar la pelea, el desempate y el paso de resultado de `ResultStepScreen` se abren con `Modal`, en la misma ventana (prueba)
  - Ninguna de esas acciones crea una ventana nueva (prueba)
  - Quien llama recibe la misma respuesta que antes, así que cerrar rounds, descuentos y terminar siguen igual (prueba)
  - La ventana de resultado para proyectar (`ResultScreen`) sigue siendo una ventana aparte: no cambia
  - Las confirmaciones que no piden escribir nada (cerrar round sin jueces, terminar, cerrar pelea, desempate) usan el modo seguro de `Modal`: Enter no acepta, el foco empieza en la opción segura y esta conserva su texto («Esperar», «Volver», «Seguir revisando») (prueba; decisión de cris del 22/12)
- **Tests:** cerrarRoundConfirmaEnUnModalDeLaMismaVentana, elDescuentoPideRoundYMotivoEnModales, terminarLaPeleaConfirmaEnUnModalDeLaMismaVentana
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*' --tests 'com.sigebox.central.ui.termination.*' --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** prueba: `ModalesEnVivoTest` cuenta las ventanas abiertas al cerrar un round; espera a que DSK-110 suelte `RoundsScreen.java` y `DescuentosPanel.java`

## DSK-117 · El sorteo separa a los de la misma alcaldía o club y solo los cruza pronto si no hay otra opción

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/011-torneos (deja de estar fuera de alcance «Separar por club en el sorteo») · petición de cris del 22/12: «que los de Venustiano Carranza se eviten, que se busque que estén separados, pero si no hay opción pues sí que se enfrenten»
- **Depends on:** DSK-108
- **Paths:** core/src/main/java/com/sigebox/core/torneo/Sorteo.java, core/src/test/java/com/sigebox/core/torneo/SorteoSeparaClubTest.java, central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/test/java/com/sigebox/central/service/SorteoPorClubTest.java, docs/adr/0010-sorteo-separa-por-club.md
- **Reads:** core/src/main/java/com/sigebox/core/torneo/Acomodo.java, core/src/main/java/com/sigebox/core/torneo/Llave.java, core/src/test/java/com/sigebox/core/torneo/SorteoTest.java, docs/adr/0007-torneos.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Dos inscritos de la misma alcaldía o club quedan en mitades opuestas de la llave: solo se pueden cruzar en la final (prueba)
  - Con hasta 4 de la misma alcaldía o club en una llave de 8 o más, cada uno queda en un cuarto distinto; en general, el acomodo reparte a los de un mismo club en bloques distintos para que se crucen lo más tarde posible (prueba)
  - Cuando no se pueden separar (por ejemplo, 5 de la misma alcaldía en una llave de 8), el sorteo se hace igual y el número de cruces entre ellos en la primera ronda es el mínimo posible; se comprueba contra todos los acomodos en llaves chicas (prueba)
  - Los lugares libres (pases directos) también se reparten: no le tocan todos a la misma alcaldía si se puede evitar (prueba)
  - La alcaldía o club se compara sin distinguir mayúsculas, acentos ni espacios de más: «Venustiano Carranza» y «VENUSTIANO  CARRANZA» son la misma (prueba)
  - Misma lista, mismos clubes y misma semilla dan el mismo acomodo en cualquier máquina; inscritos sin club no se separan entre sí (prueba)
  - `TorneoService` sortea con el club de cada inscrito; mover de lugar a mano (`intercambiar`) sigue igual y no aplica la regla (prueba)
  - ADR 0010 deja escrita la regla y que reemplaza la línea «Separar por club en el sorteo» de lo que estaba fuera de alcance en la spec 011
- **Tests:** dosDelMismoClubQuedanEnMitadesOpuestas, hastaCuatroDelMismoClubQuedanEnCuartosDistintos, siNoSePuedenSepararSeCruzanLoMenosPosible, elClubSeComparaSinMayusculasNiAcentos, mismaSemillaYMismosClubesDanElMismoAcomodo, elServicioSorteaConElClubDeCadaInscrito
- **Verify:** `core/gradlew -p core build && central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: `SorteoSeparaClubTest` con 8 lugares y dos de «Venustiano Carranza»; es cambio en `core`, así que antes de empujar va el mensaje de contrato `uak msg impact:DSK-117 --kind contract` (la firma vieja de `sortear` se queda para quien no tenga clubes)

## DSK-118 · El PDF de la llave con un solo inscrito dice quién es el campeón

- **Type:** bug
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/011-torneos §F.2 · reporte de cris del 22/12: con un solo inscrito, el PDF de la llave sale en blanco y no dice que es el campeón
- **Depends on:** DSK-111
- **Paths:** central/src/main/java/com/sigebox/central/export/ReporteLlave.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/test/java/com/sigebox/central/export/ReporteLlaveUnInscritoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/export/HojaMembretada.java, core/src/main/java/com/sigebox/core/torneo/Llave.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con una división de un solo inscrito, el PDF de la llave que se descarga desde Divisiones dice «Campeón: NOMBRE» y explica que fue el único inscrito y no hubo combates (prueba)
  - Ese PDF no trae una tabla de combates vacía: en su lugar va el renglón del campeón con su club (prueba)
  - El Excel de la misma llave dice lo mismo (prueba)
  - Con dos o más inscritos, el PDF y el Excel no cambian (prueba)
  - Se encuentra y se escribe en el PR por qué salía en blanco (por ejemplo, si el campeón llegaba nulo o si la vista de la llave no existía sin sorteo)
- **Tests:** conUnSoloInscritoElPdfDiceQuienEsElCampeon, conUnSoloInscritoNoHayTablaVacia, conUnSoloInscritoElExcelDiceElCampeon
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*' --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: armar una división de 1 inscrito con `TorneoService`, generar el reporte con `DivisionesScreen.llaveDe` y leer el texto del PDF

## DSK-119 · En el PDF de la llave, las celdas de la esquina roja y la azul van en sus colores

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/design/v7.md (rojo y azul de la marca) · pedido de cris del 22/12: «que el fondo de las celdas de quién es esquina roja y esquina azul estén en esos colores, porque la tabla está muy plana»
- **Depends on:** DSK-118
- **Paths:** central/src/main/java/com/sigebox/central/export/ReporteLlave.java, central/src/test/java/com/sigebox/central/export/ReporteLlaveColoresTest.java
- **Reads:** central/src/main/java/com/sigebox/central/export/HojaMembretada.java, central/src/main/java/com/sigebox/central/export/ReporteSesion.java, docs/design/v7.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - En la tabla de combates del PDF de la llave, la cabecera «Roja» va en el rojo de la marca (`HojaMembretada.ROJO`) y la cabecera «Azul» en el azul (`HojaMembretada.AZUL`), con texto blanco (prueba)
  - Cada celda de la columna Roja tiene fondo rojo claro (`ROJO_SUAVE`) y cada celda de la columna Azul, fondo azul claro (`AZUL_SUAVE`), con texto oscuro que se lee también impreso en blanco y negro (prueba)
  - Las columnas Ronda, Combate y Resultado no cambian de color (prueba)
  - Los combates que aún no tienen peleador («Por definir») conservan el color de su esquina (prueba)
  - Captura del PDF en `.uak-shots/DSK-119/` para el crítico
- **Tests:** laCabeceraRojaYAzulVanEnSusColores, lasCeldasDeCadaEsquinaTienenSuFondoClaro, lasDemasColumnasNoCambian
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba: `ReporteLlave.tabla` con dos renglones y leer `getBackgroundColor()` de cada `PdfPCell` de la tabla


## DSK-120 · El sorteo tarda 10 s por pelea

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/011-torneos (seguimiento de DSK-114) · pedido de cris del 22/12: «la animación con el zoom ya está bien, solo que en lugar de 5 segundos, necesito que sean 10 segundos por cada pelea que se sortea»
- **Depends on:** DSK-114
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/SorteoAnimacion.java, central/src/test/java/com/sigebox/central/ui/torneo/SorteoUnoPorUnoTest.java, central/src/test/java/com/sigebox/central/ui/torneo/SorteoDiezSegundosTest.java, docs/specs/011-torneos/spec.md
- **Reads:** central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Cada pelea tarda 10 s en acomodarse; la duración total es 10 s por cruce, sin tope, y 0 ms sin cruces (prueba)
  - Las fases de cada pelea (acercar la cámara, llegar el primer nombre, el segundo, formarse el cruce y volver) conservan su proporción de DSK-114: el acomodo se ve igual, solo más lento (prueba)
  - Saltar, el zoom y el movimiento reducido siguen igual que en DSK-114 (las pruebas de `SorteoUnoPorUnoTest` siguen en verde)
  - La línea de «Non-functional» de la spec 011 dice 10 s por pelea
- **Tests:** cadaPeleaTardaDiezSegundos, lasFasesConservanSuProporcion
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba nueva `SorteoDiezSegundosTest`; `cadaPeleaTardaEntre3y5Segundos` de `SorteoUnoPorUnoTest` contradice el pedido y necesita `allow --tests` de cris

## DSK-123 · Pulido v7 de la central: fondo, Montserrat y restos de estilo anterior

- **Type:** feature
- **Priority:** P2
- **Estimate:** 1 d
- **Rubric / Spec:** docs/design/v7.md §2.1, §3, §4.1, §5.15, §5.16 · docs/specs/013-rediseno-v7/recorrido.md (QA-015: diferencias de aspecto de central p1–p5) · aprobado por cris el 22/12 («apruebo esas tareas»)
- **Depends on:** DSK-115
- **Paths:** central/src/main/resources/com/sigebox/central/app.css, central/src/main/resources/com/sigebox/central/light.css, central/src/main/resources/com/sigebox/central/dark.css, central/src/main/resources/com/sigebox/central/v7.css, central/src/main/resources/com/sigebox/central/v7-shell.css, central/src/main/resources/com/sigebox/central/v7-inicio.css, central/src/main/resources/com/sigebox/central/v7-evento.css, central/src/main/resources/com/sigebox/central/v7-jueces.css, central/src/main/resources/com/sigebox/central/v7-resultado.css, central/src/main/java/com/sigebox/central/ui/theme/SideNav.java, central/src/test/java/com/sigebox/central/ui/theme/PulidoV7CentralTest.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionScreen.java
- **Reads:** docs/design/v7.md, docs/specs/013-rediseno-v7/recorrido.md, central/src/main/java/com/sigebox/central/ui/theme/Ui.java, central/src/main/java/com/sigebox/central/ui/theme/Theme.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: shell · Hero: el fondo Niebla (claro) y Marino (oscuro) detrás de todas las pantallas de la central y del torneo (§2.1, token `-sg7-fondo`) (prueba)
  - Los textos de la central (cuerpo, apoyo, botones, banner «Qué sigue», títulos «JUEZ N») van en Montserrat; no queda Inter ni Barlow Condensed en las pantallas v7 (prueba)
  - El banner «Qué sigue» tiene un solo estilo v7 en todas las pantallas (el de Resultado y torneo), sin el gris o negro anterior (prueba)
  - Avatares con iniciales en el estilo v7 (§5.16), sin el negro y dorado anterior; botones secundarios con contorno marino v7 y sin el café u oliva en oscuro (prueba)
  - «BOX» de la marca en la barra usa `rojo-esquina` en los dos temas (§4.1: 5,62:1 en oscuro) (prueba)
  - «Aprobar» en oscuro se distingue de su tarjeta (borde o fondo con contraste ≥ 3:1 contra la tarjeta) (prueba)
  - Inicio: la franja «En curso» en marino (receta 9) y el evento anterior con «N de M peleas» (§7)
  - Evento: sin el hueco sobre la tabla de peleas; Resultado: las cifras de cada round en el token de texto (`-sg7-texto`: marino en claro, claro en oscuro), no en rojo y azul (como la referencia p5)
  - Las pruebas existentes que fijen la fuente o el estilo anterior necesitan `allow --tests` de cris; repórtalas antes de cambiarlas
  - Capturas en claro y oscuro de las cinco pantallas de la central y de Divisiones, y design-critic SHIP
- **Tests:** elFondoDeLaAppEsNieblaOMarino, losTextosDeLaCentralVanEnMontserrat, elQueSigueTieneUnSoloEstiloV7, laMarcaEnOscuroUsaRojoEsquina, aprobarEnOscuroSeDistingueDeSuTarjeta, lasCifrasDeLosRoundsVanEnMarino
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.*'`
- **Next step:** prueba: `PulidoV7CentralTest` abre Evento en oscuro y lee el fondo de la raíz y la familia de fuente de un `Label` de apoyo

## DSK-121 · En vivo a 1100×700 con cinco jueces: todo a la vista y columnas en una línea

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/design/v7.md §En vivo, §5.15 · docs/specs/013-rediseno-v7/recorrido.md (QA-015: central p4, P1 discutible) · aprobado por cris el 22/12
- **Depends on:** DSK-116
- **Paths:** central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/main/java/com/sigebox/central/ui/rounds/DescuentosPanel.java, central/src/main/resources/com/sigebox/central/v7-envivo.css, central/src/main/resources/com/sigebox/central/v5-envivo.css, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoAjusteTest.java, central/src/test/java/com/sigebox/central/ui/rounds/RoundsScreenTest.java, central/src/test/java/com/sigebox/central/ui/rounds/RoundsGateTest.java, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoV7Test.java, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoCabeTest.java
- **Reads:** docs/design/v7.md, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoCabeTest.java, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoClubTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: dashboard · Hero: ROUND ABIERTO N/M
  - A 1100×700 con cinco jueces se ven las cinco filas de la matriz, «Cerrar round» y el conteo «N/5» sin desplazar (prueba)
  - La columna de estado de cada juez va en una línea (punto y texto juntos), sin partirse en tres (prueba)
  - La cifra del round mide 44 px si cabe a 1100×700; si no cabe, queda en el mayor tamaño que quepa y la prueba lo fija (prueba)
  - «Terminar pelea» no va en rojo (§5.15: el rojo es de la acción principal); «Aplicar −1» sin la barra vertical delante del texto; el atajo dice «Shift» y no «↑» (prueba)
  - El club usa `-sg7-texto-2`, muestra el nombre completo en un tooltip si se corta, y un nombre de dos líneas no desalinea las dos tarjetas (prueba)
  - «CERRAR ROUND N» en mayúsculas (§3.2); las pruebas existentes que fijan «Cerrar round N» necesitan `allow --tests` de cris: repórtalas y, sin el permiso, deja la nota
  - `EnVivoClubTest` sigue verde sin editarla; de `EnVivoCabeTest` solo cambia la prueba de la franja de −1 (cris eligió quitar la barra el 22/12), con `allow --tests` de cris
  - Capturas a 1100×700 y 1280×800, en claro y oscuro, con cinco jueces y club largo, y design-critic SHIP
- **Tests:** aMil100x700SeVenLosCincoJuecesYCerrarRound, elEstadoDeCadaJuezVaEnUnaLinea, terminarPeleaNoVaEnRojo, elClubLargoTieneTooltipYLasTarjetasQuedanAlineadas
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*'`
- **Next step:** prueba: `EnVivoAjusteTest` monta En vivo con cinco jueces a 1100×700 y comprueba que la quinta fila y «Cerrar round» quedan dentro del viewport

## AND-055 · Pulido v7 del juez: iconos, tarjeta del desempate y tarjeta de la siguiente pelea

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/design/v7.md §5.13, §5.18 · docs/specs/013-rediseno-v7/recorrido.md (QA-015: juez p2–p8) · aprobado por cris el 22/12. «BOX JUEZ» sin cursiva y los enlaces sin azul son decisiones de la guía (§10.4 y §10.6) y no entran
- **Depends on:** QA-015
- **Paths:** android/app/src/main/res/layout/activity_join.xml, android/app/src/main/res/layout/activity_tiebreak.xml, android/app/src/main/res/layout/activity_next_fight.xml, android/app/src/main/res/layout/view_top_bar.xml, android/app/src/main/java/com/sigebox/juez/ui/TopBar.java, android/app/src/main/java/com/sigebox/juez/ui/FightCard.java, android/app/src/main/java/com/sigebox/juez/tiebreak/TiebreakActivity.java, android/app/src/test/java/com/sigebox/juez/ui/PulidoV7JuezTest.java, android/app/src/main/java/com/sigebox/juez/join/JoinActivity.java, android/app/src/main/res/layout/activity_score.xml, android/app/src/test/java/com/sigebox/juez/join/JoinV5Test.java, android/app/src/test/java/com/sigebox/juez/tiebreak/TiebreakV7Test.java, android/app/src/main/res/drawable/ic_scan_frame.xml
- **Reads:** docs/design/v7.md, docs/specs/013-rediseno-v7/recorrido.md, android/app/src/test/java/com/sigebox/juez/shots/V7Recorrido.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: cabecera con ring · Hero: la tarjeta de pelea de «Espera la siguiente pelea»
  - Unirme: sin el icono de Wi-Fi tachado en la cabecera ni el icono dentro del campo IP; la IP va en Montserrat; «Escanear QR» usa el icono de marco de escaneo de la referencia (prueba)
  - Espera la siguiente pelea: la cabecera usa el token de cabecera de la guía (`-sg7-cabecera`), igual que las demás pantallas del juez; la cabecera blanca de la maqueta no manda (prueba)
  - Desempate: la tarjeta de la esquina sin elegir lleva borde del color de su esquina (azul claro o rojo claro, §5.13), no gris (prueba)
  - Siguiente pelea: las franjas de esquina de la tarjeta quedan dentro del borde redondeado (prueba); el aviso «Sin conexión» y su botón van en Montserrat
  - Capturas con el recorrido de QA-015 (`SIGEBOX_SCREENSHOTS`) en claro y oscuro, y design-critic SHIP
- **Tests:** unirmeNoMuestraIconosDeWifiExtra, laEsquinaSinElegirLlevaBordeDeSuColor, lasFranjasDeLaTarjetaQuedanDentroDelBorde
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.ui.*'`
- **Next step:** prueba: `PulidoV7JuezTest` infla `activity_tiebreak` con Robolectric y lee el color del trazo de la tarjeta Azul sin elegir

## DSK-122 · Pulido v7 de torneo: estado «En curso», Sesiones y conectores de la llave en oscuro

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/design/v7.md (Divisiones, Llave, Sesiones) · docs/specs/013-rediseno-v7/recorrido.md (QA-015: torneo p1–p3) · aprobado por cris el 22/12
- **Depends on:** DSK-115
- **Paths:** central/src/main/resources/com/sigebox/central/v7-divisiones.css, central/src/main/resources/com/sigebox/central/v7-llave.css, central/src/main/resources/com/sigebox/central/v7-sesiones.css, central/src/main/java/com/sigebox/central/ui/torneo/LlaveView.java, central/src/main/java/com/sigebox/central/ui/torneo/SesionesScreen.java, central/src/test/java/com/sigebox/central/ui/torneo/TorneoPulidoV7Test.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java
- **Reads:** docs/design/v7.md, docs/specs/013-rediseno-v7/recorrido.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: tabla · Hero: la llave
  - Divisiones: el punto de «En curso» va en rojo (§10.1, el único estado rojo) y «Terminada» lleva punto, no cuadrado (prueba)
  - Divisiones: dos divisiones con nombre largo no quedan idénticas al cortarse (el corte conserva categoría y peso, o hay tooltip con el nombre completo) (prueba)
  - Llave: un nombre de combate cortado (barra «Combate seleccionado» y casillas) muestra el nombre completo en un tooltip (prueba)
  - Sesiones: el texto de ayuda va alineado a la izquierda, y PDF y Excel van como grupo (prueba)
  - Llave en oscuro: los conectores entre combates se ven (contraste ≥ 3:1 contra la superficie) (prueba)
  - Capturas en claro y oscuro de Divisiones, Llave y Sesiones, y design-critic SHIP
- **Tests:** laBarraDeFiltrosCabeA1100CerradaYAbierta, laBarraDeFiltrosA1280CerradaEnUnaFilaAbiertaNoSeCorta
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** prueba: `TorneoPulidoV7Test` abre la Llave en oscuro y mide el color del trazo de un conector contra la superficie

## DSK-124 · El PDF de «Descargar llave» es la llave dibujada, no una tabla

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §F.2 · docs/design/v7.md (Llave) · pedido de cris del 22/12: «al descargar la llave el PDF sea de la llave, no una tabla»
- **Depends on:** DSK-119
- **Paths:** central/src/main/java/com/sigebox/central/export/ReporteLlave.java, central/src/main/java/com/sigebox/central/export/DibujoLlave.java, central/src/main/java/com/sigebox/central/export/HojaMembretada.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/test/java/com/sigebox/central/export/LlaveDibujadaPdfTest.java
- **Reads:** docs/design/v7.md, central/src/main/java/com/sigebox/central/ui/torneo/LlaveView.java, central/src/main/java/com/sigebox/central/export/ReporteAvance.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: hoja membretada · Hero: la llave
  - El PDF dibuja la llave: una columna por ronda con su nombre (Cuartos, Semifinal, Final…), una caja por combate con franja roja y azul, líneas que unen cada combate con el de la ronda siguiente y el campeón al final; ya no lleva la tabla Ronda/Combate/Roja/Azul/Resultado (prueba)
  - Cada caja dice los nombres (y el club hasta 16 lugares) y su resultado; el ganador se distingue también impreso en blanco y negro (prueba)
  - Los descansos salen marcados con el nombre de quien pasa (prueba)
  - Sin sortear, sale la llave vacía del tamaño de la división con «Lugar N» (prueba)
  - Hasta 32 lugares cabe en una hoja carta horizontal; 64 sale en dos (una mitad por hoja) y 128 en cinco; ningún nombre se sale de su caja, aunque sea largo (prueba)
  - Con un solo inscrito, el Excel de la llave y el avance no cambian; las pruebas de DSK-084, DSK-118 y DSK-119 siguen verdes sin editarlas
  - Capturas del PDF de 4, 6, 16, 32 y 64 lugares con nombres ficticios, y design-critic SHIP
- **Tests:** elPdfDibujaLaLlaveYNoUnaTabla, losDescansosSalenConElNombreDeQuienPasa, sinSortearSaleLaLlaveVacia, losNombresLargosNoSeSalenDeSuCaja, unaLlaveDe128SaleEnCincoHojas
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*' --tests 'com.sigebox.central.ui.torneo.DivisionesScreenTest'`
- **Next step:** prueba: `LlaveDibujadaPdfTest` lee el texto del PDF de 8 inscritos y pide «Cuartos», «Semifinal» y «Final» sin la cabecera «Combate»

## DSK-125 · La tabla del resultado suma a la vista: round del juez, descuento y total

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §A · punto 6 · ADR 0005
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/ui/result/ResultTable.java, central/src/main/java/com/sigebox/central/service/ResultService.java, central/src/main/java/com/sigebox/central/export/ResultSheet.java, central/src/main/java/com/sigebox/central/export/ExportService.java, central/src/main/java/com/sigebox/central/export/ReporteEvento.java, central/src/main/java/com/sigebox/central/export/ReporteSesion.java, central/src/main/resources/com/sigebox/central/v7-resultado.css, central/src/test/java/com/sigebox/central/ui/result/DescuentoVisibleTest.java, central/src/test/java/com/sigebox/central/export/DescuentoExportadoTest.java, central/src/test/java/com/sigebox/central/export/XlsxExportTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: table · Hero: TOTAL
  - Caso del reporte: tarjetas 10–10, 10–10, 10–9 con dos descuentos a Roja en R1 se ven R1 10, R2 10, R3 10, DESC. −2 y TOTAL 28 (Azul 29)
  - En pantalla, PDF, CSV y Excel, suma de rounds − descuentos = total, para cada juez y esquina
  - `ResultCalculator` no se toca: el total ya sale bien y restar aquí lo haría dos veces
  - `ResultServiceTest` fija que las celdas de `sheet()` suman el total: se cambia cómo se muestran, no lo que guarda `ResultSheet.Cell`
  - Un descuento en un round que no cuenta (pelea terminada a medio round) sale listado como «no contó», no se omite
  - Si una aserción existente fija la celda ya descontada (`XlsxExportTest`), reportarla y pedir `allow --tests` a cris; captura y design-critic SHIP
- **Tests:** losRoundsMenosElDescuentoDanElTotalEnPantalla, pdfCsvYExcelSumanIgualQueLaPantalla, elDescuentoDeUnRoundQueNoCuentaSeAvisa
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*' --tests 'com.sigebox.central.export.*'`
- **Next step:** `DescuentoVisibleTest`: armar el caso del reporte con `ResultService` y leer las celdas de `ResultTable.v7`

## DSK-126 · Al cerrar o terminar la pelea se queda en Resultado, sin ventana aparte

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §A · punto 5
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/result/ResultStepScreen.java, central/src/main/java/com/sigebox/central/ui/result/ResultScreen.java, central/src/test/java/com/sigebox/central/ui/result/CierreEnPantallaTest.java, central/src/test/java/com/sigebox/central/ui/result/ResultStepScreenTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: detail · Hero: el banner «GANA ROJA / GANA AZUL»
  - «CERRAR PELEA N» y «Terminar pelea» dejan la app en Resultado con banner, tabla y exportar; no se crea ningún `Stage` nuevo
  - El banner dice el nombre del ganador y el método en decisión, desempate, KO, RSC y descalificación; con empate o sin decisión lo dice sin ganador
  - Desaparece el botón «Ver resultado»; exportar la pelea cerrada sigue disponible en el paso
  - A 1100×700 el banner se ve sin desplazar; captura y design-critic SHIP
  - Las pruebas que abren `ResultScreen.content` pueden seguir usándolo; no borrar la clase sin `allow --tests` de cris
- **Tests:** cerrarLaPeleaNoAbreOtraVentana, terminarLaPeleaNoAbreOtraVentana, alCerrarSeVeElNombreDelGanador
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** `CierreEnPantallaTest`: cerrar una pelea en `ResultStepScreen` y contar `Window.getWindows()`

## DSK-127 · El evento abierto se guarda: la central ya no usa siempre el más nuevo

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §D · punto 9 · plan.md §Diseño
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/db/FuncionRepository.java, central/src/main/java/com/sigebox/central/db/Database.java, central/src/main/resources/db/, central/src/main/java/com/sigebox/central/ui/funcion/FuncionQuery.java, central/src/main/java/com/sigebox/central/ui/inicio/InicioQuery.java, central/src/main/java/com/sigebox/central/service/FuncionService.java, docs/adr/0011-evento-abierto.md, central/src/test/java/com/sigebox/central/service/EventoAbiertoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/ui/log/LogQuery.java, central/src/main/java/com/sigebox/central/db/PeleaRepository.java, central/src/main/java/com/sigebox/central/service/CombateService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Crear un evento lo deja abierto; abrir otro lo deja abierto y sigue así tras reiniciar la central
  - Cartelera, torneo, sesiones, Bitácora y reporte usan el evento abierto, no el más nuevo
  - Con una pelea sin cerrar, abrir otro evento se rechaza con el motivo y nada cambia
  - Una base anterior abre como hoy (el más nuevo queda abierto); migración `V6` solo de expansión; la versión anterior de la app abre la base migrada o el ADR dice que no
  - Los jueces de un evento no se copian a las peleas de otro
  - ADR 0011 escrito
- **Tests:** alAbrirUnEventoAnteriorTodoSigueAEse, elEventoAbiertoSeConservaAlReiniciar, conUnaPeleaSinCerrarNoSeCambiaDeEvento, unaBaseSinEventoAbiertoUsaElMasNuevo
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.db.*' --tests 'com.sigebox.central.ui.funcion.*'`
- **Next step:** `EventoAbiertoTest`: dos eventos en una base temporal; abrir el primero y pedir `FuncionQuery.latest()`

## DSK-128 · Inicio: abrir y continuar cualquier evento

- **Type:** feature
- **Priority:** P0
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §D · punto 9
- **Depends on:** DSK-126, DSK-127
- **Paths:** central/src/main/java/com/sigebox/central/ui/inicio/InicioScreen.java, central/src/main/java/com/sigebox/central/ui/inicio/CarteleraScreen.java, central/src/main/java/com/sigebox/central/ui/inicio/Nav.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/resources/com/sigebox/central/v7-inicio.css, central/src/test/java/com/sigebox/central/ui/inicio/CambiarDeEventoTest.java, central/src/test/java/com/sigebox/central/ui/inicio/InicioV7Test.java, central/src/test/java/com/sigebox/central/ui/inicio/InicioTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: el evento abierto
  - Cada evento de la lista se distingue (nombre, fecha, avance «N de M») y ofrece «Abrir»; al abrirlo, la barra, Evento, Sesiones, Resultado y Bitácora muestran ese
  - Vale también para un evento anterior de cartelera a mano: la spec 014 §D reemplaza la regla «solo consulta» de la spec 012
  - Un evento a medias se continúa: se puede pelear su siguiente combate y capturar en papel
  - Con una pelea sin cerrar, «Abrir» está desactivado y dice por qué
  - Capturas en claro y oscuro y design-critic SHIP
- **Tests:** abrirUnEventoAnteriorPermiteSeguirPeleandolo, conPeleaEnVivoAbrirEstaDesactivadoConMotivo, laListaMuestraElAvanceDeCadaEvento
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.inicio.*' --tests 'com.sigebox.central.ui.FuncionUiFlowTest'`
- **Next step:** `CambiarDeEventoTest`: en Inicio con dos eventos, activar «Abrir» del primero y leer la barra lateral

## DSK-129 · Editar, agregar y quitar peleadores donde se buscan: concentrado, divisiones y llave

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §B · puntos 1 y 2
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/ConcentradoScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/main/java/com/sigebox/central/db/ConcentradoRepository.java, central/src/main/java/com/sigebox/central/db/PeleaRepository.java, central/src/test/java/com/sigebox/central/service/InscritosTest.java, central/src/test/java/com/sigebox/central/ui/torneo/InscritosUiTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: table · Hero: el inscrito
  - «Editar» muestra también la división (rama, categoría y peso) y permite cambiarla (`moverInscrito`) mientras no haya llave bloqueada
  - Antes de crear las divisiones, el concentrado permite agregar y quitar filas además de editarlas
  - En Divisiones, «Ver inscritos» y «Editar» quedan a la vista (sin dos menús ⋯ encadenados) y la búsqueda por nombre lleva al inscrito
  - En la Llave, clic en un peleador ofrece «Editar» (nombre y club), también con la llave bloqueada
  - El nombre corregido sale en llave, sesiones, reportes y en una pelea creada sin rounds abiertos; una pelea cerrada no cambia
  - Todo cambio queda en la bitácora sin nombres (ids); capturas y design-critic SHIP
- **Tests:** enElConcentradoSeAgregaYSeQuitaUnaFila, editarDesdeLaLlaveCambiaElNombreEnSesiones, elNombreCorregidoLlegaALaPeleaSinEmpezar, unaPeleaCerradaConservaSuNombre
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** `InscritosTest`: crear la pelea de un combate, `editarInscrito` y leer la esquina de la pelea

## DSK-130 · Agregar y quitar peleadores con la división ya sorteada o bloqueada

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §B (reglas propuestas que cris vio antes de pedir que se subiera el plan, 25/12) · punto 2
- **Depends on:** DSK-129
- **Paths:** central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/db/LlaveRepository.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, core/src/main/java/com/sigebox/core/torneo/, core/src/test/java/com/sigebox/core/torneo/, docs/specs/011-torneos/spec.md, central/src/test/java/com/sigebox/central/service/CambioDeInscritosTest.java, central/src/main/java/com/sigebox/central/service/SesionService.java, central/src/main/java/com/sigebox/central/ui/torneo/TorneoQuery.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveView.java, central/src/test/java/com/sigebox/central/ui/torneo/CambioDeInscritosUiTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: flow · Hero: la llave
  - Sorteada sin bloquear: agregar o quitar avisa que hay que volver a sortear y la llave vieja no queda con datos falsos
  - Bloqueada con un descanso libre sin resultado: el inscrito nuevo entra ahí, con motivo, y aparece su combate en Sesiones
  - Bloqueada sin lugar: «Agregar» dice por qué y ofrece desbloquear solo si no hay resultados
  - Bloqueada: quitar a quien no tiene resultado deja su lugar libre y el rival avanza; según el código, hoy el dado de baja sigue en la llave (la primera prueba debe reproducirlo)
  - Con la llave sorteada o bloqueada, mover a otra división sigue las mismas reglas que quitar y agregar
  - Quien ya tiene un resultado o una pelea sin cerrar no se quita
  - La spec 011 §C dice las reglas nuevas; si cambia `core`, `core/gradlew -p core build` verde y mensaje de impacto
- **Tests:** elDadoDeBajaYaNoApareceEnLaLlaveNiEnSesiones, entraEnUnDescansoSinResultado, sinLugarLibreNoSeAgregaYDicePorQue, conResultadoNoSeQuita, sorteadaSinBloquearPideVolverASortear
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** `CambioDeInscritosTest`: bloquear una llave de 3, `darDeBaja` y leer `llave(...)` y `sesiones(...)`

## DSK-131 · Escoger qué pelea pasa a en vivo desde Evento, En vivo y Resultado

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §C · punto 3 · spec 012 §B y §D
- **Depends on:** DSK-126, DSK-133
- **Paths:** central/src/main/java/com/sigebox/central/ui/funcion/ElegirPelea.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionScreen.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionFlow.java, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/main/java/com/sigebox/central/ui/result/ResultStepScreen.java, central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/resources/com/sigebox/central/v7-evento.css, central/src/test/java/com/sigebox/central/ui/funcion/ElegirPeleaTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/service/SesionService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: la pelea escogida
  - Evento, En vivo sin pelea activa y Resultado ofrecen «Escoger otra pelea» junto a la siguiente en orden
  - La lista muestra los combates «por pelear» de las divisiones sorteadas, con número, división, esquinas y club, y se filtra por nombre o división
  - Al escoger se crea la pelea de ese combate (`pelearEnVivo`) y se va a Jueces; si cambia de división, avisa antes que los jueces se vuelven a unir
  - Con una pelea sin cerrar no se puede escoger otra
  - Capturas y design-critic SHIP
- **Tests:** desdeEventoSeIniciaUnCombateQueNoEsElSiguiente, enVivoSinPeleaOfreceEscoger, laListaSoloTraeCombatesPorPelear, cambiarDeDivisionAvisaAntes
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.funcion.*' --tests 'com.sigebox.central.ui.rounds.*' --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** `ElegirPeleaTest`: en Evento escoger el tercer combate y leer las esquinas de la pelea creada

## DSK-132 · Cambiar la pelea en vivo si todavía no se abre ningún round

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §C · punto 3
- **Depends on:** DSK-130, DSK-131
- **Paths:** central/src/main/java/com/sigebox/central/service/FightService.java, central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/java/com/sigebox/central/db/PeleaRepository.java, central/src/main/java/com/sigebox/central/db/CombateRepository.java, central/src/main/java/com/sigebox/central/db/LugarJuezRepository.java, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/main/java/com/sigebox/central/ui/setup/SetupScreen.java, central/src/main/java/com/sigebox/central/ui/funcion/ElegirPelea.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionFlow.java, central/src/main/java/com/sigebox/central/service/RoundService.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/main/resources/com/sigebox/central/v7-jueces.css, central/src/test/java/com/sigebox/central/service/CambiarPeleaTest.java, central/src/test/java/com/sigebox/central/ui/funcion/CambiarPeleaUiTest.java, central/src/test/java/com/sigebox/central/it/CambiarPeleaIT.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Con la pelea creada y ningún round abierto, Jueces y En vivo ofrecen «Cambiar pelea» con confirmación
  - El combate descartado vuelve a «por pelear» y la bitácora conserva lo ocurrido
  - Con un round abierto o una tarjeta recibida, la opción no existe y el servicio la rechaza
  - Con `judge-sim`, los jueces aprobados de la misma división quedan en la pelea nueva y califican; de otra división, vuelven a Unirse
  - El cambio es una sola operación: si falla, la pelea y sus jueces quedan como estaban; la pelea descartada queda cerrada sin resultado y no se borra (prueba)
  - Un teléfono sin conexión durante el cambio pasa a la pelea nueva al volver (misma división) o vuelve a Unirse (otra); el que esperaba aprobación recibe que su código ya no sirve (prueba)
  - Ninguna calificación enviada se pierde; revisión de `security-reviewer` si cambia `JudgeHub`
- **Tests:** cambiarAntesDelPrimerRoundDejaElCombatePorPelear, conUnRoundAbiertoNoSeCambia, losJuecesSiguenALaPeleaNueva, siFallaElCambioNoCambiaNada, elTelefonoSinConexionPasaALaPeleaNueva, elQueEsperabaAprobacionRecibeQueSuCodigoNoSirve
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.it.*' --tests 'com.sigebox.central.ui.rounds.*' --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.central.ui.setup.*' --tests 'com.sigebox.central.ui.funcion.*'`
- **Next step:** `CambiarPeleaTest`: `pelearEnVivo`, pedir el cambio y leer `fight_id` del combate

## DSK-133 · Guardar un respaldo de la base desde la central

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §D · punto 10 · plan.md §Modelo de amenazas
- **Depends on:** DSK-128
- **Paths:** central/src/main/java/com/sigebox/central/db/Respaldo.java, central/src/main/java/com/sigebox/central/ui/inicio/RespaldoAccion.java, central/src/main/java/com/sigebox/central/ui/inicio/InicioScreen.java, central/src/main/resources/com/sigebox/central/v7-inicio.css, central/src/main/java/com/sigebox/central/App.java, docs/runbook.md, central/src/test/java/com/sigebox/central/db/RespaldoTest.java, central/src/test/java/com/sigebox/central/ui/inicio/RespaldoUiTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: «Guardar respaldo»
  - «Guardar respaldo» en Inicio deja elegir destino y escribe `sigebox-respaldo-AAAA-MM-DD-HHmm.db` con `VACUUM INTO` (fuera de transacción)
  - El diálogo dice que incluye todos los eventos y datos de los peleadores
  - El respaldo abre con `Database` y trae lo último escrito aunque siga en el WAL; se puede hacer con una pelea en vivo sin frenar los ACK
  - Sin permiso o sin espacio, avisa y no deja un archivo a medias
  - El runbook dice cuándo respaldar; `security-reviewer` y design-critic
- **Tests:** elRespaldoTraeLoUltimoEscrito, elRespaldoSeAbreComoBase, siElDestinoFallaNoQuedaArchivoAMedias
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.db.*' --tests 'com.sigebox.central.ui.inicio.*'`
- **Next step:** `RespaldoTest`: escribir una pelea, respaldar sin cerrar la base y leerla desde la copia

## DSK-134 · Restaurar un respaldo

- **Type:** feature
- **Priority:** P2
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §D · punto 10 · plan.md §Modelo de amenazas
- **Depends on:** DSK-133, DSK-140
- **Paths:** central/src/main/java/com/sigebox/central/db/Respaldo.java, central/src/main/java/com/sigebox/central/ui/inicio/RespaldoAccion.java, central/src/main/java/com/sigebox/central/App.java, docs/runbook.md, central/src/test/java/com/sigebox/central/db/RestaurarTest.java, central/src/main/java/com/sigebox/central/ui/inicio/InicioScreen.java, central/src/main/java/com/sigebox/central/ui/Labels.java, central/src/main/resources/com/sigebox/central/v7-inicio.css, central/src/test/java/com/sigebox/central/RestaurarAppTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - «Restaurar respaldo» pide confirmación, dice cuántos eventos trae el archivo y que reemplaza lo actual
  - Antes de reemplazar guarda una copia de la base actual y dice dónde quedó
  - Un archivo dañado, ajeno o de un esquema más nuevo se rechaza sin tocar nada
  - Con una pelea sin cerrar se rechaza; tras restaurar, la app queda usando la base restaurada
  - `security-reviewer` y design-critic
- **Tests:** restaurarDejaLosEventosDelRespaldo, antesDeRestaurarSeGuardaLaBaseActual, unArchivoAjenoSeRechazaSinTocarNada, conPeleaSinCerrarNoSeRestaura
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.db.*' --tests '*RestaurarAppTest' --tests 'com.sigebox.central.ui.inicio.*' --tests '*LabelsTest'`
- **Next step:** `RestaurarTest`: restaurar un archivo de texto y comprobar que la base sigue igual

## DSK-151 · Tras restaurar un respaldo no queda nada de la base anterior

- **Type:** fix
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md · punto 10 · revisión de seguridad de DSK-134 (a6af0a88)
- **Depends on:** DSK-134, DSK-149
- **Paths:** central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/java/com/sigebox/central/db/Respaldo.java, central/src/main/java/com/sigebox/central/ui/inicio/RespaldoAccion.java, docs/runbook.md, central/src/test/java/com/sigebox/central/server/TrasRestaurarTest.java, central/src/test/java/com/sigebox/central/db/RespaldoManipuladoTest.java, central/src/main/java/com/sigebox/central/ui/setup/SetupScreen.java, central/src/test/java/com/sigebox/central/ui/setup/CodigosTrasRestaurarTest.java, central/src/main/java/com/sigebox/central/ui/result/ResultStepScreen.java, central/src/test/java/com/sigebox/central/ui/result/ResultadoTrasRestaurarTest.java
- **Reads:** central/src/main/java/com/sigebox/central/db/Database.java, central/src/main/java/com/sigebox/central/db/ResultadoRepository.java, central/src/main/java/com/sigebox/central/ui/result/ReporteDelEvento.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Después de restaurar, la lista de peleas del evento y su reporte salen de la base restaurada, sin esperar a otra escritura
  - Al restaurar se cierran todas las conexiones de jueces, también las que estaban pasando de una pelea a otra: ninguna guarda una tarjeta sin que la aprueben otra vez
  - Jueces no muestra un QR ni un código emitido antes de restaurar: ya no sirven y los emite de nuevo
  - Resultado no recuerda la última pelea cerrada de la base anterior: abre sin error aunque esa pelea ya no exista
  - Un respaldo con un contador o un id que impediría guardar tarjetas o líneas de bitácora, o con un resultado que no se puede leer, se rechaza antes de tocar la base y el mensaje dice la causa real
  - Antes de confirmar se avisa si el respaldo trae una pelea sin cerrar; ningún mensaje muestra la ruta de un archivo temporal
  - Una copia a mano que puede haber perdido lo último (modo WAL sin su `-wal`) se avisa antes de restaurar
  - Un respaldo a medio guardar que quedó junto a la base se borra al arrancar, solo si es de la central y tiene más de un día
  - Las pruebas existentes siguen verdes sin editarlas; security-reviewer sin hallazgos que bloqueen
- **Tests:** trasRestaurarLaListaSaleDeLaBaseRestaurada, unTelefonoEnTraspasoNoGuardaTrasRestaurar, unContadorAlTopeSeRechaza, unResultadoIlegibleSeRechaza, seAvisaSiTraeUnaPeleaSinCerrar, juecesEmiteCodigosNuevosTrasRestaurar, resultadoAbreSiLaPeleaRecordadaYaNoExiste
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.db.*' --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.RestaurarAppTest' --tests 'com.sigebox.central.ui.setup.*' --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** `TrasRestaurarTest`: leer la lista, guardar, cerrar una pelea, leer, restaurar y volver a leer

## DSK-152 · Una base que no se puede abrir no deja su archivo tomado

- **Type:** bug
- **Priority:** P1
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/ · seguimiento de DSK-151 (CI de Windows en rojo en aa88e744)
- **Depends on:** DSK-151
- **Paths:** central/src/main/java/com/sigebox/central/db/Database.java, central/src/test/java/com/sigebox/central/db/AperturaFallidaTest.java
- **Reads:** central/src/main/java/com/sigebox/central/db/Respaldo.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `Database.open` cierra su conexión si el archivo no es una base válida o si una migración falla, y conserva el error original (prueba)
  - En Windows se puede borrar el archivo después del rechazo: `RespaldoManipuladoTest.ningunMensajeDiceLaRutaTemporal` pasa en la CI sin editarla
  - Las pruebas existentes siguen verdes sin editarlas
- **Tests:** abrirUnArchivoDanadoNoDejaLaConexionAbierta, siFallaUnaMigracionTambienSeCierra
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.db.*'`
- **Next step:** `AperturaFallidaTest`: contar los archivos abiertos antes y después de abrir uno que no es una base

## DSK-135 · Sesiones se explica sola: qué ronda es, qué falta y quién espera rival

- **Type:** feature
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md · punto 8 · spec 011 §E (la agrupación no cambia)
- **Depends on:** None
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/SesionesScreen.java, central/src/main/java/com/sigebox/central/service/SesionService.java, central/src/main/resources/com/sigebox/central/v7-sesiones.css, central/src/test/java/com/sigebox/central/ui/torneo/SesionesClarasTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: «Sesión 1 · primeras peleas»
  - Cada sesión dice qué es: «Sesión 1 · primeras peleas de cada división», «Sesión 2 · segunda ronda»…
  - Dice cuántas divisiones faltan por sortear (y por eso no salen) y cuántos inscritos pasan directo por descanso
  - La agrupación y la numeración no cambian; las pruebas de sesiones siguen verdes sin editarlas
  - Captura y design-critic SHIP
- **Tests:** laSesionUnoDiceQueSonLasPrimerasPeleas, avisaCuantasDivisionesFaltanPorSortear, avisaQuienPasaPorDescanso
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*' --tests 'com.sigebox.central.service.*'`
- **Next step:** `SesionesClarasTest`: una división sorteada y otra sin sortear; leer el encabezado y el aviso

## QA-016 · Sondeo de todas las pantallas y diálogos, con receta v7 para las que faltan

- **Type:** integration
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · punto 4 · docs/specs/013-rediseno-v7/recorrido.md
- **Depends on:** DSK-126
- **Paths:** docs/specs/014-correcciones-uso/pantallas.md, docs/design/v7.md, central/src/test/java/com/sigebox/central/ui/SondeoPantallas.java, android/app/src/test/java/com/sigebox/juez/shots/Sondeo.java, central/src/main/resources/com/sigebox/central/app.css, central/src/main/resources/com/sigebox/central/v7-bitacora.css, central/src/main/resources/com/sigebox/central/v7-evento-nuevo.css, central/src/main/resources/com/sigebox/central/v7-torneo-dialogos.css, central/src/main/resources/com/sigebox/central/v7-dialogos.css
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: table · Hero: la lista de pantallas
  - Captura real de cada pantalla, diálogo, hoja y ventana alcanzable en las dos apps, en claro y oscuro (central a 1280×800 y 1100×700)
  - `pantallas.md` marca cada una como v7 o anterior mirando la captura (no contando clases CSS) y le da tarea dueña
  - Candidatas a revisar: Bitácora, Términos, Ayuda, Nuevo evento, Cartelera, Concentrado, sorteo, mover lugar, resultado en papel, terminar pelea, confirmaciones; en el juez, escanear QR, ayuda, «¿Sigues ahí?», términos completos y arranque
  - v7.md §8 gana una receta por cada pantalla anterior y la línea 13 deja de excluirlas
  - Las hojas CSS de DSK-136 a DSK-139 quedan creadas vacías e importadas en `app.css`, para que no compartan archivo
  - Una pantalla anterior sin tarea se reporta para sumarla al backlog
- **Test-First:** no (capturas e inventario)
- **Verify:** `central/gradlew -p central compileTestJava && android/gradlew -p android :app:compileDebugUnitTestSources && test -s docs/specs/014-correcciones-uso/pantallas.md`
- **Next step:** partir de `ScreenshotHarness` y `V7Recorrido` y añadir lo que no montan

## DSK-136 · Rediseño v7: Bitácora, Términos y Ayuda

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · punto 4 · docs/design/v7.md §8 (recetas de QA-016)
- **Depends on:** QA-016
- **Paths:** central/src/main/java/com/sigebox/central/ui/log/LogScreen.java, central/src/main/java/com/sigebox/central/ui/terms/TermsScreen.java, central/src/main/java/com/sigebox/central/ui/help/HelpPanel.java, central/src/main/java/com/sigebox/central/ui/help/ConnectionGuide.java, central/src/main/resources/com/sigebox/central/v7-bitacora.css, central/src/test/java/com/sigebox/central/ui/log/BitacoraV7Test.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: la de v7.md §8 para cada pantalla · Hero: el de la receta
  - Bitácora, Términos y Ayuda siguen la guía v7: tokens, Montserrat, componentes §5, una sola acción roja
  - No cambia estructura de datos, flujo ni textos de funciones; las pruebas existentes siguen verdes sin editarlas (si una fija el estilo viejo, reportarla)
  - Estados vacío, cargando y error; foco visible y teclado; capturas en claro y oscuro y design-critic SHIP
- **Tests:** laBitacoraUsaLaTablaV7, terminosYAyudaUsanMontserratYTokens
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.log.*' --tests 'com.sigebox.central.ui.terms.*' --tests 'com.sigebox.central.ui.help.*'`
- **Next step:** `BitacoraV7Test`: la tabla lleva las clases de la receta

## DSK-137 · Rediseño v7: Nuevo evento y Cartelera de un evento

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · punto 4 · docs/design/v7.md §8 (recetas de QA-016)
- **Depends on:** QA-016, DSK-128
- **Paths:** central/src/main/java/com/sigebox/central/ui/inicio/NuevoEventoScreen.java, central/src/main/java/com/sigebox/central/ui/inicio/CarteleraScreen.java, central/src/main/java/com/sigebox/central/ui/theme/Stepper.java, central/src/main/resources/com/sigebox/central/v7-evento-nuevo.css, central/src/test/java/com/sigebox/central/ui/inicio/NuevoEventoV7Test.java, central/src/test/java/com/sigebox/central/ui/ScreensTourTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: la de v7.md §8 para cada pantalla · Hero: el de la receta
  - Nuevo evento y Cartelera siguen la guía v7: tokens, Montserrat, componentes §5, una sola acción roja
  - No cambia estructura de datos, flujo ni textos de funciones; las pruebas existentes siguen verdes sin editarlas (si una fija el estilo viejo, reportarla)
  - Estados vacío, cargando y error; foco visible y teclado; capturas en claro y oscuro y design-critic SHIP
  - `ScreensTourTest` admite los títulos y encabezados v7 de DSK-136 y DSK-137 (ANTES, BITÁCORA, CARTELERA, CERRADA, CERRADAS, DATOS, DETALLE, EMPEZAR, HORA, INICIO, NUEVO, TIPO), como en DSK-102; ninguna otra aserción cambia
- **Tests:** nuevoEventoTieneUnaSolaAccionRoja, laCarteleraUsaEstadosConPunto
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.inicio.*'`
- **Next step:** `NuevoEventoV7Test`: contar botones primarios

## DSK-138 · Rediseño v7: Concentrado, diálogos de torneo y animación del sorteo

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · punto 4 · docs/design/v7.md §8 (recetas de QA-016)
- **Depends on:** QA-016, DSK-130
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/ConcentradoScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/MoverLugarDialog.java, central/src/main/java/com/sigebox/central/ui/torneo/ResultadoPapelDialog.java, central/src/main/java/com/sigebox/central/ui/torneo/SorteoAnimacion.java, central/src/main/resources/com/sigebox/central/v7-torneo-dialogos.css, central/src/test/java/com/sigebox/central/ui/torneo/TorneoDialogosV7Test.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: la de v7.md §8 para cada pantalla · Hero: el de la receta
  - Concentrado, «Mover lugar», «Resultado de papel» y la animación del sorteo siguen la guía v7: tokens, Montserrat, componentes §5, una sola acción roja
  - No cambia estructura de datos, flujo ni textos de funciones; las pruebas existentes siguen verdes sin editarlas (si una fija el estilo viejo, reportarla)
  - Estados vacío, cargando y error; foco visible y teclado; capturas en claro y oscuro y design-critic SHIP
- **Tests:** elConcentradoUsaLaTablaV7, losDialogosDeTorneoUsanElModalV7, laAnimacionUsaLosColoresDeEsquina
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** `TorneoDialogosV7Test`: abrir «Resultado de papel» y leer sus clases

## DSK-139 · Rediseño v7: terminar pelea, confirmaciones, desempate y menús

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · punto 4 · docs/design/v7.md §8 (recetas de QA-016)
- **Depends on:** QA-016
- **Paths:** central/src/main/java/com/sigebox/central/ui/termination/TerminarEnVivo.java, central/src/main/java/com/sigebox/central/ui/termination/TerminationScreen.java, central/src/main/java/com/sigebox/central/ui/rounds/Confirmacion.java, central/src/main/java/com/sigebox/central/ui/rounds/DescuentosPanel.java, central/src/main/java/com/sigebox/central/ui/result/DesempatePanel.java, central/src/main/java/com/sigebox/central/ui/theme/Modal.java, central/src/main/java/com/sigebox/central/ui/theme/ActionMenu.java, central/src/main/resources/com/sigebox/central/v7-dialogos.css, central/src/test/java/com/sigebox/central/ui/theme/DialogosV7Test.java, central/src/main/java/com/sigebox/central/ui/result/Exportar.java, central/src/test/java/com/sigebox/central/ui/result/ResultadoDesempateTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: la de v7.md §8 para cada pantalla · Hero: el de la receta
  - «Terminar pelea», las confirmaciones, el desempate, los descuentos y el menú ⋯ siguen la guía v7: tokens, Montserrat, componentes §5, una sola acción roja
  - No cambia estructura de datos, flujo ni textos de funciones; las pruebas existentes siguen verdes sin editarlas (si una fija el estilo viejo, reportarla)
  - Estados vacío, cargando y error; foco visible y teclado; capturas en claro y oscuro y design-critic SHIP
- **Tests:** terminarPeleaUsaElModalV7, todasLasConfirmacionesTienenUnaAccionPrincipal
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*' --tests 'com.sigebox.central.ui.rounds.*' --tests 'com.sigebox.central.ui.termination.*' --tests 'com.sigebox.central.ui.result.*'`
- **Next step:** `DialogosV7Test`: abrir «Terminar pelea» y leer sus clases

## AND-056 · Rediseño v7 del juez: escanear QR, ayuda, «¿Sigues ahí?» y términos completos

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · punto 4 · docs/design/v7.md §8 (recetas de QA-016)
- **Depends on:** QA-016
- **Paths:** android/app/src/main/java/com/sigebox/juez/join/ScanActivity.java, android/app/src/main/java/com/sigebox/juez/help/ConnectionHelp.java, android/app/src/main/java/com/sigebox/juez/ui/StillThereDialog.java, android/app/src/main/java/com/sigebox/juez/terms/TermsActivity.java, android/app/src/main/res/layout/activity_scan.xml, android/app/src/main/res/layout/dialog_help.xml, android/app/src/main/res/layout/view_terms_full.xml, android/app/src/main/res/values/styles_v7_dialogos.xml, android/app/src/test/java/com/sigebox/juez/ui/PantallasRestantesV7Test.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: la de v7.md §8 para cada pantalla · Hero: el de la receta
  - Escanear QR, la hoja de ayuda, «¿Sigues ahí?» y los términos completos siguen la guía v7: tokens, Montserrat, componentes §5, una sola acción roja
  - No cambia estructura de datos, flujo ni textos de funciones; las pruebas existentes siguen verdes sin editarlas (si una fija el estilo viejo, reportarla)
  - Estados vacío, cargando y error; foco visible y teclado; capturas en claro y oscuro y design-critic SHIP
- **Tests:** escanearUsaLaCabeceraV7, laAyudaUsaMontserrat, sigueAhiUsaElDialogoV7
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.ui.*' --tests 'com.sigebox.juez.help.*' --tests 'com.sigebox.juez.terms.*'`
- **Next step:** `PantallasRestantesV7Test`: inflar `activity_scan` y leer su cabecera

## DSN-012 · Opciones de logo (careta y ring) para elegir

- **Type:** spike
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · punto 7
- **Depends on:** None
- **Paths:** docs/design/logo/opciones/
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: el logo
  - Al menos 3 opciones con careta de box y 2 con el ring, minimalistas, en SVG, con los colores de la marca, sin imitar logos de otras marcas
  - Cada una se ve a 16, 24, 48 y 192 px, sobre claro y oscuro, en una sola tinta, y puesta en la barra de la central, el ícono del teléfono y el encabezado del PDF
  - Una página con las opciones lado a lado; cris elige y la elección queda escrita en el README de las opciones
  - La tarea termina con la elección, no antes; el dibujo elegido queda en `docs/design/logo/opciones/elegido.svg`
- **Test-First:** no (exploración de diseño que elige una persona)
- **Verify:** `test -s docs/design/logo/opciones/README.md && ls docs/design/logo/opciones/*.svg`
- **Next step:** leer `docs/design/logo/README.md` y `v7.md` §4

## DSK-140 · El logo nuevo en la central: barra, arranque, ventana e instalador

- **Type:** feature
- **Priority:** P1
- **Estimate:** 1 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · puntos 7 y 11 · elección de DSN-012
- **Depends on:** DSN-012, QA-016, DSK-132
- **Paths:** central/src/main/java/com/sigebox/central/ui/theme/Logo.java, central/src/main/java/com/sigebox/central/ui/theme/SideNav.java, central/src/main/java/com/sigebox/central/ui/splash/Splash.java, central/src/main/java/com/sigebox/central/export/SvgLogo.java, central/src/main/java/com/sigebox/central/App.java, central/src/main/resources/com/sigebox/central/ui/theme/, central/build.gradle.kts, central/packaging/, docs/design/logo/, docs/design/v7.md, central/src/test/java/com/sigebox/central/MarcaNuevaTest.java, central/src/main/java/com/sigebox/central/ui/theme/Ui.java, central/src/main/java/com/sigebox/central/export/ExportService.java, central/src/main/resources/com/sigebox/central/app.css, central/src/test/java/com/sigebox/central/ui/theme/ShellV7Test.java, central/src/test/java/com/sigebox/central/ui/theme/ComponentsTest.java, central/src/test/java/com/sigebox/central/ui/theme/DarkContrastTest.java, central/src/test/java/com/sigebox/central/ui/theme/ThemeToggleTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - El dibujo sale de `docs/design/logo/opciones/elegido.svg` (DSN-012)
  - Barra lateral, Inicio, arranque, ícono de ventana e instalador `.exe/.msi` usan el logo elegido; no queda ningún resto de los guantes ni del ring anterior (salvo que se elija ring)
  - La barra lateral y la de Inicio no se descuadran a 1100×700 ni en oscuro
  - `docs/design/logo/` y v7.md §4 describen el dibujo nuevo; `SvgLogo` cambia en la misma tarea porque `MarcaV7Test` lo compara con el SVG maestro
  - Capturas de cada lugar, en claro y oscuro, y design-critic SHIP
  - Las pruebas que fijan los guantes y el ring (`ShellV7Test`, `ComponentsTest`, `DarkContrastTest`, `ThemeToggleTest`) cambian solo en lo del dibujo y necesitan `allow --tests` de cris; `BoxCentralBrandTest`, `SplashTest` y `MarcaV7Test` pasan sin cambios
- **Tests:** laBarraYElArranqueUsanElDibujoElegido, laVentanaTieneIcono, elInstaladorLlevaElIcono
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.MarcaNuevaTest' --tests 'com.sigebox.central.export.*' --tests 'com.sigebox.central.ui.splash.*' --tests 'com.sigebox.central.ui.theme.*'`
- **Next step:** `MarcaNuevaTest`: comparar `Logo` con `docs/design/logo/sigebox.svg`

## DSK-141 · El logo nuevo en PDF y Excel sin descuadrar

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · punto 11
- **Depends on:** DSK-125, DSK-140
- **Paths:** central/src/main/java/com/sigebox/central/export/HojaMembretada.java, central/src/main/java/com/sigebox/central/export/ExportService.java, central/src/main/java/com/sigebox/central/export/ReporteLlave.java, central/src/main/java/com/sigebox/central/export/ReporteAvance.java, central/src/main/java/com/sigebox/central/export/ReporteSesion.java, central/src/main/java/com/sigebox/central/export/SvgLogo.java, central/src/test/java/com/sigebox/central/export/MarcaEnArchivosTest.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - PDF de pelea, evento, sesión, llave y avance llevan el logo sin encimar título ni tabla, con nombres largos
  - Excel lleva el logo arriba de la tabla sin tapar celdas ni mover columnas (fastexcel 0.20.2 trae imágenes); CSV no puede llevarlo y se dice
  - Se abren las páginas del PDF y las hojas del Excel y se adjuntan capturas; design-critic SHIP
  - Las pruebas existentes de `export` siguen verdes sin editarlas
- **Tests:** todasLasExportacionesUsanElMismoDibujo, elMembreteNoSeEncimaConElTitulo, elExcelConLogoConservaSusCeldas
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** `MarcaEnArchivosTest`: generar cada archivo y comprobar el logo y las celdas

## AND-057 · El logo nuevo en la app del juez

- **Type:** feature
- **Priority:** P1
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · puntos 7 y 11 · elección de DSN-012
- **Depends on:** DSN-012
- **Paths:** android/app/src/main/res/drawable/logo.xml, android/app/src/main/res/drawable/logo_v7.xml, android/app/src/main/res/drawable/splash.xml, android/app/src/main/res/drawable/ic_launcher_foreground.xml, android/app/src/main/res/drawable/ic_launcher_background.xml, android/app/src/main/res/mipmap-anydpi/, android/app/src/main/res/layout/view_top_bar.xml, android/app/src/main/res/layout/view_top_bar_brand.xml, android/app/src/test/java/com/sigebox/juez/ui/MarcaNuevaJuezTest.java, android/app/src/main/res/values/colors_logo.xml, android/app/src/test/java/com/sigebox/juez/ui/LogoTest.java, android/app/src/test/java/com/sigebox/juez/ui/TopBarV7Test.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - El dibujo sale de `docs/design/logo/opciones/elegido.svg` (DSN-012)
  - Ícono (incluido el monocromo), arranque y barra superior usan el logo elegido
  - A 48 px y con máscara redonda no se recorta; el logo no empuja el título ni el chip de conexión con texto grande
  - Capturas en claro y oscuro y design-critic SHIP
  - `LogoTest` y `SplashTest` fijan el dibujo actual: pedir `allow --tests` a cris
- **Tests:** elIconoYElArranqueUsanElDibujoElegido, laBarraSuperiorNoSeDescuadraConElLogo
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.ui.*' --tests 'com.sigebox.juez.join.SplashTest'`
- **Next step:** `MarcaNuevaJuezTest`: inflar `view_top_bar` y medir el logo

## QA-017 · Barrido final: logo y diseño v7 en todas las pantallas y archivos

- **Type:** integration
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · puntos 4 y 11
- **Depends on:** DSK-136, DSK-137, DSK-138, DSK-139, DSK-141, AND-056, AND-057
- **Paths:** docs/specs/014-correcciones-uso/barrido.md
- **Freeze-Allowed:** no
- **Acceptance:**
  - Se repite el sondeo de QA-016: cero pantallas anteriores y el logo nuevo en todas, en PDF, Excel, ícono e instalador
  - Cada descuadre queda con captura y tarea de seguimiento
- **Test-First:** no (capturas y reporte)
- **Verify:** `test -s docs/specs/014-correcciones-uso/barrido.md`
- **Next step:** correr los arneses de QA-016

## DSK-142 · La llave de 17 a 32 lugares también dice la alcaldía o club de cada peleador

- **Type:** fix
- **Priority:** P1
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/specs/011-torneos/spec.md §F.2 · docs/design/v7.md (Llave) · pedido de zoe del 26/12: «algunas gráficas no tienen la alcaldía que representan»
- **Depends on:** DSK-124
- **Paths:** central/src/main/java/com/sigebox/central/export/DibujoLlave.java, central/src/test/java/com/sigebox/central/export/LlaveDibujadaPdfTest.java
- **Reads:** docs/design/v7.md, central/src/main/java/com/sigebox/central/export/ReporteLlave.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: hoja membretada · Hero: la llave
  - En las hojas de 32 lugares (de 17 inscritos en adelante) cada peleador de la primera ronda lleva su club en el mismo renglón, a la derecha del nombre, sin encimarse (prueba)
  - En las rondas siguientes de esas hojas el club va bajo el nombre, como en las llaves chicas (prueba)
  - La llave de 32 sigue en una hoja, la de 64 en dos y la de 128 en cinco; las llaves de hasta 16 lugares no cambian; las pruebas de DSK-124 siguen verdes sin editarlas
  - Capturas del PDF de 18, 32 y 64 lugares con nombres ficticios, y design-critic SHIP
- **Tests:** laLlaveDe32DiceElClubDeCadaPeleador, elClubNoSeEncimaConElNombre
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.export.*'`
- **Next step:** prueba: `LlaveDibujadaPdfTest` lee el PDF de 32 inscritos y pide el club de los 32

## DSK-143 · Crear un evento con una pelea sin cerrar no cambia el evento abierto

- **Type:** fix
- **Priority:** P0
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §D · ADR 0011 · observación de la revisión de DSK-128
- **Depends on:** DSK-128, DSK-133
- **Paths:** central/src/main/java/com/sigebox/central/service/FuncionService.java, central/src/main/java/com/sigebox/central/ui/inicio/InicioScreen.java, central/src/test/java/com/sigebox/central/ui/inicio/EventoNuevoConPeleaTest.java, central/src/main/java/com/sigebox/central/ui/inicio/NuevoEventoScreen.java, central/src/main/resources/com/sigebox/central/v7-inicio.css, docs/adr/0011-evento-abierto.md, central/src/test/java/com/sigebox/central/ui/LiveRefreshTest.java, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoAjusteTest.java, central/src/test/java/com/sigebox/central/ui/rounds/EnVivoClubTest.java
- **Reads:** central/src/main/java/com/sigebox/central/db/FuncionRepository.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: la tarjeta En curso
  - Con una pelea sin cerrar, crear un evento se rechaza en `FuncionService` con la misma regla de «Abrir»: no guarda nada y el evento abierto sigue siendo el mismo (prueba)
  - En Inicio, «+ Nuevo evento» queda deshabilitado mientras hay una pelea sin cerrar y dice por qué, con el mismo texto que «Abrir»; al cerrar la pelea se habilita (prueba)
  - Capturas en claro y oscuro y design-critic SHIP
  - Si «Nuevo evento» ya estaba abierta, Crear dice que hay una pelea sin cerrar y conserva lo escrito (prueba)
  - El ADR 0011 dice la regla nueva: con una pelea sin cerrar no se crea otro evento
  - `LiveRefreshTest`, `EnVivoAjusteTest` y `EnVivoClubTest` solo cambian el orden de sus datos (crean el evento antes de abrir la pelea); ninguna aserción cambia
- **Tests:** crearConUnaPeleaSinCerrarNoCambiaElEventoAbierto, inicioDicePorQueNoSePuedeCrearOtroEvento
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.inicio.*' --tests 'com.sigebox.central.service.*'`
- **Next step:** `EventoNuevoConPeleaTest`: con una pelea activa, crear otro evento y leer el abierto

## DSK-144 · Editar inscrito: cancelar el aviso no pierde el nombre y no ofrece un cambio que fallará

- **Type:** fix
- **Priority:** P2
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §B · observaciones de la revisión de DSK-130
- **Depends on:** DSK-130
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/test/java/com/sigebox/central/ui/torneo/EditarInscritoAvisoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/TorneoService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: list · Hero: la tabla de divisiones
  - Si se corrige el nombre y también la división, y se cancela el aviso del cambio de división, la pantalla dice que no se guardó nada (prueba)
  - Un inscrito que no puede salir de su división (ya tiene un resultado) no ofrece otra división en «Editar» y dice por qué; el nombre y el club sí se corrigen (prueba)
  - Capturas en claro y oscuro y design-critic SHIP
- **Tests:** cancelarElAvisoDiceQueNoSeGuardo, conResultadoEditarNoOfreceOtraDivision
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** `EditarInscritoAvisoTest`: editar con otra división y cancelar el aviso

## DSK-145 · Detalles de torneo: un solo diálogo de resultado de papel y destinos que sí admiten

- **Type:** fix
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §E · docs/design/v7.md §8.4 receta 25 · observaciones de la revisión de DSK-138 y DSK-144
- **Depends on:** DSK-138, DSK-144
- **Paths:** central/src/main/java/com/sigebox/central/ui/torneo/ResultadoPapelDialog.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/SesionesScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/test/java/com/sigebox/central/ui/torneo/DetallesTorneoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/TorneoService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: la de v7.md §8.4 receta 25 · Hero: el ganador con su esquina
  - Sesiones usa el mismo diálogo de papel que la Llave, con el ganador y su nombre completo (prueba)
  - El diálogo dice «Pelea N · división» desde Sesiones y «Semifinal 1 · división» desde la Llave, que nombra por ronda (prueba)
  - La lista de «Ganador» no muestra una opción vacía recortada
  - «Editar inscrito» no ofrece una división donde ya no cabe nadie (prueba)
  - Capturas en claro y oscuro y design-critic SHIP
- **Tests:** elResultadoDePapelDiceQuePeleaEs, sesionesUsaElMismoDialogoConElNombreCompleto, editarNoOfreceUnaDivisionSinLugar
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** `DetallesTorneoTest`: abrir el resultado de papel y buscar «Pelea N · división»

## DSK-146 · Restos del tema anterior en oscuro: En vivo, Jueces y barras de desplazamiento

- **Type:** fix
- **Priority:** P2
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/pantallas.md, hallazgo 6 · docs/design/v7.md §5.6, §5.7 y §8.4
- **Depends on:** QA-016
- **Paths:** central/src/main/resources/com/sigebox/central/v7-envivo.css, central/src/main/resources/com/sigebox/central/v7-jueces.css, central/src/main/resources/com/sigebox/central/v7-shell.css, central/src/test/java/com/sigebox/central/ui/theme/RestosOscuroV7Test.java
- **Reads:** docs/design/v7.md, central/src/main/resources/com/sigebox/central/v7.css, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: las de En vivo y Jueces de v7.md §8 · Hero: no cambia
  - En vivo en oscuro: el aviso «Juez N sin conexión», las etiquetas «En espera» y «Sin conexión» y el foco del botón principal usan variables -sg7-; nada casi negro ni dorado (prueba)
  - Jueces en oscuro: la lista «Red de esta laptop» y el ícono sin conexión usan variables -sg7- (prueba)
  - Las barras de desplazamiento de la central siguen el tema en claro y oscuro (prueba)
  - No cambian datos, flujo ni textos; las pruebas existentes siguen verdes sin editarlas; capturas en claro y oscuro y design-critic SHIP
- **Tests:** enVivoOscuroNoUsaColoresAnteriores, juecesOscuroNoUsaColoresAnteriores, lasBarrasDeDesplazamientoSiguenElTema
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*'`
- **Next step:** `RestosOscuroV7Test`: abrir En vivo en oscuro y leer el fondo del aviso

## DSK-147 · A 1100 px nada se corta: la dirección de Jueces, la leyenda de En vivo y el encabezado de Divisiones

- **Type:** fix
- **Priority:** P1
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/design/v7.md §5.17 y §8.2 · observaciones de la revisión de diseño de DSK-146
- **Depends on:** DSK-146
- **Paths:** central/src/main/java/com/sigebox/central/ui/setup/SetupScreen.java, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/main/resources/com/sigebox/central/v7-divisiones.css, central/src/test/java/com/sigebox/central/ui/theme/VentanaMinimaV7Test.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: las de Jueces, En vivo y Divisiones de v7.md §8 · Hero: no cambia
  - Jueces a 1100 × 700 muestra completa la dirección con una IP de 15 caracteres y un puerto de 5 cifras: es lo que el juez teclea (prueba)
  - En vivo a 1100 × 700 no parte las palabras de la leyenda (Enviado, Corregido, Tardío, Calificando) (prueba)
  - Divisiones a 1100 × 700 muestra completos el eyebrow y el contador de su encabezado (prueba)
  - Las pruebas existentes siguen verdes sin editarlas; capturas en claro y oscuro y design-critic SHIP
- **Tests:** laDireccionDeLosJuecesSeLeeCompleta, laLeyendaDeEnVivoNoParteSusPalabras, elEncabezadoDeDivisionesNoSeCorta
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*' --tests 'com.sigebox.central.ui.setup.*' --tests 'com.sigebox.central.ui.rounds.*' --tests 'com.sigebox.central.ui.torneo.*'`
- **Next step:** `VentanaMinimaV7Test`: Jueces a 1100 px con «192.168.100.138 : 53079» y comparar el texto pintado

## DSK-148 · Pasar a la siguiente pelea de una cartelera no puede trabar la central

- **Type:** fix
- **Priority:** P1
- **Estimate:** 0.25 d
- **Rubric / Spec:** observación de la revisión de DSK-143 (candados de `FuncionService.siguiente`)
- **Depends on:** DSK-143
- **Paths:** central/src/main/java/com/sigebox/central/service/FuncionService.java, central/src/test/java/com/sigebox/central/service/SiguienteSinBloqueoTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/FightService.java, central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/db/Database.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - `FuncionService.siguiente` toma los candados en el orden de `crear`, `abrir` y `CombateService.pelearEnVivo`: `FuncionService`, `FightService` y la base (prueba)
  - Con otra lectura de `FightService` a la mitad, pasar a la siguiente pelea termina y la pelea queda creada (prueba con límite de tiempo)
  - La cartelera, los lugares copiados y la bitácora quedan igual que antes
- **Tests:** pasarALaSiguienteNoSeTrabaConUnaLecturaEnCurso
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.service.*'`
- **Next step:** `SiguienteSinBloqueoTest`: un hilo dentro de `FightService` y otro en `siguiente`

## DSK-149 · Un teléfono que vuelve de una pelea ya cerrada se entera de que cambió la división

- **Type:** fix
- **Priority:** P1
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/spec.md §C · criterio 6 de DSK-132 · observación de su revisión
- **Depends on:** DSK-132
- **Paths:** central/src/main/java/com/sigebox/central/server/JudgeHub.java, central/src/test/java/com/sigebox/central/server/VolverTrasCambioTest.java
- **Reads:** core/schemas/README.md, central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/db/LugarJuezRepository.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Un juez aprobado en una pelea cerrada con resultado se queda sin conexión; su lugar se copia a la siguiente de la división y esa se cambia por una de otra división: al volver recibe `DIVISION_ENDED` y puede Unirse de nuevo (prueba)
  - Si la pelea nueva es de la misma división, sigue recibiendo `NEXT_FIGHT`; si todavía no hay otra en vivo, no se le avisa antes de tiempo (prueba)
  - Solo se avisa a la misma llave que tenía el lugar; ningún juez ve tarjetas de otro y ninguna calificación enviada se pierde
  - El protocolo no cambia; revisión de `security-reviewer` porque toca `JudgeHub`
- **Tests:** elQueVuelveDeUnaPeleaCerradaSeEnteraDelCambioDeDivision, siLaNuevaEsDeLaMismaDivisionPasaAElla
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.central.it.CambiarPeleaIT' --tests 'com.sigebox.central.service.CambiarPeleaTest'`
- **Next step:** `VolverTrasCambioTest`: cerrar A, desconectar, poner B, cambiar a C de otra división y mandar `HELLO(A)`

## AND-058 · Box Juez: foco de teclado visible en todos los botones y «JUEZ N» completo con letra grande

- **Type:** fix
- **Priority:** P2
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/design/v7.md §4.3 y §8.4 · observaciones de las revisiones de AND-056 y AND-057
- **Depends on:** AND-057
- **Paths:** android/app/src/main/res/values/themes.xml, android/app/src/main/res/layout/view_top_bar.xml, android/app/src/main/java/com/sigebox/juez/ui/TopBar.java, android/app/src/test/java/com/sigebox/juez/ui/FocoYBarraV7Test.java
- **Reads:** docs/design/v7.md, android/app/src/main/res/values/colors_v7.xml
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: las de v7.md §8.1, sin cambiar la composición · Hero: no cambia
  - Los botones de la app muestran al enfocarlos con teclado un anillo del color del texto con una línea de superficie, en claro y oscuro, nunca dorado (prueba)
  - Con la letra del sistema al 200 % y a 390 dp de ancho, la barra muestra «JUEZ 2» completo, junto al estado de conexión y el «?», sin encimarse (prueba)
  - A letra normal la barra no cambia; las pruebas existentes siguen verdes sin editarlas; capturas en claro y oscuro y design-critic SHIP
- **Tests:** elFocoSeVeEnLosBotonesDeLaApp, juezSeLeeCompletoConLetraAl200
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.ui.*'`
- **Next step:** `FocoYBarraV7Test`: barra unida a letra 2x y leer si «JUEZ 2» se recorta

## DSK-150 · Box Central: detalles que dejó el barrido final

- **Type:** fix
- **Priority:** P2
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/barrido.md, D1 a D10 · docs/design/v7.md §8.2
- **Depends on:** QA-017
- **Paths:** central/src/main/resources/com/sigebox/central/app.css, central/src/main/resources/com/sigebox/central/v7-evento.css, central/src/main/resources/com/sigebox/central/v7-llave.css, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/ConcentradoScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/main/java/com/sigebox/central/ui/result/ResultTable.java, central/src/main/java/com/sigebox/central/ui/rounds/RoundsScreen.java, central/src/main/java/com/sigebox/central/ui/log/LogScreen.java, central/src/main/resources/com/sigebox/central/v7-bitacora.css, central/src/test/java/com/sigebox/central/ui/DetallesBarridoV7Test.java, central/src/main/java/com/sigebox/central/ui/theme/Modal.java
- **Reads:** docs/design/v7.md, docs/specs/014-correcciones-uso/barrido.md, central/src/main/java/com/sigebox/central/ui/funcion/FuncionScreen.java, central/src/main/resources/com/sigebox/central/v7-evento-nuevo.css
- **Freeze-Allowed:** no
- **Acceptance:**
  - Recipe: las de v7.md §8.2, sin cambiar la composición · Hero: no cambia
  - En oscuro, el ícono de «Reporte del evento», «Sortear» y «Bloquear sorteo» se lee sobre el botón marino, y el botón ⋯ con su menú abierto usa los tonos v7 (prueba)
  - Los contadores de «Base del evento» se ven como los de Nuevo evento en los dos temas (prueba)
  - A 1280 × 800 una llave de cuatro se ve completa, sin barra de desplazamiento, y antes de sortear no queda una franja vacía debajo (prueba)
  - El nombre del juez no se corta si la tabla de Resultado tiene espacio; a 1100 × 700 «Categoría» y el detalle de la Bitácora se leen completos (prueba)
  - A 1100 × 700, la barra «Combate seleccionado» muestra los dos nombres completos; la línea del bloqueo, la semilla y el texto del buscador de Divisiones no se cortan (prueba)
  - El aviso dice «Falta la tarjeta del juez 3» (prueba)
  - D9, visto en DSK-151: un diálogo con texto largo se ve completo si cabe en la ventana. Hoy sale la barra de desplazamiento y tapa la última línea (causa probable, sin comprobar: `Modal` pide el alto a 512 px sin descontar el borde del cuadro), por ejemplo en «¿Restaurar este respaldo?» a 1100 × 700 (prueba)
  - Las pruebas existentes siguen verdes sin editarlas; capturas a 1280 y 1100 en los dos temas y design-critic SHIP
- **Tests:** losIconosSeLeenSobreElMarinoEnOscuro, losContadoresDeLaBaseSonV7, laLlaveDeCuatroSeVeCompleta, losNombresNoSeCortanSiHayEspacio, laBarraDelCombateMuestraLosDosNombres, elAvisoDiceDelJuez, elDialogoLargoSeVeSinBarraSiCabe
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.*'`
- **Next step:** `DetallesBarridoV7Test`: medir el trazo del ícono de «Bloquear sorteo» en oscuro

## AND-059 · Un teléfono de repuesto manda la tarjeta final

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/ · docs/specs/008-box-central/spec.md §Volver al lugar · encontrado al comprobar el runbook (PR #382)
- **Depends on:** none
- **Paths:** android/app/src/main/java/com/sigebox/juez/finalcard/AutoFinalCard.java, android/app/src/main/java/com/sigebox/juez/finalcard/FinalCardStatus.java, android/app/src/main/java/com/sigebox/juez/score/OwnCards.java, docs/specs/004-eventos/plan.md, android/app/src/test/java/com/sigebox/juez/finalcard/AutoFinalCardRepuestoTest.java, central/src/test/java/com/sigebox/central/server/RepuestoTarjetaFinalTest.java
- **Reads:** central/src/main/java/com/sigebox/central/server/JudgeHub.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Un teléfono sin rounds en su bandeja arma la tarjeta final con las tarjetas propias que trae el `STATE`, tanto si llega con la pelea terminada como a media pelea (prueba)
  - Lo que el juez marcó en ese teléfono manda siempre sobre el `STATE`; un round sin `ACK` hace esperar; si falta un round en los dos lados no se manda (prueba)
  - Las tarjetas de una pelea o de otro lugar nunca se usan, tampoco las que ese teléfono mandó desde otro lugar (prueba)
  - Si la central rechazó un round marcado en ese teléfono y guarda otro puntaje, no se firma (prueba)
  - El repuesto firma los rounds que la central ya tenía de ese lugar sin que el juez los confirme otra vez; queda escrito en la tabla de amenazas de `docs/specs/004-eventos/plan.md`
  - La central deja cambiar el teléfono tras el último round y acepta la tarjeta final firmada con la llave nueva (prueba; la central no cambia)
  - `core` y el protocolo no cambian; revisión de security-reviewer
- **Tests:** elRepuestoQueLlegaConLaPeleaTerminadaMandaLaTarjetaFinal, elRepuestoAMediaPeleaJuntaLosRoundsDeLaCentralConLosSuyos, loQueElJuezMarcoEnEsteTelefonoMandaSobreElState, unRoundRechazadoNoSeFirmaConOtroPuntaje, elRepuestoAprobadoTrasElUltimoRoundFirmaConLasTarjetasQueLeDevuelveLaCentral
- **Verify:** `android/gradlew -p android :app:testDebugUnitTest --tests 'com.sigebox.juez.finalcard.*' --tests 'com.sigebox.juez.score.*' && central/gradlew -p central test --tests '*RepuestoTarjetaFinalTest' --tests '*JudgeHubVueltaTest'`
- **Next step:** `AutoFinalCardRepuestoTest`: bandeja vacía, `STATE` terminado con tres tarjetas y se espera una tarjeta final

## DSK-153 · Una pelea cerrada sin ganador no detiene su llave

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.5 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/ · docs/specs/012-evento-torneo/ · encontrado al comprobar el runbook (PR #382)
- **Depends on:** AND-059
- **Paths:** central/src/main/java/com/sigebox/central/service/CombateService.java, central/src/main/java/com/sigebox/central/service/SesionService.java, central/src/main/java/com/sigebox/central/service/PeleasDelEvento.java, central/src/main/java/com/sigebox/central/export/ReporteSesion.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionScreen.java, central/src/main/java/com/sigebox/central/ui/funcion/FuncionView.java, central/src/main/java/com/sigebox/central/ui/inicio/InicioQuery.java, central/src/main/java/com/sigebox/central/ui/result/ReporteDelEvento.java, central/src/main/java/com/sigebox/central/ui/torneo/DivisionesScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/LlaveView.java, central/src/main/java/com/sigebox/central/ui/torneo/SesionesScreen.java, central/src/main/java/com/sigebox/central/ui/torneo/TorneoQuery.java, central/src/main/resources/com/sigebox/central/v7-llave.css, central/src/main/resources/com/sigebox/central/v7-sesiones.css, central/src/test/java/com/sigebox/central/service/PeleaSinGanadorTest.java, central/src/test/java/com/sigebox/central/ui/torneo/SesionSinGanadorTest.java, central/src/test/java/com/sigebox/central/ui/torneo/LlaveSinGanadorTest.java, central/src/test/java/com/sigebox/central/ui/funcion/EventoSinGanadorTest.java, docs/DESIGN.md, docs/runbook.md
- **Reads:** central/src/main/java/com/sigebox/central/service/TorneoService.java, central/src/main/java/com/sigebox/central/service/TerminationService.java
- **Freeze-Allowed:** no
- **Acceptance:**
  - Es una sola tarea porque el estado nuevo entra en un `switch` que no compila si le falta una pantalla; cada archivo cambia pocas líneas
  - Una pelea cerrada con «Sin decisión» u «Otro» dice «Sin ganador», no «En vivo», en Evento, Sesiones, Llave y los reportes; cuenta como evento empezado y no como resuelta (prueba)
  - Sesiones y Llave ofrecen «Capturar resultado de papel» para ella y no «Pelear en vivo»; al capturarlo el ganador avanza y el reporte del evento se habilita (prueba)
  - Al anular ese papel vuelve a «Sin ganador» y se puede capturar otra vez (prueba)
  - La llave sigue sin poder desbloquearse, y el motivo no dice que hay una pelea en vivo (prueba)
  - «Sin ganador» queda en la tabla de estados de `docs/DESIGN.md`; capturas en claro y oscuro y design-critic SHIP
  - `docs/runbook.md` (después de fusionar el PR #382) deja de avisar de las dos fallas y dice que cada teléfono necesita el APK nuevo
  - `docs/runbook.md` dice qué hacer si la IP de la laptop cambia (DSK-154): los jueces ya unidos vuelven con «Nuevo código» y la dirección nueva
- **Tests:** unaPeleaCerradaSinGanadorNoSigueEnVivoYSeCapturaEnPapel, alAnularElPapelVuelveASinGanador, laPeleaCerradaSinGanadorOfreceSoloCapturarElPapel, elCombateSinGanadorSeCapturaEnPapelYSuGanadorAvanza, elEventoDiceSinGanadorYPideCapturarSuPapel
- **Verify:** `central/gradlew -p central test --tests '*SinGanadorTest' --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.ui.torneo.*' --tests 'com.sigebox.central.ui.funcion.*' --tests 'com.sigebox.central.export.*'`
- **Next step:** `PeleaSinGanadorTest`: cerrar en vivo con «Sin decisión» y esperar «Sin ganador»

## DSK-154 · La dirección para los jueces sigue a la red de la laptop

- **Type:** bug
- **Priority:** P0
- **Estimate:** 0.25 d
- **Rubric / Spec:** docs/specs/014-correcciones-uso/ · visto en uso el 2026-12-29: la central mostraba una IP del día anterior y ningún teléfono la encontraba
- **Depends on:** none
- **Paths:** central/src/main/java/com/sigebox/central/ui/setup/SetupScreen.java, central/src/main/java/com/sigebox/central/App.java, central/src/test/java/com/sigebox/central/ui/setup/DireccionDeRedTest.java
- **Reads:** central/src/main/java/com/sigebox/central/service/FightService.java#localAddresses
- **Freeze-Allowed:** no
- **Acceptance:**
  - Si la IP que muestra la central ya no es de la laptop, Jueces, la barra lateral y la ayuda pasan solas a la IP actual, sin reiniciar (prueba)
  - Los QR y los códigos se emiten otra vez con la IP nueva (prueba)
  - Si la red elegida en «Red de esta laptop» sigue activa, no cambia aunque aparezca otra (prueba)
  - Un corte breve sin ninguna red no cambia la dirección ni los códigos (prueba)
- **Tests:** alCambiarLaRedLaDireccionYLosQrUsanLaIpNueva, laRedElegidaSeConservaMientrasSigaActiva, unCorteBreveNoCambiaLaDireccionNiLosCodigos
- **Verify:** `central/gradlew -p central test --tests 'com.sigebox.central.ui.setup.*' --tests '*LiveRefreshTest'`
- **Next step:** `DireccionDeRedTest`: abrir Jueces con una IP, cambiar la lista de IP y esperar la nueva
