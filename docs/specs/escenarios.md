# Escenarios de flujo con judge-sim

Cada bug de flujo encontrado a mano trae su escenario: un guion de judge-sim en `demo_data/escenarios/` y una prueba
en `central/src/test/java/com/sigebox/central/it/` que lo corre contra la central real (servidor, base y jueces
simulados). CI los corre antes de cada merge (QA-005). Así un flujo que se arregló no vuelve a romperse sin que se note.

Un guion tiene el formato de `demo_data/pelea_referencia.json`: `pelea`, `lugares` y `tarjetas`. Una tarjeta con
`"estado": "TARDIA"` es una que el juez no manda con el round abierto: la envía cuando la central cierra el round y se
la exige.

| Escenario | Guion | Prueba | Origen |
|---|---|---|---|
| El juez no califica el round 1 ni el último; la central los cierra sin él y llegan los dos tardíos; la tarjeta final entra después y la pelea se cierra | `demo_data/escenarios/tardio_ultimo_round.json` | `it/TardioUltimoRoundTest` | AND-040 · QA-006 (prueba a mano de cris, 2026-11-30) |

judge-sim hace de teléfono sin pantalla, así que cubre lo que pasa entre la central y el protocolo. Lo que depende de
las pantallas del teléfono (como el listener de AND-040) se prueba además en la app Android (`LateFlowActivityTest`).

Para agregar uno: copia un guion, cambia las tarjetas que importan, escribe la prueba en `it/` y suma su fila aquí.
