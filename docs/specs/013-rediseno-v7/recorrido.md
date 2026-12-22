# Recorrido v7 · capturas frente a la referencia (QA-015)

Qué es: cada recorrido de prueba guarda una captura por pantalla de referencia, en claro y en oscuro, para compararla con las páginas de referencia de la v7. Las pruebas son `elRecorridoDelJuezGuardaOchoPantallas` (juez), `elRecorridoDeLaCentralGuardaOchoPantallas` (central, incluido Torneo) y `sinLaVariableSeSalta`. Los recorridos solo corren con `SIGEBOX_SCREENSHOTS=<carpeta>`; sin esa variable se saltan.

Capturas: `.uak-shots/QA-015/` (fuera de git). Datos ficticios. Corrida de referencia: commit `e04a118c` (rama `feat/qa-015`).

Cómo leer las diferencias:
- «decidido (spec 012)»: viene de una decisión ya tomada en `docs/specs/012-evento-torneo/spec.md`. No es un error de implementación.
- «PENDIENTE: tarea nueva o nota aceptada por cris o zoe»: no está decidido. Requiere una tarea nueva o que cris o zoe acepten la diferencia. Ninguna se aceptó aquí.
- P1: rompe el uso de la pantalla, un criterio de legibilidad o un requisito de la spec 012. P2: copy, adorno o detalle visual.

Fuente de referencia: `box-juez-telefono.pdf` (p1–p8), `box-central-laptop.pdf` (p1–p5), `torneo.pdf` (p1–p3) y `marca.pdf` (img6).

## Juez (Android) · `.uak-shots/QA-015/juez-*`

| Pantalla | Referencia | Captura claro / oscuro | Diferencias |
|---|---|---|---|
| p1 Antes de empezar | box-juez-telefono p1 | `juez-p1-antes-de-empezar-claro.png` / `-oscuro.png` | «BOX JUEZ» sin cursiva en la captura; la referencia la tiene en cursiva. PENDIENTE: decisión de §10.4 de `docs/design/v7.md` (P2). «Leer los términos completos» sale en subrayado oscuro (claro) o blanco (oscuro); la referencia lo tiene en azul. PENDIENTE: decisión de §10.6 (P2). «Leí y acepto» sin marcar y «Aceptar y continuar» deshabilitado; la referencia muestra el estado aceptado. PENDIENTE: estado aceptado no montado (P2). En oscuro, el texto de «Aceptar y continuar» deshabilitado casi no se lee. PENDIENTE (P2). |
| p2 Unirme | box-juez-telefono p2 | `juez-p2-unirme-claro.png` / `-oscuro.png` | Captura vacía (nombre, código e IP sin datos; «Unirme» deshabilitado). La referencia tiene Laura Méndez, código 481 e IP 192.168.43.1. PENDIENTE: estado con datos no montado (P2). Lo demás coincide: seis casillas, «Escanear QR» en rojo, aviso ámbar del Wi-Fi. |
| p3 Esperando | box-juez-telefono p3 | `juez-p3-esperando-claro.png` / `-oscuro.png` | Coincide en estructura: «TU LUGAR», JUEZ 2, huella en cuatro grupos, tres puntos y «Cancelar». Diferencia: la cabecera de la captura lleva iconos extra (reloj de espera y «?»). PENDIENTE (P2). |
| p4 Puntuar | box-juez-telefono p4 | `juez-p4-puntuar-claro.png` / `-oscuro.png` | (a) La cabecera muestra «BOX JUEZ»; la referencia solo marca y «JUEZ 2». PENDIENTE (P2). (b) Aparece el aviso «Sin conexión» porque el arnés no tiene conexión; la referencia no lo tiene. PENDIENTE: estado con conexión no montado (P2). (c) Sin historial de rounds: la referencia muestra «Round 1 · 10–9». PENDIENTE: dato no montado (P2). (d) El «+» rojo sale en tono apagado. Posible efecto del estado sin conexión. PENDIENTE (P2). |
| p5 Tu tarjeta | box-juez-telefono p5 | `juez-p5-tu-tarjeta-claro.png` / `-oscuro.png` | La hoja «TU TARJETA» y la barra de «Mantén para enviar» a medio llenar coinciden con la referencia. Diferencia: el fondo es Puntuar real con el aviso «Sin conexión» (ver p4). PENDIENTE (P2). |
| p6 Round tardío | box-juez-telefono p6 | `juez-p6-round-tardio-claro.png` / `-oscuro.png` | Banner ámbar «ROUND … CERRADO» y «CALIFICA EL ROUND …» como en la referencia. Diferencias: la captura es round 3 y la referencia round 2 (dato del arnés, no de la pantalla); la cabecera «BOX JUEZ» no aparece en la referencia. PENDIENTE (P2). |
| p7 Desempate | box-juez-telefono p7 | `juez-p7-desempate-claro.png` / `-oscuro.png` | Tarjetas «ESQUINA ROJA» (marcada) y «ESQUINA AZUL», «GANA ROJA» / «GANA AZUL» y botón «Mantén: gana roja» como en la referencia. Diferencias: cabecera «BOX JUEZ» (la referencia no tiene cabecera) y la línea «Toca una esquina…» que la referencia no tiene. PENDIENTE (P2). |
| p8 Espera siguiente pelea | box-juez-telefono p8 | `juez-p8-espera-siguiente-pelea-claro.png` / `-oscuro.png` | Banner verde «Pelea 4 terminada» y «ESPERA LA SIGUIENTE PELEA» coinciden. Diferencias: (a) falta la tarjeta «PELEA 5 · 3 rounds» (Andrea Soto vs Karla Ruiz); el arnés no entrega la siguiente pelea. PENDIENTE: no montado, P1 hasta comprobarlo con datos. (b) Cabecera distinta: la referencia es blanca con «JUEZ 2»; la captura es oscura con «BOX JUEZ». PENDIENTE (P2). |
| Marca juez | marca img6 | `marca-cabecera-claro.png` / `-oscuro.png` (arriba de p1) | Logo y «BOX JUEZ» en el mismo lockup que la referencia. Sin diferencias vistas. |

## Central (JavaFX, 1280×800) · `.uak-shots/QA-015/central-*`

| Pantalla | Referencia | Captura claro / oscuro | Diferencias |
|---|---|---|---|
| p1 Eventos | box-central-laptop p1 | `central-p1-eventos-claro.png` / `-oscuro.png` | (a) Fondo de la app no es Niebla (claro) ni Marino (oscuro): ítem conocido 1, P1. (b) Falta la barra superior blanca con «Box Central», «Términos» y «?»: P2. (c) En las estadísticas dice «con resultado»; la referencia dice «cerradas»: PENDIENTE (P2). (d) «Ver cartelera» en oscuro, no en azul: PENDIENTE de §10.6 (P2). |
| p2 Evento | box-central-laptop p2 | `central-p2-evento-claro.png` / `-oscuro.png` | (a) Título «EVENTO»; la referencia dice «DATOS DEL EVENTO»: PENDIENTE (P2). (b) Falta la tarjeta «Siguiente pelea · N de M» con «Iniciar pelea N →»; la acción roja está en la cabecera como «Siguiente pelea: X vs Y»: PENDIENTE (P1). (c) «+ Agregar pelea» con formulario en el evento actual. La spec 012 lo pide solo en eventos pasados: PENDIENTE de verificar (P1). (d) El orden de la barra lateral es Evento/Divisiones/Sesiones/Jueces/En vivo/Resultado: **decidido (spec 012 §7)**. (e) «Reporte del evento» deshabilitado en gris; la referencia lo tiene con borde: PENDIENTE (P2). (f) Texto de resumen de la cartelera distinto y banner «Qué sigue» extra: PENDIENTE (P2). (g) Ítem conocido 2: botones secundarios sin contorno marino y hueco sobre la tabla: P2. |
| p3 Jueces | box-central-laptop p3 | `central-p3-jueces-claro.png` / `-oscuro.png` | (a) Falta «· PELEA 8» en el eyebrow: PENDIENTE (P2). (b) Estado «Pendiente de aprobación» no montado: el arnés aprueba solo. Por eso el botón «Aprobar» no aparece y el ítem conocido 4 no se ve: PENDIENTE de captura (P1). (c) Los jueces salen con nombres simulados («Juez 1»), no con los de la referencia: dato (P2). |
| p4 En vivo | box-central-laptop p4 | `central-p4-en-vivo-claro.png` / `-oscuro.png` | (a) Eyebrow «EN VIVO» sin «· PELEA N»: PENDIENTE (P2). (b) Ítem conocido 3: la cifra del round mide 36 px en vez de 44. A 44 px se desborda con 720 px de alto. Es un ajuste deliberado de ancho: PENDIENTE (P1). (c) Ítem conocido 3, parte 2: a 1100×700 con cinco jueces solo se ven cuatro filas. No montado: el arnés tiene tres jueces. PENDIENTE de captura (P1). (d) La matriz tiene columnas extra «Conectado» y «Enviada», y banner «Qué sigue»: PENDIENTE (P2). (e) Falta «Sin descuentos» en el descuento de Azul: PENDIENTE (P2). (f) «Terminar pelea» con otro estilo; en oscuro, contorno rosa: PENDIENTE (P2). (g) Ítem conocido 5: el club no aparece porque las pruebas no tienen club. No montado (P2). |
| p5 Resultado | box-central-laptop p5 | `central-p5-resultado-claro.png` / `-oscuro.png`; `central-p5-resultado-1100x700-claro.png` / `-oscuro.png` | (a) «CERRAR PELEA» sin el número de pelea. La spec 012 (DSK-091) lo exige: PENDIENTE (P1). (b) Eyebrow «PASO 4 DE 4 · PELEA 1»; la referencia dice «PELEA 8». Dato del arnés (P2). (c) «Reporte del evento» deshabilitado con «Faltan 3 peleas por cerrar»: **decidido (spec 012)**, regla de habilitación de §F. (d) Banner «Qué sigue» extra: PENDIENTE (P2). (e) Tras cerrar no se ofrece la siguiente pelea («Iniciar pelea N» o Sesiones). La captura es TERMINADA sin cerrar: no montado, P2 hasta comprobarlo. (f) A 1100×700 la tabla cabe sin barra horizontal (contenido 311 px, ventana 858 px según la medida de la prueba). Sin diferencia de ajuste. |
| Marca central | marca img6 | `marca-barra-claro.png` / `-oscuro.png` | Anillo y «SIGEBOX» como en la referencia en ambos temas. Sin diferencias. |

## Torneo (central) · `.uak-shots/QA-015/torneo-*`

| Pantalla | Referencia | Captura claro / oscuro | Diferencias |
|---|---|---|---|
| p1 Divisiones | torneo p1 | `torneo-p1-divisiones-claro.png` / `-oscuro.png` | Eyebrow y título coinciden. Diferencias: botón «Ver concentrado» y banner «Qué sigue» extra (P2); filas de grupo «Femenil · Sub 15» que la referencia no tiene (P2); enlace «Más filtros» extra (P2); nombres cortados con «…» sin tooltip, como el ítem conocido 5 (P2). El menú ⋯ no se abrió, así que «Desbloquear sorteo» no sale: PENDIENTE de captura (P2). |
| p2 Llave | torneo p2 | `torneo-p2-llave-claro.png` / `-oscuro.png` | Solo dos casillas en el cuadro; la referencia tiene ocho jugadores con cuartos, semifinal y final. Es un límite de datos: PENDIENTE de captura (P2). Falta la barra «Pelear en vivo / Capturar resultado de papel» porque no hay combate seleccionado: no montado (P2). «Desbloquear sorteo» no sale: está en el menú ⋯: PENDIENTE (P2). |
| p3 Sesiones | torneo p3 | `torneo-p3-sesiones-claro.png` / `-oscuro.png` | Sale el estado vacío «Aún no hay sesiones»; la referencia tiene las tablas de Sesión 1 y Sesión 2. Hace falta una llave sorteada con combates y resultados: no montado (P1 hasta comprobarlo). |

## Ítems conocidos (qué se ve en la captura)

1. **Fondo de la app no es Niebla/Marino.** Visible en central p1 (claro y oscuro). P1. Pendiente.
2. **Evento: botones secundarios sin contorno marino y hueco sobre la tabla.** Visible en central p2. P2. Pendiente.
3. **En vivo: cifra del round de 36 px en vez de 44; a 1100×700 con cinco jueces solo cuatro filas.** La cifra de 36 px sí se ve en central p4. Los cinco jueces a 1100×700 no están montados. P1. Pendiente.
4. **Jueces en oscuro: «Aprobar» con poco contraste.** No montado: el botón solo sale en «Pendiente de aprobación» y el arnés aprueba solo. P1. Pendiente.
5. **En vivo: club largo cortado sin tooltip; nombre de dos líneas desalinea las tarjetas unos 19 px; el club usa `-sg-ink-2` y no `-sg7-texto-2`.** No montado: no hay club en las pruebas, así que no se ve. Los nombres cortados sin tooltip sí aparecen en torneo p1 (P2). Pendiente.

## Lo que no se pudo montar

- Central Jueces «Pendiente de aprobación»: el arnés aprueba a los jueces solo. Hace falta un modo sin aprobación automática en `JudgeSimRig`.
- Central En vivo con cinco jueces a 1100×700 y con club en las esquinas: el arnés tiene tres jueces y no tiene club.
- Juez p2 con datos y juez p1 con el estado «aceptado»: el arnés no rellena formularios.
- Juez p8 con la tarjeta de la siguiente pelea: el arnés no entrega la siguiente pelea.
- Torneo Llave con ocho jugadores y barra de combate; Sesiones con datos: hace falta un sorteo completo con combates y resultados.
- Central Resultado tras cerrar (ofrecer la siguiente pelea): la captura está en TERMINADA, no cerrada.

Archivos fuera de Paths que harían falta para montar lo anterior: `central/src/test/java/com/sigebox/central/ui/JudgeSimRig.java` (modo sin aprobación automática, tres o cinco jueces, club en las esquinas, sorteo completo). No se tocaron.
