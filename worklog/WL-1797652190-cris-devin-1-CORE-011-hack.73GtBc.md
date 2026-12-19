# worklog/WL-1797652190-cris-devin-1-CORE-011-hack.73GtBc.md · CORE-011

## Live summary
- Done: 5 criterios en verde (25 pruebas ConcentradoTest), commit faa965c8 local
- Decision: solo INCOMPLETA queda fuera de divisiones; REPETIDA se marca en todas las filas del nombre y NO_RECONOCIDA sigue en su division; agrupar llama a revisar (idempotente); orden de peso: numeros, luego +N, luego no reconocidos
- Why: la spec 011 §A solo aparta las filas incompletas y pide marcar el resto para corregir a mano
- Failing: ninguno
- Commands: uak red CORE-011 (RED_OK asercion); bash .uak/bin/q core/gradlew -p core build (OK, torneo 83/84 lineas, total 821/837)
- Next: contrato + push + PR + done (lider)

## History
- 1797652190 | CLAIMED | cris-devin-1 | claim; next: prueba: tres filas con NBSP y variantes de categoría dan una sola `ClaveDivision`; lessons shown #20,#13,#11 | Harness: unknown | Model: unknown
- 1797652304 | CLAIMED | cris-devin-1 | checkpoint; next: contrato + push + PR + done (lider) | Harness: unknown | Model: unknown
