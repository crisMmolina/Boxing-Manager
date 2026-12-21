# worklog/WL-1797883186-cris-terminal-12-DSK-101-hack.uELU0c.md · DSK-101

## Live summary
- Done: Claim created; implementation pending
- Decision: Own branch and worktree
- Why: Parallel work without touching the main checkout
- Failing: No validation run yet
- Commands: `central/gradlew -p central test --tests 'com.sigebox.central.ui.inicio.*'`
- Next: prueba: un evento de 12 peleas con 7 cerradas y la 8 abierta muestra «12», «7» y «8»

## History
- 1797883186 | CLAIMED | cris-terminal-12 | claim; next: prueba: un evento de 12 peleas con 7 cerradas y la 8 abierta muestra «12», «7» y «8»; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1797884337 | CLAIMED | cris-terminal-12 | pending decision DSK-101-1797884337; option: Ampliar Paths de DSK-101 con central/src/test/java/com/sigebox/central/ui/inicio/InicioTest.java y central/src/test/java/com/sigebox/central/ui/ScreensTourTest.java, solo para tres cambios: (1) InicioTest.screenShowsTheEventsAndNuevoEventoAsThePrimaryAction línea 139: «Eventos» -> «EVENTOS»; (2) ScreensTourTest.noUppercaseCodeIsVisible: añadir EVENTOS y ANTERIORES al set allowed; (3) ScreensTourTest.everyScreenSaysWhatComesNext: aceptar también la clase inicio-subtitulo en Inicio; Why: El título y subtítulo v7 de Inicio contradicen esas tres aserciones (título en mayúsculas, subtítulo «Abre un evento o crea uno nuevo.» en lugar de «Qué sigue»). Sin editarlas el Verify y la suite completa fallan. Ya existe allow --tests de cris para DSK-101 (spec 012/013). Autorizado por cris el 21/12 («autorizo»). | Harness: unknown | Model: unknown
