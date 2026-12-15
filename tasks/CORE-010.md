# CORE-010
ID: CORE-010
State: INTEGRATED
Owner: cris-box
Branch: feat/core-010
Worktree: /Users/cristophermmolina/Documents/Projects/box/Boxing-Manager-wt/core-010
Worklog: worklog/WL-1797303274-cris-box-CORE-010-hack.McCtxb.md
Priority: P1
Paths: core/src/main/java/com/sigebox/core/scoring/, core/src/main/java/com/sigebox/core/model/, core/src/test/java/com/sigebox/core/scoring/
Depends: CORE-009
Verify: `core/gradlew -p core build`
Lease-Until: 0
Updated: 1797305576
Task-Base: d8973ff390142d6835cde99b6d640b4b98d01c74
Next: Integrated in main: d617f63b8694c39915c1e4228456f1a461c8e7d7
PR: https://github.com/crisMmolina/Boxing-Manager/pull/213
Evidence: core/gradlew -p core build OK con main (CORE-009 integrado); DesempateTest 13/13; rojo previo 9/13 en 4518a82 · red at 4518a82:     org.opentest4j.AssertionFailedError at DesempateTest.java:86
Ahead-On: CORE-009
Ahead-Commit: 4518a82662f5185651ff005c191fe46d14de22e3
Ahead-Since: 1797303274
Ahead-Redos: 0
Participants: author cris-box (unknown); reviewer cris-2 (unknown) approve; merged-by cris-box (unknown)
Events: 7
Checkpoints: 1
Sessions: 3
Last-Checkpoint: 1797303439
Ahead-Take: 
Ahead-Result: paid: CORE-009 integrated in d8973ff, handed in at epoch 1797304814; 0 redo(s) since the start at epoch 1797303274
Task-Tip: f1408b833163d446370a93504a2f9d77668d8f18
Reads-Changed-Since-Claim: none
Holds: core/src/main/java/com/sigebox/core/model/elecciondesempate.java, core/src/main/java/com/sigebox/core/scoring/desempate.java, core/src/test/java/com/sigebox/core/scoring/desempatetest.java
Held: core/src/main/java/com/sigebox/core/scoring/, core/src/main/java/com/sigebox/core/model/, core/src/test/java/com/sigebox/core/scoring/
Narrowed: 1797304814
Not-Narrowed: 
Merge-Commit: d617f63b8694c39915c1e4228456f1a461c8e7d7
Reviewer: cris-2
Integration-Proof: ancestry
Smoke: full
