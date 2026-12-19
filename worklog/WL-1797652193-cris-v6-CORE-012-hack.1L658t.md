# worklog/WL-1797652193-cris-v6-CORE-012-hack.1L658t.md · CORE-012

## Live summary
- Done: tamaño y descansos; fixture 26 hojas; N=1, N=2, nombres, mitades ±1
- Decision: regla general de mitades ⌈n/2⌉ y ⌊n/2⌋; 14 y 22 documentadas (decisión reversible pendiente de cris)
- Why: la regla general cumple la spec y coincide con 24 de 26 hojas
- Failing: uak red RED_OK falso (Gradle no arrancó); q y smoke fallaron con demonio de Gradle, resueltos con GRADLE_OPTS=-Dorg.gradle.daemon=false
- Commands: core/gradlew -p core build exit 0; bash .uak/bin/smoke exit 0
- Next: Integrated in main: 40f42d42b14751b57c47e40b84937d187aa985d5

## History
- 1797652193 | CLAIMED | cris-v6 | claim; next: sacar de `GRAFICA BOX 2.2.xlsm` (cris lo tiene) los lugares de cada hoja al fixture y escribir la prueba de N = 6 (descansos en 3 y 6); lessons shown #20,#13,#11 | Harness: unknown | Model: unknown
- 1797652983 | CLAIMED | cris-v6 | pending decision CORE-012-1797652983; option: Llave.para usa la regla general (mitades ⌈n/2⌉ y ⌊n/2⌋) y LlaveTest documenta que las hojas 14 y 22 de GRAFICA BOX no la siguen; no se cambia la hoja; Why: la regla general cumple la propiedad de mitades (±1) que pide la spec y coincide con 24 de 26 hojas; 14 y 22 esperan la decisión de cris | Harness: unknown | Model: unknown
- 1797653037 | REVIEW | cris-v6 | done; PR https://github.com/crisMmolina/Boxing-Manager/pull/233; evidence: core/gradlew -p core build exit 0 (GRADLE_OPTS=-Dorg.gradle.daemon=false); smoke exit 0. Rojo real con stubs: core/gradlew -p core test --no-daemon --tests LlaveTest, 30 de 31 fallan por aserción (la que pasa, conMasDeUnoNoHayCampeon, ya devolvía vacío); el RED_OK de uak red fue falso (Gradle no arrancó). Decisión 14/22 registrada (reversible, pendiente de cris). Criterios: tamaño y descansos; fixture 26 hojas (24 coinciden, 14 y 22 documentadas); N=1 campeón; N=2 final; nombres de ronda; mitades ±1 y lugares 1..N para N 1..128 · red at 7de3ab4: exit 1 (no assertion line recognized: the reviewer reads the log); reviewer: - | Harness: unknown | Model: unknown
- 1797653049 | REVIEW | cris-v6 | checkpoint; next: Wait for review of SHA 004dd0e9 | Harness: unknown | Model: unknown
- 1797653672 | REVIEW | cris-2 | review; approve; SHA 004dd0e91a46fef33ed61a5a316e24c9f513e2b0; reviewer cris-2 (checks green) | Harness: claude-code | Model: claude-opus-5-5
- 1797654765 | REVIEW | cris-v6 | pending decision CORE-012-1797654765; option: Se mantiene Llave.para con la regla de mitades; las hojas 14 y 22 se tratan como error de plantilla; Why: cris respondió en chat: «La regla, mitad y mitad» (relayado por la sesión que lo pidió; cris-2 aprobó el SHA 004dd0e9) | Harness: unknown | Model: unknown
- 1797654770 | REVIEW | cris-v6 | heartbeat; lease until 1797741170 | Harness: unknown | Model: unknown
- 1797655034 | INTEGRATED | cris-v6 | merge; smoke and Verify PASS (smoke: full); commit 40f42d42b14751b57c47e40b84937d187aa985d5; reviewer cris-2 | Harness: unknown | Model: unknown
