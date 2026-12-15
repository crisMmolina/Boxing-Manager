# worklog/WL-1797302399-zoe-devin-1-DSK-067-hack.GTUuMk.md · DSK-067

## Live summary
- Done: Rojo registrado en 4d2531a (uak red: AssertionFailedError en JudgeHubBusquedasTest.java:128) y empujado a feat/dsk-067. Reproduce el bug: con 10 conexiones inundando CODE_LOOKUP, 14 de 20 búsquedas válidas (inundación rápida) y 8 de 20 (pausada) reciben CODE_UNKNOWN. Línea base de server.* en verde antes del cambio
- Decision: Las búsquedas sin cupo esperan su turno en orden de llegada en vez de recibir CODE_UNKNOWN; el cupo sigue en 5 comprobadas por segundo en toda la central
- Why: Con respuesta inmediata y cupo global, una conexión nueva del intruso no se distingue de la del juez; solo la espera en fila garantiza el turno sin subir el tope de fuerza bruta. Conn no trae la dirección remota y no está en Paths
- Failing: 2 pruebas existentes fijan el CODE_UNKNOWN sin cupo: JudgeHubCodeTest.java:211 (elLimiteEsDeTodaLaCentralNoSoloDeCadaConexion) y :262 (sinCupoGlobalNoSeCuentaComoIntentoFallido); falta autorización humana para cambiarlas (uak allow DSK-067 --tests). El arreglo está en febb0101 sin entregar
- Commands: central/gradlew -p central test --tests 'com.sigebox.central.server.*'
- Next: Implementar la fila de espera en JudgeHub.onCodeLookup con sus pruebas; pedir a zoe el allow --tests para las dos pruebas viejas

## History
- 1797302399 | CLAIMED | zoe-devin-1 | claim; next: prueba en rojo: 10 conexiones inundan CODE_LOOKUP con códigos inventados y el CODE_LOOKUP válido de otra conexión recibe CODE_INFO en su primer intento; lessons shown #20,#13,#11 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797302975 | CLAIMED | zoe-devin-1 | heartbeat; lease until 1797317375 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797303642 | CLAIMED | zoe-devin-1 | checkpoint; next: Implementar la fila de espera en JudgeHub.onCodeLookup con sus pruebas; pedir a zoe el allow --tests para las dos pruebas viejas | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797304255 | CLAIMED | zoe-devin-1 | heartbeat; lease until 1797318655 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797304411 | BLOCKED | zoe-devin-1 | 2 pruebas existentes fijan el CODE_UNKNOWN sin cupo: JudgeHubCodeTest.java:211 (elLimiteEsDeTodaLaCentralNoSoloDeCadaConexion) y :262 (sinCupoGlobalNoSeCuentaComoIntentoFallido); falta autorización humana para cambiarlas (uak allow DSK-067 --tests). El arreglo está en febb0101 sin entregar | Harness: devin | Model: claude-fable-5.2-max-fast
