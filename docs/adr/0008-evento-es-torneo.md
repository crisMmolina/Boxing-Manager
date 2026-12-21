# ADR 0008 · Un evento es un torneo: una sola lista de peleas y los jueces se unen por división
- Status: accepted · Date: 2026-12-21 · Decider: cris

## Context
La spec 011 agregó el torneo al evento sin reusar `funcion_card` (plan 011 §Design): la cartelera no tiene ronda, lugar ni resultado de papel. Pero las pantallas del evento siguieron leyendo solo la cartelera, y `CombateService.pelearEnVivo` crea peleas fuera de ella. Resultado: dos listas, dos numeraciones, dos bitácoras, y jueces que no pasan solos a la siguiente pelea del torneo (spec 012 §Problem). Tres decisiones cuestan revertir.

## Decision
1. **Todo evento nuevo es un torneo.** Sus peleas son los combates de sus divisiones; la cartelera a mano queda solo para consultar eventos anteriores. «Nuevo evento» ya no crea cartelera.
2. **Una sola lectura, `PeleasDelEvento`,** en el orden de las sesiones y con el número de Sesiones, es la única fuente de «la pelea N», «la siguiente pelea» y «N de M» para todas las pantallas, reportes y la bitácora. Es una lectura, no una tabla: el avance se sigue calculando en `core` (ADR 0007).
3. **Los jueces se unen por división.** Dentro de la misma división, los lugares aprobados se copian y se avisa `NEXT_FIGHT` (ADR 0002). Al cambiar de división, la central avisa `DIVISION_ENDED` (mensaje nuevo, solo central → teléfono) y la nueva pelea pide códigos nuevos.

## Alternatives
- *Meter los combates en `funcion_card`:* una sola tabla, pero sin ronda, lugar ni papel, y con dos fuentes de verdad para el orden (sesión y cartelera). Rechazada en el plan 011 y otra vez aquí.
- *Mantener eventos mixtos (cartelera a mano + torneo):* cris lo descartó: todo evento tiene torneo.
- *Copiar los lugares siempre, en cualquier división:* menos uniones, pero cris pidió que los jueces se unan por división.
- *Reusar `EVENT_ENDED` al cambiar de división:* sin cambio de protocolo, pero el teléfono diría «El evento terminó», que es falso y confunde al juez.

## Consequences
- Fácil: cada pantalla pregunta lo mismo al mismo lugar; un solo número de pelea en todo el evento; QA-014 puede comparar todo contra una sola lista.
- Difícil: un cambio de protocolo (CORE-017) obliga a instalar la central y el APK juntos. Las pruebas que asumían la cartelera a mano cambian (con `allow --tests` de cris).
- Revertir: los datos no cambian (sin migración destructiva); revertir es volver a leer la cartelera.
