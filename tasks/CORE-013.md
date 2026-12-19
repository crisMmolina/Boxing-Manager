# CORE-013
ID: CORE-013
State: INTEGRATED
Owner: cris-devin-1
Branch: feat/core-013
Worktree: /Users/cristophermmolina/Documents/Projects/box/Boxing-Manager-wt/core-013
Worklog: worklog/WL-1797655065-cris-devin-1-CORE-013-hack.gz6JR6.md
Priority: P1
Paths: core/src/main/java/com/sigebox/core/torneo/Sorteo.java, core/src/main/java/com/sigebox/core/torneo/Acomodo.java, core/src/test/java/com/sigebox/core/torneo/SorteoTest.java
Depends: CORE-012
Verify: `core/gradlew -p core build`
Lease-Until: 0
Updated: 1797656607
Task-Base: 40f42d42b14751b57c47e40b84937d187aa985d5
Next: Integrated in main: 00b0b57c5c4d0933f04b161216bb49f888b27ad7
PR: https://github.com/crisMmolina/Boxing-Manager/pull/235
Evidence: core build exit 0; cobertura Sorteo 100 %; smoke exit 0; rojo en SorteoTest.java:150 · red at 40f42d4:     org.opentest4j.AssertionFailedError at SorteoTest.java:150
Participants: author cris-devin-1 (unknown); reviewer cris-2 (claude-opus-5-5) approve; merged-by cris-devin-1 (unknown)
Events: 6
Checkpoints: 1
Sessions: 2
Last-Checkpoint: 1797655122
Task-Tip: 6ad105cd7c844676f398a7c77b2a54d6857e98c6
Reads-Changed-Since-Claim: none
Holds: core/src/main/java/com/sigebox/core/torneo/acomodo.java, core/src/main/java/com/sigebox/core/torneo/sorteo.java, core/src/test/java/com/sigebox/core/torneo/sorteotest.java
Held: core/src/main/java/com/sigebox/core/torneo/Sorteo.java, core/src/main/java/com/sigebox/core/torneo/Acomodo.java, core/src/test/java/com/sigebox/core/torneo/SorteoTest.java
Narrowed: 1797655877
Not-Narrowed: 
Progress: 1 commit(s) since the claim · last: 6ad105cd CORE-013: sorteo reproducible con semilla (SplittableRandom + Fisher–Yates) e intercambio de lugares (21 minu · 0 uncommitted tracked file(s) · at 1797656373
Progress-Head: 6ad105cd/4294967295
Progress-Changed: 1797656373
Merge-Commit: 00b0b57c5c4d0933f04b161216bb49f888b27ad7
Reviewer: cris-2
Integration-Proof: ancestry
Smoke: full
