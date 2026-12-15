# CORE-009
ID: CORE-009
State: INTEGRATED
Owner: cris-box
Branch: feat/core-009
Worktree: /Users/cristophermmolina/Documents/Projects/box/Boxing-Manager-wt/core-009
Worklog: worklog/WL-1797302821-cris-box-CORE-009-hack.84bcTC.md
Priority: P1
Paths: core/src/main/java/com/sigebox/core/protocol/, core/schemas/, demo_data/mensajes/, core/src/test/java/com/sigebox/core/protocol/
Depends: None
Verify: `core/gradlew -p core build`
Lease-Until: 0
Updated: 1797304797
Task-Base: f239881716f70422a1eba9ccf6bcbb5a502a1788
Next: Integrated in main: d8973ff390142d6835cde99b6d640b4b98d01c74
PR: https://github.com/crisMmolina/Boxing-Manager/pull/212
Evidence: core/gradlew -p core build OK (JaCoCo); TiebreakMessagesTest 8/8 y ProtocolSchemaTest 104/104; android :app:testDebugUnitTest OK 45s y central build OK 171s con el core nuevo; rojo previo 4/8 en f239881 · red at f239881:     org.opentest4j.AssertionFailedError at TiebreakMessagesTest.java:84
Participants: author cris-box (unknown); reviewer cris-2 (unknown) approve; merged-by cris-box (unknown)
Events: 4
Checkpoints: 0
Sessions: 3
Last-Checkpoint: 0
Task-Tip: 4518a82662f5185651ff005c191fe46d14de22e3
Reads-Changed-Since-Claim: none
Holds: core/schemas/readme.md, core/schemas/state.schema.json, core/schemas/submit_tiebreak.schema.json, core/schemas/tiebreak_request.schema.json, core/src/main/java/com/sigebox/core/protocol/deviceproof.java, core/src/main/java/com/sigebox/core/protocol/message.java, core/src/main/java/com/sigebox/core/protocol/messagetype.java, core/src/main/java/com/sigebox/core/protocol/state.java, core/src/main/java/com/sigebox/core/protocol/submittiebreak.java, core/src/main/java/com/sigebox/core/protocol/tiebreakrequest.java, core/src/test/java/com/sigebox/core/protocol/protocolschematest.java, core/src/test/java/com/sigebox/core/protocol/tiebreakmessagestest.java, demo_data/mensajes/state.json, demo_data/mensajes/submit_tiebreak.json, demo_data/mensajes/tiebreak_request.json
Held: core/src/main/java/com/sigebox/core/protocol/, core/schemas/, demo_data/mensajes/, core/src/test/java/com/sigebox/core/protocol/
Narrowed: 1797303225
Not-Narrowed: 
Merge-Commit: d8973ff390142d6835cde99b6d640b4b98d01c74
Reviewer: cris-2
Integration-Proof: ancestry
Smoke: full
