# worklog/WL-1797958929-cris-terminal-24-DSK-115-hack.EfkS4V.md · DSK-115

## Live summary
- Done: Claim created; implementation pending
- Decision: Own branch and worktree
- Why: Parallel work without touching the main checkout
- Failing: No validation run yet
- Commands: `central/gradlew -p central test --tests 'com.sigebox.central.ui.theme.*' --tests 'com.sigebox.central.ui.torneo.*' --tests 'com.sigebox.central.ui.funcion.*'`
- Next: prueba: `ModalTest` cuenta las ventanas abiertas (`Window.getWindows()`) antes y después de abrir; para no cambiar a quien llama, `Modal` puede esperar la respuesta con un bucle de eventos anidado (`Platform.enterNestedEventLoop`)

## History
- 1797958929 | CLAIMED | cris-terminal-24 | claim; next: prueba: `ModalTest` cuenta las ventanas abiertas (`Window.getWindows()`) antes y después de abrir; para no cambiar a quien llama, `Modal` puede esperar la respuesta con un bucle de eventos anidado (`Platform.enterNestedEventLoop`); lessons shown #25,#23,#20,#19,#13 | Harness: unknown | Model: unknown
