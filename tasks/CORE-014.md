# CORE-014
ID: CORE-014
State: INTEGRATED
Owner: cris-devin-1
Branch: feat/core-014
Worktree: /Users/cristophermmolina/Documents/Projects/box/Boxing-Manager-wt/core-014
Worklog: worklog/WL-1797656619-cris-devin-1-CORE-014-hack.13UwTh.md
Priority: P1
Paths: core/src/main/java/com/sigebox/core/torneo/Avance.java, core/src/main/java/com/sigebox/core/torneo/ResultadoCombate.java, core/src/main/java/com/sigebox/core/torneo/Metodo.java, core/src/test/java/com/sigebox/core/torneo/AvanceTest.java, core/src/test/java/com/sigebox/core/torneo/ResultadoCombateTest.java
Depends: CORE-013
Verify: `core/gradlew -p core build`
Lease-Until: 0
Updated: 1797658880
Task-Base: 00b0b57c5c4d0933f04b161216bb49f888b27ad7
Next: Integrated in main: b88a4be31bdbbe1b5d0c9666bcfc439a33853e22; claim next P0
PR: https://github.com/crisMmolina/Boxing-Manager/pull/237
Evidence: core build exit 0; cobertura 98 %; rojo registrado sobre 00b0b57 · red at 00b0b57:     org.opentest4j.AssertionFailedError at AvanceTest.java:57
Participants: author cris-devin-1 (unknown); reviewer cris-2 (claude-opus-5-5) approve; integrated-by zoe-1 (unknown)
Events: 5
Checkpoints: 1
Sessions: 3
Last-Checkpoint: 1797656789
Task-Tip: b81b1607283348c37f174a1f32cc7cf990139566
Reads-Changed-Since-Claim: none
Holds: core/src/main/java/com/sigebox/core/torneo/avance.java, core/src/main/java/com/sigebox/core/torneo/metodo.java, core/src/main/java/com/sigebox/core/torneo/resultadocombate.java, core/src/test/java/com/sigebox/core/torneo/avancetest.java, core/src/test/java/com/sigebox/core/torneo/resultadocombatetest.java
Held: core/src/main/java/com/sigebox/core/torneo/Avance.java, core/src/main/java/com/sigebox/core/torneo/ResultadoCombate.java, core/src/main/java/com/sigebox/core/torneo/Metodo.java, core/src/test/java/com/sigebox/core/torneo/AvanceTest.java, core/src/test/java/com/sigebox/core/torneo/ResultadoCombateTest.java
Narrowed: 1797657071
Not-Narrowed: 
Integration-Proof: ancestry
Merge-Commit: b88a4be31bdbbe1b5d0c9666bcfc439a33853e22
Reviewer: cris-2
