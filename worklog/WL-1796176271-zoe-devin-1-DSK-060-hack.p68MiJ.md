# worklog/WL-1796176271-zoe-devin-1-DSK-060-hack.p68MiJ.md · DSK-060

## Live summary
- Done: Plan fijado; aun sin codigo. reports/ no esta en el repo: se trabaja con los criterios y DESIGN 7.3
- Decision: Bento 2x2 cuando hay descuentos: izquierda estado (round, Jueces), derecha acciones (Acciones; Descuentos con -1 roja, -1 azul y su lista), columna 280/300/320. Jueces en ui/theme/Tiles (columnas iguales de 240 px que bajan de linea); filas compactas judge-row solo si las tarjetas no caben en el alto visible (ui/theme/Viewport lee el ScrollPane que contiene la pantalla). Sin barra superpuesta: nada puede tapar el foco. Franja de 4 px como grafico del boton, no como borde, para no perder el anillo de foco
- Why: Los CSS y App.java estan fuera de Paths; DescuentosPanelTest exige que panel.node() traiga botones, estado y lista, asi que el panel se mueve entero
- Failing: ninguna
- Commands: central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*' --tests 'com.sigebox.central.ui.theme.*'
- Next: Escribir EnVivoCabeTest (escena como App.show con SideNav a 1280x720 y 1280x680) y TilesTest, stubs Tiles y Viewport, uak red DSK-060; luego implementar en RoundsScreen y DescuentosPanel, DESIGN 7 y capturas a 1280x720

## History
- 1796176271 | CLAIMED | zoe-devin-1 | claim; next: prueba: escena de En vivo a 1280 × 720 → los botones de acción quedan dentro del viewport; lessons shown #20,#19,#17,#16,#13,#11 | Harness: other | Model: unknown
- 1796179856 | CLAIMED | zoe-devin-1 | checkpoint; next: Escribir EnVivoCabeTest (escena como App.show con SideNav a 1280x720 y 1280x680) y TilesTest, stubs Tiles y Viewport, uak red DSK-060; luego implementar en RoundsScreen y DescuentosPanel, DESIGN 7 y capturas a 1280x720 | Harness: other | Model: unknown
