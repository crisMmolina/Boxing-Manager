# ADR 0006 · Desempate por elección de los jueces
- Status: proposed · Date: 2026-12-14 · Decider: cris · Spec: 010 · principios 1, 2 y 3

## Context
El reglamento del evento no admite empates. Cuando `ResultCalculator` da `Ganador.EMPATE`, hoy la pelea se cierra empatada. Hace falta que cada juez elija un ganador (sin puntos) y que ese resultado salga de `core`, quede guardado antes del `ACK` y aparezca en el acta.

## Decision
- **Dos mensajes nuevos del protocolo v1**, cada uno con su JSON Schema, su record y su fixture en `demo_data/mensajes/`:
  - `TIEBREAK_REQUEST` (central → juez): `fightId` y `reason` (texto corto).
  - `SUBMIT_TIEBREAK` (juez → central): `fightId`, `seat`, `winner` (`ROJA` | `AZUL`) y `sig`, firmado con `DeviceProof` sobre un texto canónico propio (`DeviceProof.tiebreakText`).
- **`STATE` gana un campo opcional** `tiebreakPending` (boolean): el teléfono que vuelve sabe que debe elegir. Es opcional para no romper teléfonos viejos.
- **`core/scoring`:** `ResultCalculator` recibe además las elecciones de desempate. Si el resultado sin ellas es `EMPATE` y hay mayoría de elecciones, gana esa esquina con `TipoDecision.DESEMPATE`. Sin mayoría, el resultado sigue siendo `EMPATE` (la central no deja cerrar).
- **Central:** guarda cada elección en la tabla `desempate` (SQLite, migración solo de expansión) antes del `ACK`; las repetidas se reconocen por el `id` del mensaje, como `SUBMIT_ROUND`. La central toma `seat` y `fightId` de la sesión aprobada, nunca del mensaje.
- **Lo que no cambia:** las tarjetas firmadas, su `FinalCardHash` y el cálculo cuando no hay empate.

## Alternatives
- **Que el supervisor elija el ganador en la central:** contradice el pedido (deciden los jueces). Queda como salida para el caso sin mayoría (pregunta abierta 1).
- **Pedir un round extra con puntos:** el pedido es elegir ganador, sin puntos. No.
- **Reutilizar `SUBMIT_ROUND` con un round 0:** mezcla puntos con una elección y rompe la validación de puntajes. No.

## Consequences
- Cambia `core`, que consumen las dos apps: mensaje de contrato a `impact:CORE-009` antes de empujar (ADR 0001/0003).
- Un teléfono sin la versión nueva no entiende `TIEBREAK_REQUEST`; la central lo muestra como «no contestó» y aplica la pregunta abierta 2.
- Revertir: sin elecciones, el cálculo es el de hoy; la tabla se queda.
