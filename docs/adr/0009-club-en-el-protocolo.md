# ADR 0009 · Club opcional de cada esquina en el protocolo
- Status: accepted (cris, 2026-12-21) · Date: 2026-12-21 · Decider: cris y zoe · Spec: 013 §Inventario (En vivo, Espera la siguiente pelea) · Relacionado: ADR 0008 (un evento es un torneo) · principios 2 y 4

## Context
El rediseño v7 (spec 013) muestra el club bajo el nombre de cada peleador en En vivo de la central («Club Tlalpan», «Coyoacán») y en «Espera la siguiente pelea» del teléfono. Con la spec 012 y el ADR 0008, toda pelea de un evento nuevo es un combate del torneo, y sus peleadores ya tienen club (`peleador.club`, V5). Pero el teléfono recibe solo los nombres, en `JOIN_APPROVED`, `STATE` y `NEXT_FIGHT`. Cambiar el protocolo obliga a publicar las dos apps juntas (ADR 0002), y por eso esto lleva ADR.

## Decision
- `core` (CORE-018): `JOIN_APPROVED`, `STATE` y `NEXT_FIGHT` ganan `redClub` y `blueClub` **opcionales**: texto de 1 a 60 caracteres, con las mismas reglas de texto que los nombres; si no hay club, el campo se omite. Se actualizan el Schema, el record (conservando el constructor sin club) y el ejemplo de `demo_data/mensajes/`. `v` sigue en 1.
- `central` (DSK-110): el club sale de `peleador.club` del combate de la pelea, y `JudgeHub` lo manda en los tres mensajes. Un evento anterior (cartelera a mano) no tiene club y no lo manda. **Sin migración.**
- `android` (AND-054): se muestra bajo el nombre cuando llega. Si no llega, no se muestra nada.

## Alternatives
- **No mostrar el club:** las pantallas de referencia quedan incompletas en dos lugares.
- **Mandar el club dentro del nombre** («Diego Ramírez · Tlalpan»): rompe la validación de nombres y el acta.
- **Una columna de club en `fight`:** no hace falta, porque la pelea de un evento nuevo ya apunta a su combate y a sus peleadores.

## Consequences
- Compatible en los dos sentidos: un teléfono viejo ignora campos desconocidos (`Messages.decode`), y uno nuevo con una central vieja no recibe el campo y no lo muestra.
- El club nunca entra al cálculo del resultado (principio 2) ni sale de la red del evento (principio 4).
- Rollback: revertir los PR de CORE-018, DSK-110 y AND-054.
