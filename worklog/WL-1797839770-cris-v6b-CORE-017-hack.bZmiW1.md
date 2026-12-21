# worklog/WL-1797839770-cris-v6b-CORE-017-hack.bZmiW1.md · CORE-017

## Live summary
- Done: core/gradlew -p core build --no-daemon --rerun-tasks: BUILD SUCCESSFUL, 468 tests 0 fallos, jacoco OK; red: 6/9 de DivisionEndedTest fallan por aserción con stub sin validación · red at 70ca41e:     org.opentest4j.AssertionFailedError at DivisionEndedTest.java:54 · red at 70ca41e:     org.opentest4j.AssertionFailedError at DivisionEndedTest.java:54
- Decision: DIVISION_ENDED sin copiar lugares
- Why: ADR 0008 §3
- Failing: ninguno
- Commands: core/gradlew -p core build --no-daemon
- Next: Integrated in main: 48991b1f37e452a2e21cf1f367b7e3adaff5ae08

## History
- 1797839770 | CLAIMED | cris-v6b | claim; next: prueba: decodificar el fixture DIVISION_ENDED.json da fightId y division; lessons shown #22,#20,#13,#11 | Harness: unknown | Model: unknown
- 1797840672 | CLAIMED | cris-v6b | pending decision CORE-017-1797840672; option: Ampliar Paths de CORE-017 con core/src/main/java/com/sigebox/core/protocol/Message.java (añadir DivisionEnded al permits de la interfaz sealed) y core/src/test/java/com/sigebox/core/protocol/ProtocolSchemaTest.java (solo añadir la muestra de DivisionEnded a la lista, sin cambiar aserciones); Why: Sin ellos core no compila (sealed permits) y ProtocolSchemaTest falla por el conteo de MessageType; cris autorizó en chat: 'sí, autorizo ampliar los Paths de CORE-017' | Harness: unknown | Model: unknown
- 1797841559 | CLAIMED | cris-v6b | checkpoint; next: review | Harness: unknown | Model: unknown
- 1797841571 | REVIEW | cris-v6b | done; PR none; evidence: core/gradlew -p core build --no-daemon --rerun-tasks: BUILD SUCCESSFUL, 468 tests 0 fallos, jacoco OK; red: 6/9 de DivisionEndedTest fallan por aserción con stub sin validación · red at 70ca41e:     org.opentest4j.AssertionFailedError at DivisionEndedTest.java:54 · red at 70ca41e:     org.opentest4j.AssertionFailedError at DivisionEndedTest.java:54; reviewer: - | Harness: unknown | Model: unknown
- 1797841683 | REVIEW | cris-2 | review; approve; SHA af7535738f7536b1f2b13839069294e8347ee2d0; reviewer cris-2 (checks unknown) | Harness: claude-code | Model: claude-sonnet-5-5
- 1797842841 | INTEGRATED | cris-v6b | merge; smoke and Verify PASS (smoke: full); commit 48991b1f37e452a2e21cf1f367b7e3adaff5ae08; reviewer cris-2 | Harness: unknown | Model: unknown
