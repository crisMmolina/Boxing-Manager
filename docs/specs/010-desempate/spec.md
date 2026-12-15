# Spec 010 · Sin empates: los jueces eligen ganador cuando la suma empata
- Status: approved (respuestas de cris el 2026-12-14: «decide la central», «sí», «sí, es cuando la suma total da empate») · pedido de cris, 2026-12-14: «no puede haber empates… con un clic en ese aviso se mande una ronda a los teléfonos/jueces para que ellos digan quién gana, esquina azul o roja… antes un aviso de por qué se le está preguntando, e incluir una vibración») · Owner: cris · PROJECT principles: 1, 2, 3
- Decisión que cuesta revertir: [ADR 0006](../../adr/0006-desempate.md) (mensajes nuevos del protocolo v1).
- Alcance: `core/` (protocolo y regla de ganador), `central/` (servidor, Resultado y acta), `android/` (pantalla de desempate) y `judge-sim`.

## Problem
Hoy, si al terminar la pelea el cálculo de `core` da `EMPATE` (por ejemplo 1–1 con un juez en empate, o empate de los totales), la central lo muestra como empate y la pelea se cierra así. En el reglamento del evento no puede haber empate: la mesa debe sacar un ganador. No existe un paso para pedirles a los jueces que decidan, ni un registro de esa decisión en el acta.

## Acceptance criteria (EARS)
### Aviso en la central
- CUANDO la pelea terminó, están todas las tarjetas finales y `core` dice que la suma total de la pelea empata (suma de los totales de todos los jueces, ya con descuentos, igual para Roja y Azul), la pantalla Resultado DEBERÁ mostrar un aviso fijo «Empate: los jueces deben elegir ganador» con el botón «Pedir desempate a los jueces», y «Cerrar pelea» NO DEBERÁ estar disponible hasta resolverlo.
- Un clic en el botón DEBERÁ mandar `TIEBREAK_REQUEST` a todos los jueces aprobados de la pelea y dejarlo en la bitácora; los que estén desconectados lo recibirán al volver (`STATE` lo indica).
- La pantalla DEBERÁ mostrar cuántos jueces ya eligieron (nunca qué eligió cada uno mientras falten votos, principio 3).

### En el teléfono del juez
- AL recibir `TIEBREAK_REQUEST`, el teléfono DEBERÁ vibrar y mostrar primero por qué se le pregunta («La suma de los jueces quedó empatada. Las reglas no permiten empate: elige quién gana.») y después dos opciones grandes, «Gana Roja» y «Gana Azul», sin puntos.
- La elección se confirma con el mismo gesto que una tarjeta (mantener para enviar), se guarda en la Outbox y se reenvía hasta el `ACK` (principio 1). No se puede salir sin elegir, igual que un round tardío.

### Resultado y acta
- El ganador por desempate DEBERÁ salir de `core` (principio 2): gana la esquina que elige la mayoría de los jueces; el resultado dice «por desempate» (`Desempate.Veredicto`; el tipo de decisión de `core` no cambia) y el acta (PDF, CSV, Excel) lista la elección de cada juez.
- Las tarjetas de puntos y las tarjetas finales firmadas no cambian.

## Out of scope
- Empate por terminación (la pelea terminó sin decisión): eso es `SIN_DECISION`, no un empate.
- Pedir desempate a mitad de la pelea.

## Decisiones de cris (2026-12-14)
1. **Elección dividida a la mitad** (2 o 4 jueces, p. ej. 2 Roja y 2 Azul): **decide la central.** El supervisor elige el ganador en Resultado y el acta lo dice («Desempate decidido por la central»).
2. **Un juez que no puede contestar** (teléfono perdido o sin batería): **sí**, el supervisor captura su elección en la central, como una tarjeta capturada desde papel, y el acta la marca como capturada.
3. **Cuándo se pide:** solo cuando **la suma total de la pelea da empate**: la suma de los totales de todos los jueces para Roja es igual a la de Azul. El empate de un solo juez no lo dispara.
