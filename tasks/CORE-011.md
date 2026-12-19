# CORE-011
ID: CORE-011
State: INTEGRATED
Owner: cris-devin-1
Branch: feat/core-011
Worktree: /Users/cristophermmolina/Documents/Projects/box/Boxing-Manager-wt/core-011
Worklog: worklog/WL-1797652190-cris-devin-1-CORE-011-hack.73GtBc.md
Priority: P1
Paths: core/src/main/java/com/sigebox/core/torneo/Concentrado.java, core/src/main/java/com/sigebox/core/torneo/FilaConcentrado.java, core/src/main/java/com/sigebox/core/torneo/ClaveDivision.java, core/src/main/java/com/sigebox/core/torneo/Observacion.java, core/src/main/java/com/sigebox/core/torneo/package-info.java, core/src/test/java/com/sigebox/core/torneo/ConcentradoTest.java
Depends: —
Verify: `core/gradlew -p core build`
Lease-Until: 0
Updated: 1797653700
Task-Base: 7de3ab49de9afd7c37331df80c7ce1ba3b2efaca
Next: Integrated in main: c9e6f0514ed11fc0ef33ed35983021489cdb55b5
PR: https://github.com/crisMmolina/Boxing-Manager/pull/230
Evidence: core/gradlew -p core build exit 0; cobertura torneo 98,8 %; smoke exit 0; rojo en ConcentradoTest.java:170 · red at 7de3ab4:     org.opentest4j.AssertionFailedError at ConcentradoTest.java:170
Participants: author cris-devin-1 (unknown); reviewer cris-v6 (claude-opus-5-5) approve; merged-by cris-devin-1 (unknown)
Events: 6
Checkpoints: 1
Sessions: 2
Last-Checkpoint: 1797652304
Task-Tip: faa965c83af71544f9e2d1484ca63919a8e09ed7
Reads-Changed-Since-Claim: none
Holds: core/src/main/java/com/sigebox/core/torneo/clavedivision.java, core/src/main/java/com/sigebox/core/torneo/concentrado.java, core/src/main/java/com/sigebox/core/torneo/filaconcentrado.java, core/src/main/java/com/sigebox/core/torneo/observacion.java, core/src/main/java/com/sigebox/core/torneo/package-info.java, core/src/test/java/com/sigebox/core/torneo/concentradotest.java
Held: core/src/main/java/com/sigebox/core/torneo/Concentrado.java, core/src/main/java/com/sigebox/core/torneo/FilaConcentrado.java, core/src/main/java/com/sigebox/core/torneo/ClaveDivision.java, core/src/main/java/com/sigebox/core/torneo/Observacion.java, core/src/main/java/com/sigebox/core/torneo/package-info.java, core/src/test/java/com/sigebox/core/torneo/ConcentradoTest.java
Narrowed: 1797652542
Not-Narrowed: 
Progress: 1 commit(s) since the claim · last: faa965c8 CORE-011: el concentrado se normaliza, se revisa y se agrupa en divisiones ordenadas (19 minutes ago) · 0 uncommitted tracked file(s) · at 1797653465
Progress-Head: faa965c8/4294967295
Progress-Changed: 1797653465
Merge-Commit: c9e6f0514ed11fc0ef33ed35983021489cdb55b5
Reviewer: cris-v6
Integration-Proof: ancestry
Smoke: full
