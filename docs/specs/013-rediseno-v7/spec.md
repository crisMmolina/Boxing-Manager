# Spec 013 · Rediseño v7 «Rojo, blanco y azul» (Box Juez y Box Central)
- Status: draft (pedido 2026-12-21: «es un rediseño para la app, necesito que todo ese rediseño lo conviertas en tareas para que se pueda trabajar con los agentes, todo debe meterse») · Owner: cris (`android/`) y zoe (`central/`) · PROJECT principles: 1, 2, 3, 4
- Referencias (en el repo, son la fuente visual de cada tarea): `docs/specs/013-rediseno-v7/referencias/`, exportadas del artefacto «Rediseño SIGEBOX · Box Juez y Box Central».
  - `marca.pdf` (1 p.): logo, paleta, tipografía, íconos de cada app, estados.
  - `box-juez-telefono.pdf` (8 p.): Antes de empezar, Unirme, Esperando aprobación, Puntuar, Tu tarjeta, Round tardío, Desempate, Espera la siguiente pelea.
  - `box-central-laptop.pdf` (5 p.): Eventos, Datos del evento, Conecta a los jueces, En vivo, Resultado.
  - `torneo.pdf` (3 p.): Divisiones, Llave, Sesiones.
- Alcance: **las dos apps y la marca**. Todo lo que muestran las 17 pantallas entra al backlog.
- Depende de la spec 012 «Un evento es un torneo» (cris, 2026-12-21; tareas DSK-088 a DSK-098, CORE-017, AND-043, QA-014). La spec 013 viste lo que deja la 012 y **no cambia su comportamiento**.

## Relación con la spec 012
Las maquetas se dibujaron antes de la spec 012. Donde chocan, manda la 012 (comportamiento) y la 013 pone el look:

| Maqueta | Spec 012 | Cómo queda en la 013 |
|---|---|---|
| Barra: Evento · Jueces · En vivo · Resultado, y abajo Torneo · Sesiones | Evento → Divisiones → Sesiones → Jueces → En vivo → Resultado (DSK-093) | El orden de la 012 con el look de la maqueta (DSK-100, después de DSK-093 y DSK-098) |
| «Datos del evento» con cartelera a mano, «+ Agregar pelea» y «Saltada» | Todo evento es un torneo; Evento es la puerta del torneo (DSK-092) | La tabla muestra las peleas del evento (`PeleasDelEvento`); «+ Agregar pelea» y «Saltada» solo en eventos anteriores (DSK-102, después de DSK-092) |
| «Desbloquear llave… (nuevo)» en el menú ⋯ de Divisiones | «Desbloquear sorteo» en la Llave, con motivo (DSK-097) | Las dos entradas abren el mismo diálogo de DSK-097; DSK-107 solo agrega la del menú |
| Resultado: «Al cerrar, sigue con la siguiente pelea en Evento» | Resultado ofrece la siguiente pelea del evento (DSK-091) | El flujo de la 012 con el look de la maqueta (DSK-105, después de DSK-091) |
| Inicio: evento en curso y anteriores | Estado, divisiones y «N de M peleas» de cada evento (DSK-094) | Los datos de la 012 en la tarjeta y la lista de la maqueta (DSK-101, después de DSK-094) |
| Club bajo el nombre | Toda pelea es un combate con peleadores que ya tienen club | El club sale de `peleador.club`; solo el protocolo cambia (ADR 0009) |
| — | «Terminó tu división» en el teléfono (AND-043) | Usa la familia v7 (AND-053) |

## Problem
La v5 (central) y la v6 «Esquina» (juez) dejaron dos looks distintos: la central sobre superficies claras con dorado de acento, y el teléfono con superficie `arena` negra y Barlow Condensed. Faltan una marca y un logo propios (hoy solo hay un logo «Box Juez» y la hoja membretada de los PDF). El rediseño unifica las dos apps bajo una sola marca, SIGEBOX: rojo, blanco y azul, donde el rojo y el azul siguen siendo las esquinas y el marino es la app. También agrega piezas de uso que hoy faltan: el código de 6 casillas, «Borrar los dos», la lista de rounds enviados, «Visto hace N s», las cifras del evento y de las divisiones, y Desbloquear llave.

## Stories
- Como organizador, quiero que la central y el teléfono se vean del mismo producto, para que los jueces reconozcan la app que les pido instalar.
- Como juez, quiero escribir el código en 6 casillas y ver mi huella en 4 grupos, para compararla con la de la mesa sin equivocarme.
- Como juez, quiero ver las dos esquinas lado a lado con su color y el nombre del peleador, borrar los dos números de un toque y ver los rounds que ya envié.
- Como mesa, quiero ver en la barra lateral cuántos jueces están conectados y la dirección de la central, en cualquier pantalla.
- Como mesa, quiero ver en Inicio el evento en curso con sus cifras y los anteriores.
- Como mesa de torneo, quiero ver las cifras del torneo, filtrar por rama y desbloquear una llave desde su menú en Divisiones.

## Qué cambia respecto a v5 / v6

| Hoy | v7 | Decisión |
|---|---|---|
| Juez: superficie `arena` negra (v6 §13). Central: claro con dorado | Fondo **Niebla** `#F3F5F9`, tarjetas **Blanco** `#FFFFFF`, barras y botones **Marino** `#0A1F44` | Una sola familia en las dos apps |
| Guinda y azul de esquina de v4 | **Rojo esquina** `#B22234` y **Azul esquina** `#1F4FA8` | Siguen significando solo Roja y Azul, más la acción principal en rojo (ver la primera pregunta abierta) |
| Barlow Condensed (números y marca) e Inter (texto) | **Montserrat ExtraBold** para títulos (mayúsculas) y números con cifras tabulares; **Montserrat Medium** para el texto | Fuente OFL incluida en las dos apps |
| Logo «Box Juez» y marca en texto inclinado | Logo **SIGEBOX**: un ring visto desde arriba con la esquina roja y la azul en diagonal; ícono Box Juez (fondo rojo) y Box Central (fondo blanco) | La marca va como dibujo vectorial, no como texto en cursiva (NoItalicTest sigue) |
| Rojo nunca es color de botón (v5 §2, v6 tabla de tendencias) | La acción principal de la pantalla es roja (Escanear QR, + Nuevo evento, Iniciar pelea, Cerrar round, Pelear en vivo, + Nueva división); el resto es marino o contorno | **Cambia una regla fijada por pruebas**: necesita la decisión de un humano |
| Estados con texto | Estados con ícono en círculo de color suave y sin texto (conectado, esperando, sin conexión), más un punto de color con texto en las tablas | — |

## Inventario: pantalla → referencia → qué hay hoy → tarea

| Pantalla (referencia) | Hoy | Nuevo comportamiento | Tarea |
|---|---|---|---|
| Marca (marca p.1) | Logo «Box Juez», hoja membretada | Logo SIGEBOX, íconos de las dos apps, Montserrat; guía en `docs/design/v7.md` | DSN-010, DSN-011, AND-044, DSK-099 |
| Antes de empezar (juez p.1) | `TermsActivity`: un bloque de texto, casilla y botón | 4 tarjetas con ícono; enlace «Leer los términos completos» | AND-046 |
| Unirme (juez p.2) | `JoinActivity`: un campo de código agrupado «123 456» | **6 casillas** de un dígito | AND-047 |
| Esperando aprobación (juez p.3) | `WaitingActivity`: huella, lugar, Cancelar | «TU LUGAR · JUEZ N»; huella en **4 grupos de 4**; **3 puntos animados** | AND-048 |
| Puntuar (juez p.4) | `ScoreActivity`: tarjetas de esquina sobre arena, anillo | Tarjetas lado a lado sobre Niebla, barra segmentada, **«Borrar los dos»**, **lista de rounds enviados**, aviso «Revisa los dos números antes de enviar» | AND-049 |
| Tu tarjeta (juez p.5) | `ConfirmSheet` + `HoldToSendButton` (mantener para enviar) | Barra que se llena de rojo a marino; «TU TARJETA · Pelea N · Round N de M» | AND-050 |
| Round tardío (juez p.6) | `LateScoreActivity` | Encabezado ámbar; línea «La mesa no puede seguir la pelea hasta recibir este round.» | AND-051 |
| Desempate (juez p.7) | `TiebreakActivity` con mantener | Tarjetas grandes «GANA ROJA / GANA AZUL» con palomita | AND-052 |
| Espera la siguiente pelea (juez p.8) | `NextFightActivity` + `FightCard` | Aviso verde «Pelea N terminada. Tus tarjetas ya llegaron a la central.»; tarjeta con VS; «Deja la app abierta.»; **club** de cada esquina | AND-053 (club: AND-054) |
| Shell de la central (central p.2–5, torneo) | `SideNav` v5, `PageHeader` | Bloque «EVENTO · nombre», pasos con ✓, Torneo y Sesiones, Inicio y Bitácora abajo, **chip «3/3 · IP:puerto»**; el orden de la barra es el de la spec 012 | DSK-100 |
| Eventos (central p.1) | `InicioScreen` tras DSK-094 | Tarjeta «En curso» con **3 cifras** (peleas, cerradas, pelea actual); lista **Anteriores** con estado y «Ver cartelera»; barra superior con Términos y ? | DSK-101 |
| Evento (central p.2, «Datos del evento») | `FuncionScreen` tras DSK-092 (puerta del torneo) | Tarjeta «Siguiente pelea · N de M»; base del evento; resumen del torneo en cifras; tabla de las peleas del evento con franjas de esquina y estado con punto | DSK-102 |
| Conecta a los jueces (central p.3) | `SetupScreen` (QR, código, aprobar) | Una tarjeta por juez con 3 estados; huella en 4 grupos; **«Visto hace N s»** (`JudgeHub.vistos` ya existe); línea «Falta conectar…» | DSK-103 |
| En vivo (central p.4) | `RoundsScreen` + `DescuentosPanel` + `RoundShortcuts` | Tres tarjetas (Roja · Round · Azul); atajo `Ctrl ⇧ Enter` visible; matriz «Tarjetas recibidas» con íconos y leyenda; **club** | DSK-104 (club: DSK-110, sin migración) |
| Resultado (central p.5) | `ResultStepScreen` + `ResultTable` + exportar | Banner del ganador en el color de su esquina con marcador «2:1»; tabla R/A por round; «Tarjetas finales firmadas: N de M»; PDF · CSV · Excel juntos | DSK-105 |
| PDF y reportes | Hoja membretada con el logo anterior (DSK-068) | Logo y colores v7 en las exportaciones | DSK-106 |
| Divisiones (torneo p.1) | `DivisionesScreen`: filtros Todas / Sin sortear / En curso / Terminadas, buscador | **4 cifras** (divisiones, inscritos, llaves bloqueadas, campeones); filtros **Varonil / Femenil**; **barra de avance**; menú ⋯ | DSK-107 |
| Desbloquear llave (torneo p.1, «(nuevo)») | DSK-097 lo pone en la Llave | Entrada «Desbloquear sorteo» también en el ⋯ de Divisiones, con el mismo diálogo | DSK-107 |
| Llave (torneo p.2) | `LlaveScreen` + `LlaveView` (zoom, Mover de lugar, papel) | Línea de bloqueo «Bloqueada el … · sorteo N · motivo»; tarjetas con insignia de método; barra «Combate seleccionado» | DSK-108 |
| Sesiones (torneo p.3) | `SesionesScreen` (Alt + flecha, PDF, Excel) | Tarjeta por sesión con «N de M con resultado»; resultado en el color del ganador; insignia «papel»; «Por definir» con explicación | DSK-109 |

## Acceptance criteria (EARS)
- The system shall definir los tokens v7 (Rojo esquina `#B22234`, Azul esquina `#1F4FA8`, Marino `#0A1F44`, Blanco `#FFFFFF`, Niebla `#F3F5F9` y los derivados que mida DSN-010) con **nombres nuevos** en las dos apps, sin cambiar el valor de ningún token v4, v5 ni v6.
- The system shall cumplir AA (4.5:1 en texto, 3:1 en texto grande e íconos) en cada par de tokens v7 que use una pantalla, con una prueba de contraste por app.
- The system shall incluir Montserrat (ExtraBold y Medium, con su licencia OFL) en las dos apps y mostrar con cifras de ancho fijo todos los números que cambian (puntos, rounds, cifras).
- The system shall mostrar el logo SIGEBOX como dibujo vectorial: en la barra de la central y en Inicio, en la barra del juez («BOX JUEZ») y como ícono de cada app.
- When el juez escribe el código, the system shall usar 6 casillas de un dígito: avanzar al escribir, retroceder al borrar y aceptar pegar los 6 dígitos de una vez.
- When el juez pulsa «Borrar los dos», the system shall vaciar las dos esquinas del round abierto y desactivar Enviar.
- The system shall listar en Puntuar los rounds ya enviados por este juez con sus dos números, sin totales.
- While una pelea está en curso, the system shall no mostrar totales ni ganador en ninguna pantalla (principio 3; las pruebas actuales lo siguen comprobando).
- The system shall mostrar en la barra lateral de la central los jueces conectados sobre los esperados y la dirección `IP:puerto` en todas las pantallas de un evento.
- When la mesa elige «Desbloquear sorteo», the system shall pedir confirmación, desbloquear con `TorneoService.desbloquear`, registrarlo en la bitácora y negarlo con su motivo si un combate ya tiene resultado (DSK-085).
- When el sistema pide reducir movimiento, the system shall mostrar sin animación los puntos de espera, la barra de mantener y los números.
- The system shall conservar los ids de vista, los textos y el comportamiento que prueban las pruebas actuales, salvo las aserciones visuales que esta spec retira (abajo).
- The system shall dejar capturas de cada pantalla en `.uak-shots/<ID>/`, con su página de referencia, y el SHIP de design-critic.

## Pruebas actuales que el rediseño contradice
Las tareas que las tocan **no pueden cerrarse sin que un humano lo permita**: `UAK_HUMAN=<cris|zoe> bash .uak/bin/uak allow <ID> --tests --reason "spec 013: <regla> se retira"`. Cada tarea nombra el archivo y el método que retira, y agrega la prueba v7 que lo reemplaza. Nunca se pasa una prueba cambiando el valor de un token viejo para que deje de detectar el cambio.

| Regla fijada hoy | Pruebas | Tarea que la retira |
|---|---|---|
| Puntuar se pinta sobre `arena` en claro y en oscuro | `android/.../score/ScoreV6Test#puntuarSePintaSobreArena`, `#enOscuroTambienEsArena`, y las de `PolishV6Test` que pidan arena | AND-049 |
| Round tardío, espera, términos y unirse con el look v6 | `late/LateV6Test`, `late/LatePolishV6Test`, `wait/WaitPolishV6Test`, `wait/FightCardV6Test`, `join/TermsPolishV6Test`, `join/JoinCornersV6Test`, `join/FlowV6Test` (solo las aserciones de color, superficie o fuente) | AND-046 a AND-053, cada una las de su pantalla |
| El campo de código es uno solo, agrupado «123 456» | `join/JoinCodeGroupTest`, `join/JoinCodeTest` (las que lean `join_code` como un `EditText`) | AND-047 |
| La guinda solo pinta la esquina roja | `central/.../ui/theme/ThemeTest#guindaIsOnlyTheRedCorner` (lee solo `app.css`) | No se retira: `app.css` no cambia. DSK-099 agrega la regla v7 sobre las hojas `v7*.css`: el rojo solo pinta la esquina roja y una acción principal por pantalla. Si la respuesta a la primera pregunta es «sin botones rojos», la regla v7 se vuelve «el rojo solo pinta la esquina roja» |
| Las pantallas v5 de la central | `inicio/InicioV5Test`, `funcion/FuncionV5Test`, `result/ResultV5Test`, `theme/V5ComponentsTest` (solo las aserciones visuales) | DSK-101, DSK-102, DSK-105, DSK-100 |

## Non-functional
- Contraste AA medido en cada par usado; objetivos táctiles de 48 dp o más en el teléfono (− y + de al menos 56 dp, como hoy).
- Mismo rendimiento: ninguna pantalla agrega trabajo en el camino `SUBMIT_ROUND` → `ACK` (≤ 1 s p95, sin cambios).
- Sin dependencias de código nuevas; Montserrat es un recurso OFL (los dos humanos lo aprueban al aprobar esta spec).
- Sin internet: las fuentes y el logo van dentro de cada app.

## Out of scope
- Cambiar el flujo de pantallas, los servicios o el cálculo del resultado: eso es de la spec 012. La 013 solo agrega el club al protocolo, si se aprueba el ADR 0009.
- Concentrado, Animación del sorteo, Bitácora, Terminación y diálogos que no aparecen en las referencias: heredan los tokens v7 a través del tema, sin rediseño propio.
- Migrar la app del juez a Compose.

## Open questions
Cada pregunta trae la lectura por defecto con la que están escritas las tareas.
- [x] **Botón principal rojo.** La hoja de marca dice «rojo es Roja, azul es Azul, y el marino es la app», pero las pantallas usan rojo en la acción principal. Por defecto: seguir las pantallas (una sola acción roja por pantalla) y retirar `guindaIsOnlyTheRedCorner` en DSK-099. · cris y zoe · aceptado por cris (2026-12-21)
- [x] **Modo oscuro.** Las referencias solo muestran claro, y hoy las dos apps tienen oscuro. Por defecto: se conserva, con una variante oscura derivada (Marino de fondo) que mide DSN-010. · cris y zoe · aceptado por cris (2026-12-21)
- [x] **Logo.** El artefacto lo marca como propuesta y pide el logo actual (PNG o SVG) para compararlo. Por defecto: se adopta el ring SIGEBOX. · cris y zoe · aceptado por cris (2026-12-21)
- [x] **Club en el teléfono y en En vivo.** Por defecto: se agrega como campo opcional del protocolo (ADR 0009, propuesto) con CORE-018, DSK-110 y AND-054; el club sale de `peleador.club`, sin migración. · cris y zoe · aceptado por cris (2026-12-21)
- [x] **Orden de la barra y Evento sin cartelera.** La maqueta es anterior a la spec 012. Por defecto: manda la 012 (orden Evento → Divisiones → Sesiones → Jueces → En vivo → Resultado; peleas del evento en vez de cartelera). · cris · aceptado por cris (2026-12-21)

## Decisiones de cris (2026-12-21)
cris aceptó como están todas las lecturas por defecto de §Open questions y las seis decisiones propias de la guía v7 (`docs/design/v7.md` §10, DSN-010):
1. «En vivo» es el único estado rojo fuera de la esquina.
2. La barra lateral activa lleva franja marino, no roja.
3. «Rechazar» y «Cancelar» van en contorno gris, no en rojo.
4. «BOX JUEZ» va en Montserrat ExtraBold sin cursiva.
5. La barra dice «Divisiones», no «Torneo».
6. Los enlaces van en color de texto con subrayado, no en azul.

Con esto, el ADR 0009 (club opcional en el protocolo) queda aceptado y CORE-018 puede empezar. Donde `docs/design/v7.md` diga «por confirmar con cris y zoe», vale como confirmado por cris; zoe puede reabrir cualquiera con un plan PR.
