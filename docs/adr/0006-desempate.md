# ADR 0006 · Desempate por elección de los jueces
- Status: accepted (cris, 2026-12-14, con las tres respuestas de la spec 010) · Date: 2026-12-14 · Decider: cris · Spec: 010 · principios 1, 2 y 3

## Context
El reglamento del evento no admite empates. Cuando `ResultCalculator` da `Ganador.EMPATE`, hoy la pelea se cierra empatada. Hace falta que cada juez elija un ganador (sin puntos) y que ese resultado salga de `core`, quede guardado antes del `ACK` y aparezca en el acta.

## Decision
- **Dos mensajes nuevos del protocolo v1**, cada uno con su JSON Schema, su record y su fixture en `demo_data/mensajes/`:
  - `TIEBREAK_REQUEST` (central → juez): `fightId` y `reason` (texto corto).
  - `SUBMIT_TIEBREAK` (juez → central): `fightId`, `seat`, `winner` (`ROJA` | `AZUL`) y `sig`, firmado con `DeviceProof` sobre un texto canónico propio (`DeviceProof.tiebreakText`).
- **`STATE` gana un campo opcional** `tiebreakPending` (boolean): el teléfono que vuelve sabe que debe elegir. Es opcional para no romper teléfonos viejos.
- **`core/scoring`:** `ResultCalculator` dice si la pelea **requiere desempate**: la suma de los totales de todos los jueces (con descuentos) es igual para Roja y Azul. Recibe además las elecciones de desempate y, si hay mayoría, gana esa esquina con `TipoDecision.DESEMPATE`. Con elección dividida a la mitad, recibe la decisión de la central (`desempateCentral`) y gana esa esquina, también como `DESEMPATE`, marcado como decidido por la central.
- **Elección capturada:** si un juez no puede contestar, el supervisor captura su elección en la central; se guarda como `CAPTURADA` (igual que una tarjeta desde papel) y el acta la marca.
- **Central:** guarda cada elección en la tabla `desempate` (SQLite, migración solo de expansión) antes del `ACK`; las repetidas se reconocen por el `id` del mensaje, como `SUBMIT_ROUND`. La central toma `seat` y `fightId` de la sesión aprobada, nunca del mensaje.
- **Lo que no cambia:** las tarjetas firmadas, su `FinalCardHash` y el cálculo cuando no hay empate.

## Alternatives
- **Que el supervisor elija siempre el ganador:** contradice el pedido (deciden los jueces). Solo decide en el empate de las elecciones (decisión 1 de cris).
- **Pedir un round extra con puntos:** el pedido es elegir ganador, sin puntos. No.
- **Reutilizar `SUBMIT_ROUND` con un round 0:** mezcla puntos con una elección y rompe la validación de puntajes. No.

## Consequences
- Cambia `core`, que consumen las dos apps: mensaje de contrato a `impact:CORE-009` antes de empujar (ADR 0001/0003).
- Un teléfono sin la versión nueva no entiende `TIEBREAK_REQUEST`; la central lo muestra como «no contestó» y el supervisor puede capturar su elección (decisión 2).
- La condición «la suma total empata» es nueva en `core`: puede pedirse desempate aunque la mayoría de jueces dé un ganador con sumas iguales. Es lo que cris pidió (decisión 3).
- Revertir: sin elecciones, el cálculo es el de hoy; la tabla se queda.
