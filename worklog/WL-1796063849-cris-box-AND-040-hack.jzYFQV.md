# worklog/WL-1796063849-cris-box-AND-040-hack.jzYFQV.md · AND-040

## Live summary
- Done: Claim created; implementation pending
- Decision: Own branch and worktree
- Why: Parallel work without touching the main checkout
- Failing: No validation run yet
- Commands: `android/gradlew -p android :app:testDebugUnitTest`
- Next: prueba que reproduce: ScoreViewModel recibe RoundClosed(1, mustSubmit), RoundOpened(2), RoundClosed(2, mustSubmit) y FightEnded, con la tardía del 1 abierta; deben quedar pedidas las dos. Sospechas a revisar: el único `lateRequest` de ScoreViewModel se sobrescribe; LateScoreActivity es `singleTop` y un segundo intent caería en la instancia del round 1 (sin onNewIntent); AutoFinalCard marca `ended` al cerrar el último round y la pantalla puede irse a la tarjeta final antes del tardío del 2

## History
- 1796063849 | CLAIMED | cris-box | claim; next: prueba que reproduce: ScoreViewModel recibe RoundClosed(1, mustSubmit), RoundOpened(2), RoundClosed(2, mustSubmit) y FightEnded, con la tardía del 1 abierta; deben quedar pedidas las dos. Sospechas a revisar: el único `lateRequest` de ScoreViewModel se sobrescribe; LateScoreActivity es `singleTop` y un segundo intent caería en la instancia del round 1 (sin onNewIntent); AutoFinalCard marca `ended` al cerrar el último round y la pantalla puede irse a la tarjeta final antes del tardío del 2; lessons shown #13,#11 | Harness: unknown | Model: unknown
