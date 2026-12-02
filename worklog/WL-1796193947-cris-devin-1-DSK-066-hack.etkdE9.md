# worklog/WL-1796193947-cris-devin-1-DSK-066-hack.etkdE9.md · DSK-066

## Live summary
- Done: pruebas nuevas (SeatTokensIntentosTest, JudgeHubIntrusosTest) + implementación: sin borrado por fallos, código con cupo por lugar (5 + 1/s) y global (5/s), CODE_INFO previo exime del cupo, bitácora 1/min/lugar
- Decision: el token se compara siempre; el código solo con cupo o si la conexión ya lo encontró con CODE_LOOKUP
- Why: el token de 128 bits no se adivina; el riesgo es el código de 6 dígitos; el teléfono siempre busca antes del JOIN con código
- Failing: cris decide no cambiar las 3 pruebas que fijan el borrado al 5.º fallo (SeatTokensTest:42, JudgeHubTest:483, JudgeHubVueltaTest:239); el arreglo queda en feat/dsk-066 (99c6be1f) sin entregar
- Commands: bash .uak/bin/q central/gradlew -p central test
- Next: humano autoriza cambiar las 3 pruebas viejas; luego security-reviewer + push + PR + done (líder)

## History
- 1796193947 | CLAIMED | cris-devin-1 | claim; next: prueba: 5 JOIN con tokens inventados al lugar 1 y luego el JOIN legítimo → JOIN_APPROVED o JOIN_PENDING; lessons shown #20,#13,#11 | Harness: unknown | Model: unknown
- 1796194503 | BLOCKED | cris-devin-1 | 3 pruebas existentes fijan el borrado al 5.º fallo: SeatTokensTest.java:42, JudgeHubTest.java:482, JudgeHubVueltaTest.java:238; falta autorización humana para cambiarlas | Harness: unknown | Model: unknown
- 1796194514 | BLOCKED | cris-devin-1 | checkpoint; next: humano autoriza cambiar las 3 pruebas viejas; luego security-reviewer + push + PR + done (líder) | Harness: unknown | Model: unknown
- 1796225025 | BLOCKED | cris-devin-1 | cris decide no cambiar las 3 pruebas que fijan el borrado al 5.º fallo (SeatTokensTest:42, JudgeHubTest:483, JudgeHubVueltaTest:239); el arreglo queda en feat/dsk-066 (99c6be1f) sin entregar | Harness: unknown | Model: unknown
- 1796225662 | BLOCKED | cris | handover; cris-devin-1 → cris-box by cris | Harness: claude-code | Model: unknown
