# Recorrido v7 · capturas frente a la referencia (QA-015)

## Criterio

Decisión de cris (22/12): «las pantallas no deben ser exactamente iguales: ahora existen nuevas funcionalidades que son las correctas, y en esas pantallas hay cosas como la barra de navegación que no se ajustan a lo que es la app. Las pantallas guía son una guía del UI más que del UX».

Por eso cada diferencia se clasifica así:
- **Estructura o flujo (UX)**: sidebar y su orden, secciones o pantallas nuevas, «Qué sigue», botones o columnas de funciones nuevas, otro diseño de página, dónde vive una acción. Se marca «decidido (cris 22/12: la referencia guía el UI, no el UX)», una línea por pantalla. No está pendiente.
- **Apariencia (UI)**: colores y tokens, tipografía (Montserrat, pesos, mayúsculas), contraste, forma y estilo de componentes (contornos, píldoras, puntos o cuadrados, iconos, tamaño de cifras, espaciado). Sigue contando como «PENDIENTE: tarea nueva o nota aceptada por cris o zoe», con P1 o P2.
- **Cobertura**: estados que el arnés no monta. Se anotan como «no montado». Son pérdida de cobertura, no una diferencia comprobada.
- Las diferencias que vienen de una decisión de la spec 012 se marcan «decidido (spec 012)». El orden de la barra lateral se decide en la spec 012 §E.

Capturas: `.uak-shots/QA-015/` (fuera de git), generadas con `SIGEBOX_SCREENSHOTS` en el arnés `ec7df355`, y revisadas en el SHA de este documento. Datos ficticios. Torneo con 8 inscritos en la división Varonil 60 kg, cinco jueces en la pelea 1 y un juez pendiente de aprobación (sembrado como fila `LugarJuez` sin `aprobadoEnMs`).

Fuente de referencia: `box-juez-telefono.pdf` (p1–p8), `box-central-laptop.pdf` (p1–p5), `torneo.pdf` (p1–p3) y `marca.pdf` (img6).

Cómo leer las etiquetas:
- «decidido (spec 012)»: viene de la spec 012. No es un error de implementación.
- «decidido (cris 22/12: la referencia guía el UI, no el UX)»: diferencia de estructura o flujo.
- «PENDIENTE: tarea nueva o nota aceptada por cris o zoe»: diferencia de apariencia no decidida. P1 rompe el uso o un requisito de legibilidad o de la spec 012. P2 es copy, adorno o detalle visual; «P2 alta» incumple una regla del diseño (§2.1) sin romper el uso ni fallar AA.
- «no montado»: el arnés no produce ese estado. Pérdida de cobertura.

## Arnés: qué cambió en esta corrida

- Central: el evento «Noche de box Iztapalapa» es un torneo sin cartelera a mano. Se crea con `FuncionService.crear(..., List.of())`, la división Varonil 60 kg se revisa, confirma, sortea y bloquea con `TorneoService`, y la llave se genera con `CombateService.llave`. Así Evento, Jueces, En vivo y Resultado salen de un combate del torneo (CERRAR PELEA 1), la llave muestra nombres con clubes y Sesiones muestra tablas. Son cinco jueces; el quinto queda pendiente de aprobación. No se tocó `JudgeSimRig`.
- Central: se añade En vivo a 1100×700.
- Juez: nombres reales de esquina (Diego Ramírez, Óscar Villa); el borrador se limpia antes de Tu tarjeta; se publica la conexión (sin aviso «Sin conexión» en p4); la barra de mantener queda a medio llenar en p5 y p7.
- Juez p8: la pantalla recibe un `NextFight` («PELEA 5», Andrea Soto contra Karla Ruiz, 3 rounds) por la conexión de prueba, como ya se hace con `WaitingActivity`. La tarjeta de la siguiente pelea sale montada.

## Juez (Android) · `.uak-shots/QA-015/juez-*`

| Pantalla | Referencia | Captura claro / oscuro | Diferencias |
|---|---|---|---|
| p1 Antes de empezar | box-juez-telefono p1 | `juez-p1-antes-de-empezar-claro.png` / `-oscuro.png` | Estructura: sin diferencias. Apariencia: (a) «BOX JUEZ» sin cursiva; la referencia la tiene en cursiva. PENDIENTE P2. (b) «Leer los términos completos» en negro (claro) o blanco (oscuro) con subrayado; la referencia lo tiene en azul. PENDIENTE P2. Cobertura: «Leí y acepto» sin marcar y «Aceptar y continuar» deshabilitado; la referencia muestra el estado aceptado. No montado. |
| p2 Unirme | box-juez-telefono p2 | `juez-p2-unirme-claro.png` / `-oscuro.png` | Estructura: sin diferencias de disposición. Apariencia: (a) icono de Wi-Fi tachado en la cabecera; la referencia no lo tiene. PENDIENTE P2. (b) icono de Wi-Fi dentro del campo IP; la referencia no tiene icono ahí. PENDIENTE P2. (c) el icono de «Escanear QR» es un código QR; la referencia usa un marco de escaneo. PENDIENTE P2. (d) la IP no va en Montserrat (dato de la revisión de coordinación; no comprobado en el código). PENDIENTE P2. Cobertura: la captura está vacía (nombre, código e IP sin datos y «Unirme» deshabilitado); la referencia tiene datos. No montado (estado con datos). |
| p3 Esperando | box-juez-telefono p3 | `juez-p3-esperando-claro.png` / `-oscuro.png` | Estructura: «?» en la cabecera, que la referencia no tiene: **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Apariencia: sin diferencias pendientes. El reloj de la cabecera sí está en la referencia. |
| p4 Puntuar | box-juez-telefono p4 | `juez-p4-puntuar-claro.png` / `-oscuro.png` | Estructura: cabecera con «BOX JUEZ» y «JUEZ 2»; la referencia solo tiene marca y «JUEZ 2». **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Apariencia: el «+» rojo sale atenuado porque 10 es el máximo; es un estado de la app, no una diferencia de estilo. Resuelto: ya no sale el aviso «Sin conexión». Cobertura: el historial del round 1 (10–9) no aparece; no montado. |
| p5 Tu tarjeta | box-juez-telefono p5 | `juez-p5-tu-tarjeta-claro.png` / `-oscuro.png` | Sin diferencias pendientes. La hoja «TU TARJETA» y la barra «Mantén para enviar» a medio llenar coinciden con la referencia. El fondo es Puntuar real con 10–9. |
| p6 Round tardío | box-juez-telefono p6 | `juez-p6-round-tardio-claro.png` / `-oscuro.png` | Estructura: cabecera «BOX JUEZ» con «JUEZ 2», indicador y «?»; la referencia no la tiene. **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Dato: la captura es round 3 y la referencia round 2 (dato del arnés, no de la pantalla). Banner ámbar y «CALIFICA EL ROUND 3» coinciden. |
| p7 Desempate | box-juez-telefono p7 | `juez-p7-desempate-claro.png` / `-oscuro.png` | Estructura: cabecera con «BOX JUEZ» y la línea «Toca una esquina y mantén el botón para enviar.», que la referencia no tiene. **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Apariencia: (a) la tarjeta Azul sin elegir tiene borde gris; la referencia y §5.13 piden el color de la esquina (azul claro). PENDIENTE P2. GANA ROJA / GANA AZUL con nombres reales y la barra «MANTÉN: GANA ROJA» a medio llenar coinciden. |
| p8 Espera siguiente pelea | box-juez-telefono p8 | `juez-p8-espera-siguiente-pelea-claro.png` / `-oscuro.png` | Apariencia: (a) cabecera oscura con «BOX JUEZ»; la referencia es blanca con «JUEZ 2». PENDIENTE P2. (b) faltan el indicador de conexión y el «?» de la cabecera. PENDIENTE P2. (c) las franjas de esquina de la tarjeta «PELEA 5» sobresalen del borde redondeado en la parte inferior. PENDIENTE P2. Montado: la tarjeta «PELEA 5 · 3 rounds» con Andrea Soto VS Karla Ruiz (antes no montada). |
| Marca juez | marca img6 | `marca-cabecera-claro.png` / `-oscuro.png` | «BOX JUEZ» sin cursiva, la misma diferencia que en p1 (a). PENDIENTE P2 (una sola entrada). El icono y el lockup coinciden. |

## Central (JavaFX, 1280×800) · `.uak-shots/QA-015/central-*`

| Pantalla | Referencia | Captura claro / oscuro | Diferencias |
|---|---|---|---|
| p1 Eventos | box-central-laptop p1 | `central-p1-eventos-claro.png` / `-oscuro.png` | Estructura: la barra «Box Central · Términos · ?» es una tarjeta dentro del contenido, y hay una barra lateral que la referencia no tiene. **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Apariencia: (a) el fondo de la app no es Niebla (claro) ni Marino (oscuro); en todas las pantallas central y torneo. **P2 alta** (ítem conocido 1; incumple §2.1, no rompe el uso ni falla AA). (b) la tarjeta «En curso» lleva una banda roja; la receta 9 pide marino. PENDIENTE P2. (c) «Ver cartelera» en oscuro va en blanco subrayado, no en azul (§10.6). PENDIENTE P2. (d) las estadísticas dicen «con resultado»; la referencia dice «cerradas». PENDIENTE P2 (copy). Resuelto: ahora aparecen «0 de 10 peleas · 2 divisiones» y «Cerrada» en las anteriores. Nota, para confirmar con cris (no es error marcado): esta pantalla dice «2 divisiones»; central p2 y torneo p1 dicen 3, porque `InicioQuery` cuenta solo las divisiones con peleas. |
| p2 Evento | box-central-laptop p2 | `central-p2-evento-claro.png` / `-oscuro.png` | Estructura: tarjeta «Siguiente pelea · 2 de 10» con «Iniciar pelea 2» (resuelto: sí aparece); «Base del evento»; «Qué sigue»; tarjetas de Sesión y Divisiones; barra lateral con el orden de la spec 012 §E. **decidido (spec 012 §E)** para el orden de la barra; **decidido (cris 22/12: la referencia guía el UI, no el UX)** para el resto. Apariencia: (a) el título es «EVENTO»; la referencia dice «DATOS DEL EVENTO». PENDIENTE P2 (copy). (b) los botones secundarios no tienen contorno marino y hay un hueco sobre la tabla (ítem conocido 2). PENDIENTE P2. (c) tipografía: «Qué sigue», «Capturar en papel» y «Ver sesiones» van en Inter, no en Montserrat; los textos de apoyo también. PENDIENTE P2. (d) banner «Qué sigue» gris o negro, distinto del de p5 y torneo. PENDIENTE P2. (e) botones secundarios café u oliva en oscuro. PENDIENTE P2. Cobertura: el listado de peleas queda bajo el pliegue de 800 px; no comprobado. |
| p3 Jueces | box-central-laptop p3 | `central-p3-jueces-claro.png` / `-oscuro.png` | Estructura: banner «Falta aprobar al Juez 5 para iniciar la pelea.», «Qué sigue» extra, y la ausencia de «Nuevo código» en la tarjeta del Juez 1 (la acción vive en otro lugar). **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Apariencia: (a) los títulos «JUEZ N» no están en Montserrat (Barlow Condensed en el CSS). PENDIENTE P2. (b) «Qué sigue» y «Rechazar» en Inter, no en Montserrat. PENDIENTE P2. (c) avatares negros y dorados (J1–J4), distintos de la referencia. PENDIENTE P2. (d) banner «Qué sigue» gris o negro. PENDIENTE P2. (e) en oscuro, el botón «Aprobar» del Juez 5 tiene poco contraste contra la tarjeta: botón contra tarjeta 1,25:1 y texto 10,29:1 (cifras de la revisión de coordinación). **PENDIENTE P2** (ítem conocido 4; severidad bajada de P1 a P2 por la revisión de coordinación). Resuelto: el estado «Esperando aprobación» del Juez 5 sí aparece, con Aprobar, Rechazar y la huella 4E1B 77C0 9A2D 3F18. |
| p4 En vivo | box-central-laptop p4 | `central-p4-en-vivo-claro.png` / `-oscuro.png`; `central-p4-en-vivo-1100x700-claro.png` / `-oscuro.png` | Estructura: matriz de tarjetas con columnas «Conectado» y «Enviada», leyenda, banner «Qué sigue», «Terminar pelea» arriba a la derecha. **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Apariencia: (a) cifra del round de 36 px; la referencia tiene 44 px. PENDIENTE P2 (ítem conocido 3, ajuste de ancho). (b) «Terminar pelea» en rojo; en oscuro, contorno rosa. §5.15 no lo permite. PENDIENTE P2. (c) «Cerrar round 2» sin mayúsculas (§3.2). PENDIENTE P2. (d) hay una barra vertical antes de «Aplicar −1 a Roja/Azul». PENDIENTE P2. (e) la tecla de la captura es «↑»; la referencia muestra Shift. PENDIENTE P2 (copy). (f) tipografía: los nombres de los jueces y los textos de apoyo van en Inter (`judge-name`, `support`), no en Montserrat. PENDIENTE P2. (g) el club aparece bajo cada nombre (CLUB NORTE, CLUB ESTE). Resuelto para eso. Su color es `-sg-ink-2`, porque el club usa la clase `support` de `app.css`; la referencia pide `-sg7-texto-2`. Verificado en el código, no en la captura. PENDIENTE P2 (ítem conocido 5). (h) a 1100×700: la columna de estado se parte en tres líneas, con el punto solo arriba, y eso hace las filas tan altas. PENDIENTE P2. A 1100×700 con cinco jueces, las tarjetas de estado quedan cortadas: se ven tres filas completas y la cuarta cortada, y el juez 5 queda fuera de la vista sin desplazar. **P1 discutible** (ítem conocido 3): al Juez 5 se llega con scroll, y «Cerrar round» y «5/5» siguen visibles. Cobertura: nombres de club largos (cortado sin tooltip y desalineación de 19 px) no montados. |
| p5 Resultado | box-central-laptop p5 | `central-p5-resultado-claro.png` / `-oscuro.png`; `central-p5-resultado-1100x700-claro.png` / `-oscuro.png` | Estructura: banner «Qué sigue: Cierra la pelea.» y el orden de columnas de la tabla. **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Resuelto: el botón dice «CERRAR PELEA 1» (ítem de la spec 012, DSK-091). «Reporte del evento» deshabilitado con «Faltan 10 peleas por cerrar»: **decidido (spec 012)**, regla de habilitación de §F. Apariencia: (a) las cifras R en rojo y las A en azul; la referencia las tiene en marino. PENDIENTE P2. Cobertura: tras cerrar no se ofrece la siguiente pelea (la captura es «Listo para cerrar», no cerrada); no montado. Dato: el eyebrow dice «PELEA 1» y la referencia «PELEA 8». A 1100×700 la tabla queda completa; solo se corta el botón «Reporte del evento», que queda bajo el pliegue. |
| Marca central | marca img6 | `marca-barra-claro.png` / `-oscuro.png` | Claro: sin diferencias. Oscuro: «BOX» está en #B22234 sobre #132B52 (2,12:1), mientras que §4.1 pide rojo-esquina #FF7A8A en oscuro (5,62:1). PENDIENTE P2. La referencia del panel oscuro muestra «BOX» en rojo claro. |

## Torneo (central) · `.uak-shots/QA-015/torneo-*`

| Pantalla | Referencia | Captura claro / oscuro | Diferencias |
|---|---|---|---|
| p1 Divisiones | torneo p1 | `torneo-p1-divisiones-claro.png` / `-oscuro.png` | Estructura: botones «Avance del evento», «Ver concentrado» y «Nueva división»; banner «Qué sigue»; filas de grupo «Femenil · Sub 15» y «Varonil · Sub 17»; enlace «Más filtros»; nota de llave bloqueada con «Ábrela y usa ··· › Desbloquear sorteo». **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Apariencia: el punto de «En curso» es verde; la referencia lo tiene en rojo. PENDIENTE P2. Resuelto: los nombres de división ya no salen cortados. Cobertura: el menú ⋯ no se abrió, así que «Desbloquear sorteo» no se ve; no montado. El estado «Terminada» no se produce en este evento; no montado. |
| p2 Llave | torneo p2 | `torneo-p2-llave-claro.png` / `-oscuro.png` | Resuelto: el cuadro muestra 8 inscritos con nombres y clubes en Cuartos 1–4, Semifinal, Final y Campeón. Estructura: barra «Combate seleccionado» con «Pelear en vivo» y «Capturar resultado de papel»; **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Apariencia: (a) el nombre cortado «MARIO FICTICIO DOS VS PABLO FICTICIO CIN…» no tiene tooltip. PENDIENTE P2. (b) en oscuro, los conectores de la llave casi no se ven. PENDIENTE P2. Resuelto: ya no aparecen la tarjeta vacía ni el texto «boton». Cobertura: el menú ⋯ con «Desbloquear sorteo» no se abrió; no montado. |
| p3 Sesiones | torneo p3 | `torneo-p3-sesiones-claro.png` / `-oscuro.png` | Resuelto: Sesión 1 muestra sus seis filas con nombres, clubes, «En vivo» en la primera y «Por pelear» en el resto. Estructura: banner «Qué sigue: Termina la pelea 1 en En vivo.» y el texto «Reordena con Alt + flecha». **decidido (cris 22/12: la referencia guía el UI, no el UX)**. Apariencia: (a) el texto de ayuda va centrado; la referencia lo tiene a la izquierda. PENDIENTE P2. (b) PDF y Excel van como dos botones sueltos, no como grupo. PENDIENTE P2. Cobertura: Sesión 2 queda bajo el pliegue; no comprobada. |

## Ítems conocidos

1. **Fondo de la app no es Niebla (claro) ni Marino (oscuro).** Visible en todas las pantallas central y en el torneo. **P2 alta** (incumple §2.1; no rompe el uso ni falla AA). Pendiente.
2. **Evento: botones secundarios sin contorno marino.** Visible en central p2. PENDIENTE P2.
3. **En vivo: cifra del round de 36 px en lugar de 44 (P2); a 1100×700 con cinco jueces, las tarjetas quedan cortadas (P1 discutible).** La cifra de 36 px sale en central p4. A 1100×700 se ven tres filas completas y la cuarta cortada; el juez 5 queda fuera de la vista sin desplazar. Se escribe como P1 discutible: al Juez 5 se llega con scroll.
4. **Jueces en oscuro: «Aprobar» con poco contraste.** Ahora sí se monta (Juez 5 pendiente). Cifras de la revisión de coordinación: botón contra tarjeta 1,25:1, texto 10,29:1. **PENDIENTE P2** (severidad bajada de P1 a P2).
5. **En vivo: club.** El club ya aparece bajo cada nombre (CLUB NORTE, CLUB ESTE). Su color es `-sg-ink-2` (clase `support` de `app.css`) en lugar de `-sg7-texto-2`; verificado en el código. PENDIENTE P2. Los nombres largos cortados sin tooltip y la desalineación de 19 px no se producen con nombres cortos; no montado.

## Lo que no está montado (pérdida de cobertura)

Esto es cobertura perdida, no una diferencia comprobada. No se ha probado que la pantalla esté mal.
- Juez p1 con el estado «aceptado» (checkbox marcado y «Aceptar y continuar» habilitado).
- Juez p2 con datos (nombre, código e IP).
- Juez p4 con el historial del round 1 (10–9). Opcional en §5.16; no se monta.
- Central p4 con club largo (cortado con tooltip y desalineación).
- Central p5 tras cerrar la pelea (ofrecer la siguiente pelea).
- Torneo p1 con el menú ⋯ abierto («Desbloquear sorteo») y división «Terminada».
- Torneo p3 con la Sesión 2.

## Recuento de PENDIENTES

- **P1: 0 firmes; 1 discutible** (En vivo a 1100×700 con cinco jueces, ver central p4 (h)).
- **P2: 39**, de ellos una «P2 alta» (fondo de la app, ítem 1). Desglose: juez 10, central 24, torneo 5. Cada entrada se cuenta una vez, en su pantalla; los ítems conocidos repiten referencias y no suman.

## Archivos fuera de Paths

No se tocó `central/src/test/java/com/sigebox/central/ui/JudgeSimRig.java`. El Juez 5 pendiente se siembra con una fila `LugarJuez` desde `V7Recorrido.java`, y la tarjeta «PELEA 5» del juez p8 se alimenta desde ese mismo archivo, sin modo nuevo en el arnés.
