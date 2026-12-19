# CORE-012
ID: CORE-012
State: INTEGRATED
Owner: cris-v6
Branch: feat/core-012
Worktree: /Users/cristophermmolina/Documents/Projects/box/Boxing-Manager-wt/core-012
Worklog: worklog/WL-1797652193-cris-v6-CORE-012-hack.1L658t.md
Priority: P1
Paths: core/src/main/java/com/sigebox/core/torneo/Llave.java, core/src/main/java/com/sigebox/core/torneo/Ronda.java, core/src/test/java/com/sigebox/core/torneo/LlaveTest.java, core/src/test/resources/torneo/grafica-box-lugares.json
Depends: —
Verify: `core/gradlew -p core build`
Lease-Until: 0
Updated: 1797655034
Task-Base: 7de3ab49de9afd7c37331df80c7ce1ba3b2efaca
Next: Integrated in main: 40f42d42b14751b57c47e40b84937d187aa985d5
PR: https://github.com/crisMmolina/Boxing-Manager/pull/233
Evidence: core/gradlew -p core build exit 0 (GRADLE_OPTS=-Dorg.gradle.daemon=false); smoke exit 0. Rojo real con stubs: core/gradlew -p core test --no-daemon --tests LlaveTest, 30 de 31 fallan por aserción (la que pasa, conMasDeUnoNoHayCampeon, ya devolvía vacío); el RED_OK de uak red fue falso (Gradle no arrancó). Decisión 14/22 registrada (reversible, pendiente de cris). Criterios: tamaño y descansos; fixture 26 hojas (24 coinciden, 14 y 22 documentadas); N=1 campeón; N=2 final; nombres de ronda; mitades ±1 y lugares 1..N para N 1..128 · red at 7de3ab4: exit 1 (no assertion line recognized: the reviewer reads the log)
Participants: author cris-v6 (unknown); reviewer cris-2 (claude-opus-5-5) approve; merged-by cris-v6 (unknown)
Events: 8
Checkpoints: 1
Sessions: 2
Last-Checkpoint: 1797653049
Task-Tip: 004dd0e91a46fef33ed61a5a316e24c9f513e2b0
Reads-Changed-Since-Claim: none
Holds: core/src/main/java/com/sigebox/core/torneo/llave.java, core/src/main/java/com/sigebox/core/torneo/ronda.java, core/src/test/java/com/sigebox/core/torneo/llavetest.java, core/src/test/resources/torneo/grafica-box-lugares.json
Held: core/src/main/java/com/sigebox/core/torneo/Llave.java, core/src/main/java/com/sigebox/core/torneo/Ronda.java, core/src/test/java/com/sigebox/core/torneo/LlaveTest.java, core/src/test/resources/torneo/grafica-box-lugares.json
Narrowed: 1797653037
Not-Narrowed: 
Progress: 2 commit(s) since the claim · last: 004dd0e9 CORE-012: nota del fixture sobre el bloque de las hojas 21 a 25 bajo la fila 70 (30 minutes ago) · 0 uncommitted tracked file(s) · at 1797654770
Progress-Head: 004dd0e9/4294967295
Progress-Changed: 1797654770
Merge-Commit: 40f42d42b14751b57c47e40b84937d187aa985d5
Reviewer: cris-2
Integration-Proof: ancestry
Smoke: full
