# ADR 0007 · Torneos: la llave y el avance viven en core; los resultados de papel son capturas
- Status: accepted · Date: 2026-12-18 · Decider: cris

## Context
La spec 011 convierte el evento en varios torneos (uno por división) con llave, sorteo, resultados y sesiones. Tres cosas cuestan revertir:
1. **Dónde vive la lógica.** Quién pelea con quién y quién avanza decide el resultado del torneo. El principio 2 dice que ningún número del resultado sale de otro lugar que `core`.
2. **Los resultados de papel.** Muchos combates no se juzgan con los teléfonos: se juzgan en papel, o no se pelean (WO/DWO; en la sesión de referencia fueron 8 de 16). Esos resultados no pasan por `ResultCalculator`.
3. **Leer Excel.** El concentrado llega como `.xlsx`. La central solo escribe Excel (`fastexcel`), y el modo marathon exige aprobación para cada dependencia nueva.

## Decision
1. **`core` decide la llave.** El paquete `com.sigebox.core.torneo` contiene el concentrado, la forma de la llave para cualquier N, el sorteo con semilla, el avance (descansos, WO y DWO), el método de un resultado y las sesiones. Es determinista: misma entrada y misma semilla dan la misma salida. La central guarda y muestra; no decide.
2. **El avance se calcula, no se guarda.** Se guardan el acomodo del sorteo, los movimientos y los resultados vigentes, y el avance se recalcula. Una corrección anula el resultado anterior con motivo (como los descuentos, ADR 0005) y el avance se rehace solo.
3. **Un resultado de papel es una captura.** Se guarda tal como se escribió (ganador, método, round, votación y, si se quiere, los totales), marcado `PAPEL`, con hora y en la bitácora. No se recalcula ni se valida contra tarjetas, igual que una tarjeta capturada desde papel. Los resultados en vivo siguen saliendo de `ResultCalculator` y se traducen con `ResultadoCombate.desde(...)`.
4. **Bloqueo del sorteo:** se bloquea al pulsar el botón o al crear la pelea del primer combate de la división. Los movimientos a mano siguen posibles, con motivo, mientras no toquen combates con resultado.
5. **Dependencia:** `org.dhatim:fastexcel-reader` (Apache-2.0, misma versión que `fastexcel`) pasa a `implementation` en `central`. Aprobada por cris el 2026-12-18.
6. **El tercer lugar no se modela todavía.** La llave expone a los perdedores de semifinal para poder agregarlo sin migrar datos.

## Alternatives
- *Lógica de la llave en la central:* más rápido de escribir, pero rompe el principio 2 y no se puede probar sin JavaFX.
- *Copiar las plantillas de `GRAFICA BOX` una por una:* no cubre N = 26–31 ni 33 o más.
- *Guardar quién está en cada lugar de cada ronda:* corregir un resultado obligaría a mutar en cascada y es fácil dejar la llave inconsistente.
- *Recalcular los resultados de papel a partir de totales:* el papel muchas veces solo trae la votación (3:2) o un WO. Exigir totales impediría capturar lo que de verdad pasó.
- *Concentrado en CSV:* sin dependencia nueva, pero obliga a la mesa a convertir el archivo. cris eligió aceptar `.xlsx`.

## Consequences
- Fácil: probar el torneo completo en `core` sin UI; reproducir cualquier sorteo con su semilla; corregir un resultado sin dejar la llave inconsistente.
- Difícil: `core` crece con un paquete nuevo (lo revisan cris y zoe, CODEOWNERS). Cada cambio de su API pide un mensaje de contrato.
- Los reportes deben distinguir «papel» de «en vivo».
- Revertir: la migración solo agrega tablas (`V5__torneos.sql`), así que quitar la sección deja intactos los eventos de cartelera plana. La dependencia se puede quitar si se vuelve a CSV.
