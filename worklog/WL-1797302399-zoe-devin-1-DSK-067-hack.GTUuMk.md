# worklog/WL-1797302399-zoe-devin-1-DSK-067-hack.GTUuMk.md · DSK-067

## Live summary
- Done: PR 217 abierto y uak done en a2157fa: server.* 104 pruebas en verde, smoke exit 0 (core y central completo, 535 pruebas; android SKIP), revisión de seguridad RISK LOW, 2 pruebas viejas cambiadas con allow --tests de zoe. Rojo en 4d2531a
- Decision: Fila de espera FIFO para las búsquedas sin cupo dentro de JudgeHub; tope igual (5 consultadas por segundo); PING ignorado mientras la búsqueda espera
- Why: Con respuesta inmediata y tope global el juez no se distingue del intruso que reconecta; la fila le da turno sin subir el tope ni salir de Paths
- Failing: Nada en rojo. Límite previo que queda: con 16 conexiones sin autenticar la más vieja se cierra aunque espere (MAX_UNAUTHENTICATED); está en Debt del PR
- Commands: central/gradlew -p central test --tests 'com.sigebox.central.server.*' ; bash .uak/bin/smoke
- Next: Integrated in main: b1317df0ed8cfeb86a6bcc7f2404da886e1f587e

## History
- 1797302399 | CLAIMED | zoe-devin-1 | claim; next: prueba en rojo: 10 conexiones inundan CODE_LOOKUP con códigos inventados y el CODE_LOOKUP válido de otra conexión recibe CODE_INFO en su primer intento; lessons shown #20,#13,#11 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797302975 | CLAIMED | zoe-devin-1 | heartbeat; lease until 1797317375 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797303642 | CLAIMED | zoe-devin-1 | checkpoint; next: Implementar la fila de espera en JudgeHub.onCodeLookup con sus pruebas; pedir a zoe el allow --tests para las dos pruebas viejas | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797304255 | CLAIMED | zoe-devin-1 | heartbeat; lease until 1797318655 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797304411 | BLOCKED | zoe-devin-1 | 2 pruebas existentes fijan el CODE_UNKNOWN sin cupo: JudgeHubCodeTest.java:211 (elLimiteEsDeTodaLaCentralNoSoloDeCadaConexion) y :262 (sinCupoGlobalNoSeCuentaComoIntentoFallido); falta autorización humana para cambiarlas (uak allow DSK-067 --tests). El arreglo está en febb0101 sin entregar | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797304463 | BLOCKED | zoe-devin-1 | checkpoint; next: Con el allow de un humano: reescribir las 2 pruebas viejas (la búsqueda sin cupo espera y se contesta al volver el cupo), uak log DSK-067 --state CLAIMED, Verify + bash .uak/bin/smoke + central build, revisión de seguridad, PR y uak done | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797305022 | CLAIMED | zoe-devin-1 | zoe autorizó cambiar las 2 pruebas viejas (uak allow DSK-067 --tests); sigo: reescribirlas, Verify, smoke, PR y done | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797306096 | CLAIMED | zoe-devin-1 | heartbeat; lease until 1797320496 | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797306470 | REVIEW | zoe-devin-1 | done; PR https://github.com/crisMmolina/Boxing-Manager/pull/217; evidence: central/gradlew -p central test --tests 'com.sigebox.central.server.*' exit 0 (104 pruebas, 0 fallas) en a2157fa; bash .uak/bin/smoke exit 0 (core y central completo: 535 pruebas, 0 fallas, 12 omitidas por entorno; android SKIP: el worktree no tiene SDK configurado y el cambio no toca android ni core); smoke completo en vez de --affected (lección #20). Rojo en 4d2531a (AssertionFailedError en JudgeHubBusquedasTest.java:128): 14 de 20 y 8 de 20 búsquedas válidas recibían CODE_UNKNOWN; ahora 20 de 20 reciben CODE_INFO a la primera bajo 3 inundaciones de 10 conexiones (espera máxima 2.6 s) y el tope sigue en 5 consultadas por segundo. Revisión de seguridad de solo lectura: RISK LOW. 2 pruebas viejas cambiadas con uak allow --tests de zoe · existing tests changed with a human's approval (zoe) · red at 4d2531a:     org.opentest4j.AssertionFailedError at JudgeHubBusquedasTest.java:128; reviewer: - | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797306587 | REVIEW | zoe-devin-1 | checkpoint; next: Esperar la revisión del SHA a2157fa (uak wait DSK-067 --for approve); con approve: uak heartbeat DSK-067 y uak merge DSK-067; con reject: arreglar, push y uak done con --note | Harness: devin | Model: claude-fable-5.2-max-fast
- 1797316490 | REVIEW | cris-devin-1 | review; approve; SHA a2157fa682a3a6916a3251027259c7dbc2f460bc; reviewer cris-devin-1 (checks green) | Harness: unknown | Model: unknown
- 1797317942 | INTEGRATED | cris-devin-1 | merge; smoke and Verify PASS (smoke: full); commit b1317df0ed8cfeb86a6bcc7f2404da886e1f587e; reviewer cris-devin-1 | Harness: unknown | Model: unknown
