# worklog/WL-1796063849-cris-box-AND-040-hack.jzYFQV.md · AND-040

## Live summary
- Done: android/gradlew -p android :app:assembleDebug :app:testDebugUnitTest OK exit=0; LateQueueTest y LateFlowActivityTest verdes; emulador contra central real: round 1 y 2 TARDIA y luego SUBMIT_FINAL_CARD · red at 5858d8a:     java.lang.AssertionError · red at 5858d8a:     java.lang.AssertionError
- Decision: Own branch and worktree
- Why: Parallel work without touching the main checkout
- Failing: No validation run yet
- Commands: `android/gradlew -p android :app:testDebugUnitTest`
- Next: Integrated in main: 932713d5f6fa13d17dff51f3a680ca871ad833e1

## History
- 1796063849 | CLAIMED | cris-box | claim; next: prueba que reproduce: ScoreViewModel recibe RoundClosed(1, mustSubmit), RoundOpened(2), RoundClosed(2, mustSubmit) y FightEnded, con la tardía del 1 abierta; deben quedar pedidas las dos. Sospechas a revisar: el único `lateRequest` de ScoreViewModel se sobrescribe; LateScoreActivity es `singleTop` y un segundo intent caería en la instancia del round 1 (sin onNewIntent); AutoFinalCard marca `ended` al cerrar el último round y la pantalla puede irse a la tarjeta final antes del tardío del 2; lessons shown #13,#11 | Harness: unknown | Model: unknown
- 1796066028 | REVIEW | cris-box | done; PR https://github.com/crisMmolina/Boxing-Manager/pull/174; evidence: android/gradlew -p android :app:assembleDebug :app:testDebugUnitTest OK exit=0; LateQueueTest y LateFlowActivityTest verdes; emulador contra central real: round 1 y 2 TARDIA y luego SUBMIT_FINAL_CARD · red at 5858d8a:     java.lang.AssertionError · red at 5858d8a:     java.lang.AssertionError; reviewer: - | Harness: unknown | Model: unknown
- 1796066323 | REVIEW | cris-2 | review; approve; SHA 754fc8b9b12b8dfa45dd2f9dd0d388c504754919; reviewer cris-2 | Harness: claude-code | Model: unknown
- 1796066461 | INTEGRATED | cris-box | merge; smoke and Verify PASS (smoke: full); commit 932713d5f6fa13d17dff51f3a680ca871ad833e1; reviewer cris-2 | Harness: claude-code | Model: unknown
