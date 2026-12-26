# worklog/WL-1798252048-cris-terminal-28-DSK-127-hack.eTipNZ.md · DSK-127

## Live summary
- Done: Rojo con uak red en 5fc1733 (5 de 6 fallan en su aserción). Verify verde. Suite central con --no-build-cache cleanTest test: 1061 pruebas, 0 fallan. Código anterior (esquema 5) abre la base con V6 y crea eventos sin error. ADR 0011 aceptado por cris el 25/12 · red at 5fc1733:     org.opentest4j.AssertionFailedError at EventoAbiertoTest.java:114
- Decision: Tabla de una fila; sin fila, el más nuevo
- Why: Una base anterior abre igual y la versión anterior ignora la tabla
- Failing: Ninguno
- Commands: caffeinate -d central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.db.*' --tests 'com.sigebox.central.ui.funcion.*'
- Next: Integrated in main: 3a2b66aeca4c5cbaddf3386a8de72448e31bb9a1

## History
- 1798252048 | CLAIMED | cris-terminal-28 | claim; next: Prueba: con dos eventos, el abierto se conserva al reiniciar; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1798252268 | CLAIMED | cris-terminal-28 | checkpoint; next: Suite completa verde y uak done; cris acepta el ADR 0011 | Harness: unknown | Model: unknown
- 1798252456 | REVIEW | cris-terminal-28 | done; PR none; evidence: Rojo con uak red en 5fc1733 (5 de 6 fallan en su aserción). Verify verde. Suite central con --no-build-cache cleanTest test: 1061 pruebas, 0 fallan. Código anterior (esquema 5) abre la base con V6 y crea eventos sin error. ADR 0011 aceptado por cris el 25/12 · red at 5fc1733:     org.opentest4j.AssertionFailedError at EventoAbiertoTest.java:114; reviewer: - | Harness: unknown | Model: unknown
- 1798255851 | REVIEW | cris-v6b | review; approve; SHA 51ac3279906490ebd1111d6088a86605d1c3ade9; reviewer cris-v6b (checks unknown) | Harness: claude-code | Model: claude-opus-5-6
- 1798257075 | REVIEW | cris-terminal-28 | merge rechazado; Smoke red or product unverified: BUILD FAILED in 18m 7s (log: /Users/cristophermmolina/Documents/Projects/box/Boxing-Manager/.git/worktrees/dsk-127/uak-out/gate-DSK-127-smoke-1798257075.log) | Harness: unknown | Model: unknown
- 1798258760 | INTEGRATED | cris-terminal-28 | merge; smoke and Verify PASS (smoke: full); commit 3a2b66aeca4c5cbaddf3386a8de72448e31bb9a1; reviewer cris-v6b | Harness: unknown | Model: unknown
