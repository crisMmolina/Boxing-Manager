# Escenarios de flujo con judge-sim

Cada bug de flujo encontrado a mano trae su escenario: un guion de judge-sim en `demo_data/escenarios/` y una prueba
en `central/src/test/java/com/sigebox/central/it/` que lo corre contra la central real (servidor, base y jueces
simulados). CI los corre antes de cada merge (QA-005). Así un flujo que se arregló no vuelve a romperse sin que se note.

Un guion tiene el formato de `demo_data/pelea_referencia.json`: `pelea`, `lugares` y `tarjetas`. Una tarjeta con
`"estado": "TARDIA"` es una que el juez no manda con el round abierto: la envía cuando la central cierra el round y se
la exige.

Un guion puede traer además `desempate`: la elección de cada juez si la central pide desempate (spec 010), con el lugar
como clave y `"ROJA"` o `"AZUL"` como valor, p. ej. `"desempate": {"1": "ROJA", "2": "ROJA", "3": "AZUL"}`. judge-sim la
manda firmada al recibir `TIEBREAK_REQUEST`, o al volver si su `STATE` trae `tiebreakPending: true`; un juez sin
elección no contesta.

| Escenario | Guion | Prueba | Origen |
|---|---|---|---|
| El juez no califica el round 1 ni el último; la central los cierra sin él y llegan los dos tardíos; la tarjeta final entra después y la pelea se cierra | `demo_data/escenarios/tardio_ultimo_round.json` | `it/TardioUltimoRoundTest` | AND-040 · QA-006 (prueba a mano de cris, 2026-11-30) |
| La suma total empata (85–85); la mesa pide desempate con el juez 1 desconectado; el 2 elige Roja y el 3 Azul; el 1 elige Roja al volver; gana Roja por desempate y la pelea se cierra | `demo_data/escenarios/desempate_empate.json` | `it/DesempateTest` | spec 010 · QA-011 |

judge-sim hace de teléfono sin pantalla, así que cubre lo que pasa entre la central y el protocolo. Lo que depende de
las pantallas del teléfono (como el listener de AND-040) se prueba además en la app Android (`LateFlowActivityTest`).

Para agregar uno: copia un guion, cambia las tarjetas que importan, escribe la prueba en `it/` y suma su fila aquí.
