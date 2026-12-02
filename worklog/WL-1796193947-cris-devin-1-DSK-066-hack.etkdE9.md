# worklog/WL-1796193947-cris-devin-1-DSK-066-hack.etkdE9.md · DSK-066

## Live summary
- Done: Claim created; implementation pending
- Decision: Own branch and worktree
- Why: Parallel work without touching the main checkout
- Failing: 3 pruebas existentes fijan el borrado al 5.º fallo: SeatTokensTest.java:42, JudgeHubTest.java:482, JudgeHubVueltaTest.java:238; falta autorización humana para cambiarlas
- Commands: `central/gradlew -p central test --tests 'com.sigebox.central.server.*'`
- Next: prueba: 5 JOIN con tokens inventados al lugar 1 y luego el JOIN legítimo → JOIN_APPROVED o JOIN_PENDING

## History
- 1796193947 | CLAIMED | cris-devin-1 | claim; next: prueba: 5 JOIN con tokens inventados al lugar 1 y luego el JOIN legítimo → JOIN_APPROVED o JOIN_PENDING; lessons shown #20,#13,#11 | Harness: unknown | Model: unknown
- 1796194503 | BLOCKED | cris-devin-1 | 3 pruebas existentes fijan el borrado al 5.º fallo: SeatTokensTest.java:42, JudgeHubTest.java:482, JudgeHubVueltaTest.java:238; falta autorización humana para cambiarlas | Harness: unknown | Model: unknown
