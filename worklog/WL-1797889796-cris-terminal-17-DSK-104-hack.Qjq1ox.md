# worklog/WL-1797889796-cris-terminal-17-DSK-104-hack.Qjq1ox.md · DSK-104

## Live summary
- Done: Claim created; implementation pending
- Decision: Own branch and worktree
- Why: Parallel work without touching the main checkout
- Failing: No validation run yet
- Commands: `central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*'`
- Next: prueba: con el juez 2 calificando el round 2, su celda muestra el ícono «Calificando»

## History
- 1797889796 | CLAIMED | cris-terminal-17 | claim; next: prueba: con el juez 2 calificando el round 2, su celda muestra el ícono «Calificando»; lessons shown #23,#20,#19,#17,#13 | Harness: unknown | Model: unknown
- 1797890913 | CLAIMED | cris-terminal-17 | pending decision DSK-104-1797890913; option: Ampliar Paths de DSK-104 con central/src/test/java/com/sigebox/central/ui/rounds/EnVivoCabeTest.java, solo para las dos pruebas que tomaban el último «Anular» (en v7 es el de la tarjeta Azul, siempre a la vista); Why: Autorizado por cris en el chat («autorizo»): solo archivos de prueba que el diseño v7 contradice | Harness: unknown | Model: unknown
- 1797892073 | CLAIMED | cris-terminal-17 | pending decision DSK-104-1797892073; option: Ampliar Paths de DSK-104 con central/src/main/java/com/sigebox/central/service/RoundService.java (solo exponer en lectura los nombres de las esquinas); App.java se agrega cuando DSK-103 se integre; Why: Autorizado por cris en el chat («autorizo»): el criterio pide los nombres en las tarjetas de esquina | Harness: unknown | Model: unknown
- 1797893433 | CLAIMED | cris-terminal-17 | pending decision DSK-104-1797893433; option: Ampliar Paths de DSK-104 con central/src/test/java/com/sigebox/central/ui/LiveRefreshTest.java, solo para enVivoShowsARoundOpenedElsewhere («Por abrir»/«Round abierto» van en mayúsculas en v7); Why: Autorizado por cris en el chat («autorizo»): solo archivos de prueba que el diseño v7 contradice; DSK-105 ya se integró y liberó el archivo | Harness: unknown | Model: unknown
- 1797895154 | CLAIMED | cris-terminal-17 | pending decision DSK-104-1797895154; option: Ampliar Paths de DSK-104 con central/src/main/java/com/sigebox/central/App.java, solo para pasar el número de pelea al encabezado de En vivo; Why: Autorizado por cris en el chat («autorizo»): App.java primero en DSK-103 y después en DSK-104; DSK-103 ya se integró | Harness: unknown | Model: unknown
- 1797895895 | CLAIMED | cris-terminal-17 | pending decision DSK-104-1797895895; option: Ampliar Paths de DSK-104 con central/src/test/java/com/sigebox/central/ui/ConsistencyTest.java, solo para admitir el título v7 «PELEA EN CURSO» en la sección En vivo; Why: Autorizado por cris en el chat («autorizo»): solo archivos de prueba que el diseño v7 contradice; el criterio de DSK-104 pide ese título y allow --tests de cris está registrado | Harness: unknown | Model: unknown
