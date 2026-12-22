# worklog/WL-1797957489-cris-v6b-DSK-114-hack.3CtTMe.md · DSK-114

## Live summary
- Done: Claim created; implementation pending
- Decision: Own branch and worktree
- Why: Parallel work without touching the main checkout
- Failing: No validation run yet
- Commands: `central/gradlew -p central test --tests 'com.sigebox.central.ui.torneo.*'`
- Next: prueba: `SorteoUnoPorUnoTest` con una llave de 8 que avanza el `Timeline` a mitad de la segunda pelea; `duraCuatroSegundosOMenosParaCualquierN` de `SorteoAnimacionTest` contradice el pedido y necesita `allow --tests` de cris

## History
- 1797957489 | CLAIMED | cris-v6b | claim; next: prueba: `SorteoUnoPorUnoTest` con una llave de 8 que avanza el `Timeline` a mitad de la segunda pelea; `duraCuatroSegundosOMenosParaCualquierN` de `SorteoAnimacionTest` contradice el pedido y necesita `allow --tests` de cris; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
