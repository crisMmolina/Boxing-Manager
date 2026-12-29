<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/design/logo/sigebox-sobre-marino.svg">
  <img src="docs/design/logo/sigebox.svg" alt="SIGEBOX" width="280">
</picture>

**Torneos de box sin papel ni internet**

[Qué hace](#qué-hace) · [Empezar](#empezar) · [Probar sin teléfonos](#probar-sin-teléfonos) · [Arquitectura](#arquitectura) · [Problemas comunes](#problemas-comunes) · [Documentos](#documentos)

</div>

Cada juez califica los rounds en su teléfono Android. Una laptop con Windows recibe las tarjetas en 1 segundo o menos, calcula el resultado al cerrar la pelea y lo exporta. Todo viaja por el hotspot de un teléfono: no hace falta router ni internet.

SIGEBOX son dos apps:

- **Box Central**, en la laptop de la mesa: organiza el torneo y lleva las peleas.
- **Box Juez**, en el teléfono de cada juez: recibe los rounds y envía las tarjetas.

## Qué hace

- **Arma el torneo:** lee los inscritos de un Excel, crea las divisiones, sortea las llaves y ordena las peleas en sesiones.
- **Lleva la pelea en vivo:** de 1 a 5 jueces por pelea, con descuentos de punto y desempate.
- **Cuida las tarjetas:** si un teléfono pierde la conexión, guarda sus tarjetas y las reenvía al volver. La central guarda cada una antes de confirmarla.
- **Evita influencias:** ningún juez ve las tarjetas de otro, los totales ni el ganador durante la pelea.
- **También acepta papel:** los resultados de una pelea calificada en papel se capturan en la misma llave.
- **Exporta y respalda:** resultados en PDF, CSV y Excel; llaves, sesiones y avance del evento en PDF y Excel; y copia de toda la base.

## Empezar

### Requisitos

- **JDK 21** para arrancar Gradle. Los demás JDK que usa el proyecto (17 y 25) se descargan solos.
- **Android SDK** con la plataforma 37, solo para compilar Box Juez.
- **Git Bash** si trabajas en Windows.
- Internet la primera vez, para bajar Gradle y las dependencias.

Los comandos se corren desde la raíz del repo. Ajusta estas rutas a tu instalación:

```bash
# Windows (Git Bash)
export JAVA_HOME="/c/Program Files/Java/jdk-21"
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"

# macOS
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export ANDROID_HOME="$HOME/Library/Android/sdk"
```

### 1. Abre la central

```bash
central/gradlew -p central run
```

Escucha a los jueces en el puerto `8765`. Los datos se guardan en `%APPDATA%\SIGEBOX\sigebox.db` en Windows y en `~/.sigebox/sigebox.db` en macOS y Linux.

### 2. Instala la app del juez

Con un teléfono (Android 8.0 o posterior) conectado y la depuración USB activa:

```bash
android/gradlew -p android :app:assembleDebug
"$ANDROID_HOME/platform-tools/adb" install -r android/app/build/outputs/apk/debug/app-debug.apk
```

### 3. Lleva un evento

1. **Inicio** → **Nuevo evento:** nombre, fecha, rounds y jueces.
2. **Evento** → **Subir concentrado:** el Excel de inscritos. Revísalo y pulsa **Crear divisiones**.
3. **Divisiones:** abre cada división, pulsa **Sortear** y después **Bloquear sorteo**.
4. **Evento** → **Iniciar pelea.**
5. **Jueces:** cada juez se une con el QR o el código de 6 dígitos de su lugar. Apruébalos e inicia la pelea.
6. **En vivo:** abre y cierra cada round. Aquí también se aplican los descuentos.
7. **Resultado:** cuando lleguen las tarjetas finales, cierra la pelea, expórtala y sigue con la siguiente.

El concentrado es un `.xlsx` de hasta 5 MB y 5000 filas. Necesita estas columnas, en cualquier orden; `DIVISION` es el peso en kilos:

| NOMBRE COMPLETO | ALCALDIA/CLUB | RAMA | CATEGORIA | DIVISION |
|---|---|---|---|---|
| Ana Ficticia | Club Norte | Femenil | Sub 15 | 54 |

> [!IMPORTANT]
> Antes de un evento real, sigue el [runbook](docs/runbook.md): cubre el hotspot, el cortafuegos de Windows y qué hacer si algo falla.

## Probar sin teléfonos

`judge-sim` hace de jueces contra una central abierta y juega una pelea completa. El guion incluido es de **4 rounds y 3 jueces**, así que crea el evento con esos números.

```bash
central/gradlew -p central :judge-sim:installDist
central/judge-sim/build/install/judge-sim/bin/judge-sim \
  --script demo_data/pelea_referencia.json --codes CODIGO1,CODIGO2,CODIGO3
```

Usa los códigos de la pantalla **Jueces**, aprueba a cada juez y maneja los rounds desde **En vivo**. Al terminar muestra cuánto tardó la central en confirmar las tarjetas (p50 y p95).

| Opción | Para qué sirve | Por defecto |
|---|---|---|
| `--codes` | Códigos de 6 dígitos, de 1 a 5, separados por comas | — |
| `--script` | Guion de la pelea | — |
| `--host` | Dirección de la central | `localhost` |
| `--port` | Puerto de la central | `8765` |
| `--drop 60s` | Corta la conexión del juez 1 ese tiempo tras su primera tarjeta | sin corte |
| `--timeout 30m` | Tiempo máximo de la prueba | `30m` |

> [!TIP]
> Box Juez también corre en un emulador de Android. En **IP de la central** escribe la IP de tu computadora en la red, no `localhost`.

## Arquitectura

```mermaid
flowchart LR
    J["Box Juez<br/>(1 a 5 teléfonos)"] <-->|"WebSocket por el hotspot"| C["Box Central<br/>(laptop)"]
    C --> B[("SQLite")]
    C --> E["PDF · CSV · Excel"]
```

| Carpeta | Qué contiene | Tecnología |
|---|---|---|
| [`core/`](core) | Modelo, protocolo, validación y cálculo del resultado. Lo usan las dos apps | Java 17, Gson |
| [`android/`](android) | Box Juez | Java, Room, OkHttp, CameraX |
| [`central/`](central) | Box Central y el simulador `judge-sim` | Java 25, JavaFX, Javalin, SQLite |
| [`demo_data/`](demo_data) | Pelea de referencia y un ejemplo de cada mensaje | JSON |
| [`docs/`](docs) | Specs, decisiones, diseño y guías | Markdown |

`core`, `android` y `central` son tres proyectos de Gradle independientes. Un cambio en `core` afecta a las dos apps.

Reglas que sostienen el sistema:

- **Ninguna tarjeta se pierde en un corte.** El teléfono reenvía cada tarjeta hasta recibir confirmación, y la central la guarda en disco antes de confirmar.
- **El resultado se calcula en un solo lugar:** `ResultCalculator`, en `core`.
- **Cada teléfono firma su entrada y su tarjeta final** con una llave propia que no sale del dispositivo.
- **La central no confía en el mensaje** para saber quién es el juez: usa el lugar que la mesa aprobó.

El protocolo está en [`core/schemas/`](core/schemas/README.md) y las decisiones de diseño técnico en [`docs/adr/`](docs/adr).

## Pruebas

| Qué | Comando |
|---|---|
| Todo | `bash tools/smoke.sh` |
| Solo `core` | `core/gradlew -p core build` |
| Solo la app del juez | `android/gradlew -p android :app:assembleDebug :app:testDebugUnitTest` |
| Solo la central | `central/gradlew -p central build` |
| Una clase | `central/gradlew -p central test --tests 'com.sigebox.central.db.*'` |

`smoke.sh` omite Android si no encuentra el SDK. GitHub Actions prueba cada PR: `core` siempre, y `android` y `central` cuando cambian. `core` y `central` se prueban en Linux y Windows.

> [!NOTE]
> Las pruebas de la central abren ventanas. No uses el teclado ni el ratón mientras corren: si otra ventana queda al frente, fallan.

## Empaquetar la central

Solo en Windows:

```bash
central/gradlew -p central jpackage -PinstallerType=app-image
```

Crea la carpeta `central/build/jpackage/Box Central/`, que incluye Java. Cópiala a la laptop del evento y abre `Box Central.exe`.

El instalador `.msi` necesita WiX y todavía no se ha generado ni probado. Los detalles están en el [spike DSK-002](docs/spikes/DSK-002.md).

## Problemas comunes

| Qué pasa | Qué revisar |
|---|---|
| Un teléfono no encuentra la central | Que esté en el mismo hotspot, que la **Dirección para los jueces** sea la IP de la laptop en esa red y que el cortafuegos permita el puerto 8765 ([cómo hacerlo](docs/runbook.md)) |
| El simulador no se conecta con `localhost` | Que otro programa no use el puerto 8765. También puedes pasar la IP de la laptop con `--host` |
| Muchas pruebas de la central fallan a la vez | Que la pantalla esté desbloqueada y nadie use la computadora mientras corren |
| Gradle no arranca | Que `JAVA_HOME` apunte a un JDK 21 |

## Documentos

- [Runbook del evento](docs/runbook.md): red, instalación, respaldo y fallas.
- [Guion de la demo](docs/demo.md)
- [Diseño visual](docs/DESIGN.md)
- [Specs](docs/specs): las más recientes son [evento y torneo](docs/specs/012-evento-torneo/spec.md) y [correcciones de uso](docs/specs/014-correcciones-uso/spec.md).
- [Decisiones de arquitectura](docs/adr)
- [Reglas para agentes](AGENTS.md)
