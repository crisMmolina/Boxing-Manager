# CORE-012
ID: CORE-012
State: REVIEW
Owner: cris-v6
Branch: feat/core-012
Worktree: /Users/cristophermmolina/Documents/Projects/box/Boxing-Manager-wt/core-012
Worklog: worklog/WL-1797652193-cris-v6-CORE-012-hack.1L658t.md
Priority: P1
Paths: core/src/main/java/com/sigebox/core/torneo/Llave.java, core/src/main/java/com/sigebox/core/torneo/Ronda.java, core/src/test/java/com/sigebox/core/torneo/LlaveTest.java, core/src/test/resources/torneo/grafica-box-lugares.json
Depends: —
Verify: `core/gradlew -p core build`
Lease-Until: 1797739437
Updated: 1797653037
Task-Base: 7de3ab49de9afd7c37331df80c7ce1ba3b2efaca
Next: Another agent reviews https://github.com/crisMmolina/Boxing-Manager/pull/233; run .uak/bin/smoke
PR: https://github.com/crisMmolina/Boxing-Manager/pull/233
Evidence: core/gradlew -p core build exit 0 (GRADLE_OPTS=-Dorg.gradle.daemon=false); smoke exit 0. Rojo real con stubs: core/gradlew -p core test --no-daemon --tests LlaveTest, 30 de 31 fallan por aserción (la que pasa, conMasDeUnoNoHayCampeon, ya devolvía vacío); el RED_OK de uak red fue falso (Gradle no arrancó). Decisión 14/22 registrada (reversible, pendiente de cris). Criterios: tamaño y descansos; fixture 26 hojas (24 coinciden, 14 y 22 documentadas); N=1 campeón; N=2 final; nombres de ronda; mitades ±1 y lugares 1..N para N 1..128 · red at 7de3ab4: exit 1 (no assertion line recognized: the reviewer reads the log)
Participants: author cris-v6 (unknown)
Events: 3
Checkpoints: 0
Sessions: 1
Last-Checkpoint: 0
Task-Tip: 004dd0e91a46fef33ed61a5a316e24c9f513e2b0
Reads-Changed-Since-Claim: none
Holds: core/src/main/java/com/sigebox/core/torneo/llave.java, core/src/main/java/com/sigebox/core/torneo/ronda.java, core/src/test/java/com/sigebox/core/torneo/llavetest.java, core/src/test/resources/torneo/grafica-box-lugares.json
Held: core/src/main/java/com/sigebox/core/torneo/Llave.java, core/src/main/java/com/sigebox/core/torneo/Ronda.java, core/src/test/java/com/sigebox/core/torneo/LlaveTest.java, core/src/test/resources/torneo/grafica-box-lugares.json
Narrowed: 1797653037
Not-Narrowed: 
