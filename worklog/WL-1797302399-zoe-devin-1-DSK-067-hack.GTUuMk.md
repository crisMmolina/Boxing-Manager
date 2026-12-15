# worklog/WL-1797302399-zoe-devin-1-DSK-067-hack.GTUuMk.md · DSK-067

## Live summary
- Done: Arreglo empujado en febb0101: las búsquedas sin cupo esperan en fila (una por conexión, orden de llegada) y se consultan al volver el cupo; tope igual, 5 por segundo. 11 pruebas nuevas en JudgeHubBusquedasTest en verde; server.* 102 de 104. Rojo previo en 4d2531a
- Decision: Fila de espera FIFO dentro de JudgeHub; el PING de una conexión con búsqueda en espera se ignora; todo CODE_UNKNOWN cuenta para el cierre al 5.º
- Why: Respuesta inmediata + tope global no distingue al juez del intruso que reconecta; la fila da turno sin subir el tope ni salir de Paths. El teléfono late PING cada 5 s antes de unirse y la espera llega a ~2.6 s con 10 inventadas delante
- Failing: JudgeHubCodeTest.java:211 y :262 (2 pruebas viejas que fijan el bug); pedido de allow --tests en el mensaje #523 a human
- Commands: central/gradlew -p central test --tests 'com.sigebox.central.server.*'
- Next: Con el allow de un humano: reescribir las 2 pruebas viejas (la búsqueda sin cupo espera y se contesta al volver el cupo), uak log DSK-067 --state CLAIMED, Verify + bash .uak/bin/smoke + central build, revisión de seguridad, PR y uak done

## History
- 1797302399 | CLAIMED | zoe-devin-1 | claim; next: prueba en rojo: 10 conexiones inundan CODE_LOOKUP con códigos inventados y el CODE_LOOKUP válido de otra conexión recibe CODE_INFO en su primer intento; lessons shown #20,#13,#11 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797302975 | CLAIMED | zoe-devin-1 | heartbeat; lease until 1797317375 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797303642 | CLAIMED | zoe-devin-1 | checkpoint; next: Implementar la fila de espera en JudgeHub.onCodeLookup con sus pruebas; pedir a zoe el allow --tests para las dos pruebas viejas | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797304255 | CLAIMED | zoe-devin-1 | heartbeat; lease until 1797318655 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797304411 | BLOCKED | zoe-devin-1 | 2 pruebas existentes fijan el CODE_UNKNOWN sin cupo: JudgeHubCodeTest.java:211 (elLimiteEsDeTodaLaCentralNoSoloDeCadaConexion) y :262 (sinCupoGlobalNoSeCuentaComoIntentoFallido); falta autorización humana para cambiarlas (uak allow DSK-067 --tests). El arreglo está en febb0101 sin entregar | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797304463 | BLOCKED | zoe-devin-1 | checkpoint; next: Con el allow de un humano: reescribir las 2 pruebas viejas (la búsqueda sin cupo espera y se contesta al volver el cupo), uak log DSK-067 --state CLAIMED, Verify + bash .uak/bin/smoke + central build, revisión de seguridad, PR y uak done | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797305022 | CLAIMED | zoe-devin-1 | zoe autorizó cambiar las 2 pruebas viejas (uak allow DSK-067 --tests); sigo: reescribirlas, Verify, smoke, PR y done | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797306096 | CLAIMED | zoe-devin-1 | heartbeat; lease until 1797320496 | Harness: devin | Model: claude-fable-5.2-max-fast
