# worklog/WL-1797839770-cris-v6b-CORE-017-hack.bZmiW1.md · CORE-017

## Live summary
- Done: schema+record+MessageType+sealed+fixture+README+tests
- Decision: DIVISION_ENDED sin copiar lugares
- Why: ADR 0008 §3
- Failing: ninguno
- Commands: core/gradlew -p core build --no-daemon
- Next: review

## History
- 1797839770 | CLAIMED | cris-v6b | claim; next: prueba: decodificar el fixture DIVISION_ENDED.json da fightId y division; lessons shown #22,#20,#13,#11 | Harness: unknown | Model: unknown
- 1797840672 | CLAIMED | cris-v6b | pending decision CORE-017-1797840672; option: Ampliar Paths de CORE-017 con core/src/main/java/com/sigebox/core/protocol/Message.java (añadir DivisionEnded al permits de la interfaz sealed) y core/src/test/java/com/sigebox/core/protocol/ProtocolSchemaTest.java (solo añadir la muestra de DivisionEnded a la lista, sin cambiar aserciones); Why: Sin ellos core no compila (sealed permits) y ProtocolSchemaTest falla por el conteo de MessageType; cris autorizó en chat: 'sí, autorizo ampliar los Paths de CORE-017' | Harness: unknown | Model: unknown
- 1797841559 | CLAIMED | cris-v6b | checkpoint; next: review | Harness: unknown | Model: unknown
