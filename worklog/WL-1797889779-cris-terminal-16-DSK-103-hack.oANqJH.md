# worklog/WL-1797889779-cris-terminal-16-DSK-103-hack.oANqJH.md · DSK-103

## Live summary
- Done: Claim created; implementation pending
- Decision: Own branch and worktree
- Why: Parallel work without touching the main checkout
- Failing: No validation run yet
- Commands: `central/gradlew -p central test --tests 'com.sigebox.central.ui.setup.*' --tests 'com.sigebox.central.server.*'`
- Next: prueba: un lugar visto hace 2 s muestra «Visto hace 2 s» con un reloj falso

## History
- 1797889779 | CLAIMED | cris-terminal-16 | claim; next: prueba: un lugar visto hace 2 s muestra «Visto hace 2 s» con un reloj falso; lessons shown #23,#21,#20,#19,#16,#13 | Harness: unknown | Model: unknown
- 1797890917 | CLAIMED | cris-terminal-16 | pending decision DSK-103-1797890917; option: Ampliar Paths de DSK-103 con las pruebas de central/src/test/java/com/sigebox/central/ui/setup/ SetupScreenTest.java, SetupPresenciaTest.java y SetupVueltaTest.java, solo para las aserciones que el diseño v7 contradice; Why: Autorizado por cris en el chat («autorizo»): solo archivos de prueba que el diseño v7 contradice | Harness: unknown | Model: unknown
- 1797892066 | CLAIMED | cris-terminal-16 | pending decision DSK-103-1797892066; option: Ampliar Paths de DSK-103 con central/src/main/java/com/sigebox/central/App.java, solo para pasar el número de pelea al encabezado de Jueces; Why: Autorizado por cris en el chat («autorizo»): archivo de código, pedido aparte de las pruebas | Harness: unknown | Model: unknown
- 1797892069 | CLAIMED | cris-terminal-16 | pending decision DSK-103-1797892069; option: La tarjeta del juez conectado va sin «Nuevo código», aunque el criterio y la referencia p.3 lo muestran; Why: Decisión de cris en el chat («autorizo»): un código nuevo para un juez conectado permitiría que otro teléfono ocupara su lugar (spoofing); hoy solo sirve con el juez desconectado | Harness: unknown | Model: unknown
