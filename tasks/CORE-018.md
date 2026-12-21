# CORE-018
ID: CORE-018
State: INTEGRATED
Owner: vigia-2
Branch: feat/core-018
Worktree: /Users/alexis/Documents/Proyectos/box/Boxing-Manager-wt/core-018
Worklog: worklog/WL-1797843014-vigia-2-CORE-018-hack.jykfGQ.md
Priority: P2
Paths: core/schemas/join_approved.schema.json, core/schemas/state.schema.json, core/schemas/next_fight.schema.json, core/src/main/java/com/sigebox/core/protocol/JoinApproved.java, core/src/main/java/com/sigebox/core/protocol/State.java, core/src/main/java/com/sigebox/core/protocol/NextFight.java, demo_data/mensajes/JOIN_APPROVED.json, demo_data/mensajes/STATE.json, demo_data/mensajes/NEXT_FIGHT.json, core/src/test/java/com/sigebox/core/protocol/ClubOpcionalTest.java
Depends: CORE-017
Verify: `core/gradlew -p core build`
Lease-Until: 0
Updated: 1797845602
Task-Base: 48991b1f37e452a2e21cf1f367b7e3adaff5ae08
Next: Integrated in main: 93c6644d5b61447bfb8e781614e6715c3edfcbe1
PR: https://github.com/crisMmolina/Boxing-Manager/pull/267
Evidence: core/gradlew -p core build exit 0 (473 tests, 0 fallas; ClubOpcionalTest 5/5); central compileTestJava OK; criterios: club opcional 1-60 en 3 schemas y records, constructores previos conservados, mensaje sin club igual · red at 48991b1:     org.opentest4j.AssertionFailedError at ClubOpcionalTest.java:149
Participants: author vigia-2 (unknown); reviewer cris-2 (claude-sonnet-5-5) approve; merged-by cris-devin-1 (unknown)
Events: 4
Checkpoints: 0
Sessions: 3
Last-Checkpoint: 0
Task-Tip: 14b74778bb2cd224bd8a93fb0fff896070c45b2a
Reads-Changed-Since-Claim: none
Holds: core/schemas/join_approved.schema.json, core/schemas/next_fight.schema.json, core/schemas/state.schema.json, core/src/main/java/com/sigebox/core/protocol/joinapproved.java, core/src/main/java/com/sigebox/core/protocol/nextfight.java, core/src/main/java/com/sigebox/core/protocol/state.java, core/src/test/java/com/sigebox/core/protocol/clubopcionaltest.java
Held: core/schemas/join_approved.schema.json, core/schemas/state.schema.json, core/schemas/next_fight.schema.json, core/src/main/java/com/sigebox/core/protocol/JoinApproved.java, core/src/main/java/com/sigebox/core/protocol/State.java, core/src/main/java/com/sigebox/core/protocol/NextFight.java, demo_data/mensajes/JOIN_APPROVED.json, demo_data/mensajes/STATE.json, demo_data/mensajes/NEXT_FIGHT.json, core/src/test/java/com/sigebox/core/protocol/ClubOpcionalTest.java
Narrowed: 1797843141
Not-Narrowed: 
Merge-Commit: 93c6644d5b61447bfb8e781614e6715c3edfcbe1
Reviewer: cris-2
Integration-Proof: ancestry
Smoke: full
Merged-By: cris-devin-1
