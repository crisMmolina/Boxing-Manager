# worklog/WL-1797873342-cris-terminal-10-DSK-100-hack.ayRjCT.md · DSK-100

## Live summary
- Done: causa real del 0/3: Cifra cachea el ancho de celda medido sin la fuente; SideNav carga fuentes antes; prueba por píxeles (roja sin el fix); 6 capturas regeneradas y vistas
- Decision: ThemeV7Test/ThemeToggleTest pendientes de PR #298 (OPEN)
- Why: gate de Paths
- Failing: solo ThemeV7Test.appCssImportaLasHojasV7 y ThemeToggleTest.togglingRepaintsTextAndLogo
- Commands: central/gradlew -p central --no-daemon --no-build-cache cleanTest test
- Next: editar las 2 pruebas cuando #298 esté MERGED y haya merge de origin/main

## History
- 1797873342 | CLAIMED | cris-terminal-10 | claim; next: prueba: con 3 lugares y 2 jueces conectados el chip dice «2/3 192.168.43.1:8765»; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1797874303 | CLAIMED | cris-terminal-10 | checkpoint; next: esperar allow --tests / decisión de cris; design-critic | Harness: unknown | Model: unknown
- 1797874718 | CLAIMED | cris-terminal-10 | checkpoint; next: design-critic; decisión de cris sobre las 2 pruebas | Harness: unknown | Model: unknown
- 1797874841 | CLAIMED | cris-terminal-10 | pending decision DSK-100-1797874841; option: Ampliar Paths de DSK-100 con central/src/test/java/com/sigebox/central/ui/theme/ThemeV7Test.java y central/src/test/java/com/sigebox/central/ui/theme/ThemeToggleTest.java, solo para: (1) dejar de exigir que las hojas de pantalla v7 estén vacías, conservando la comprobación de que parsean, y (2) pedir en la barra el logo SIGEBOX v7 en lugar del logo de guantes marfil; Why: La suite completa tiene 2 fallas causadas por el cambio que la tarea pide: ThemeV7Test.appCssImportaLasHojasV7 afirma que v7-shell.css nace vacía y ThemeToggleTest.togglingRepaintsTextAndLogo espera guantes marfil en la barra, que ahora es blanca con el logo SIGEBOX. Sin editarlas DSK-100 no pasa el gate del merge y bloquea DSK-101 a DSK-109. Ya existe allow --tests de cris para DSK-100 (spec 012/013). Autorizado por cris el 21/12 («autorizo»). | Harness: unknown | Model: unknown
- 1797875103 | CLAIMED | cris-terminal-10 | checkpoint; next: editar las 2 pruebas cuando #298 esté MERGED y haya merge de origin/main | Harness: unknown | Model: unknown
