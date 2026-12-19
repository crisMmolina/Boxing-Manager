# worklog/WL-1797652190-cris-devin-1-CORE-011-hack.73GtBc.md · CORE-011

## Live summary
- Done: core/gradlew -p core build exit 0; cobertura torneo 98,8 %; smoke exit 0; rojo en ConcentradoTest.java:170 · red at 7de3ab4:     org.opentest4j.AssertionFailedError at ConcentradoTest.java:170
- Decision: solo INCOMPLETA queda fuera de divisiones; REPETIDA se marca en todas las filas del nombre y NO_RECONOCIDA sigue en su division; agrupar llama a revisar (idempotente); orden de peso: numeros, luego +N, luego no reconocidos
- Why: la spec 011 §A solo aparta las filas incompletas y pide marcar el resto para corregir a mano
- Failing: ninguno
- Commands: uak red CORE-011 (RED_OK asercion); bash .uak/bin/q core/gradlew -p core build (OK, torneo 83/84 lineas, total 821/837)
- Next: Integrated in main: c9e6f0514ed11fc0ef33ed35983021489cdb55b5

## History
- 1797652190 | CLAIMED | cris-devin-1 | claim; next: prueba: tres filas con NBSP y variantes de categoría dan una sola `ClaveDivision`; lessons shown #20,#13,#11 | Harness: unknown | Model: unknown
- 1797652304 | CLAIMED | cris-devin-1 | checkpoint; next: contrato + push + PR + done (lider) | Harness: unknown | Model: unknown
- 1797652542 | REVIEW | cris-devin-1 | done; PR https://github.com/crisMmolina/Boxing-Manager/pull/230; evidence: core/gradlew -p core build exit 0; cobertura torneo 98,8 %; smoke exit 0; rojo en ConcentradoTest.java:170 · red at 7de3ab4:     org.opentest4j.AssertionFailedError at ConcentradoTest.java:170; reviewer: - | Harness: unknown | Model: unknown
- 1797652830 | REVIEW | cris-v6 | review; approve; SHA faa965c83af71544f9e2d1484ca63919a8e09ed7; reviewer cris-v6 (checks running) | Harness: claude-code | Model: claude-opus-5-5
- 1797653465 | REVIEW | cris-devin-1 | heartbeat; lease until 1797739865 | Harness: unknown | Model: unknown
- 1797653700 | INTEGRATED | cris-devin-1 | merge; smoke and Verify PASS (smoke: full); commit c9e6f0514ed11fc0ef33ed35983021489cdb55b5; reviewer cris-v6 | Harness: unknown | Model: unknown
