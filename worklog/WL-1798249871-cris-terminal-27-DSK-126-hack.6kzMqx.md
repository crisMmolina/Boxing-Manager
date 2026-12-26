# worklog/WL-1798249871-cris-terminal-27-DSK-126-hack.6kzMqx.md · DSK-126

## Live summary
- Done: Resultado se queda con el ganador al cerrar y terminar; sin Stage nuevo; suite central con 1 fallo esperado
- Decision: UltimaCerrada vive en App y vale solo en su evento
- Why: findActive excluye CERRADA: sin eso el paso saltaba a la siguiente pelea sin ganador
- Failing: ResultStepScreenTest.peleaCerradaMuestraVerResultadoQueAbreLaVentana:234 exige el boton Ver resultado; falta allow --tests
- Commands: caffeinate -d central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*'
- Next: Con el allow: cambiar esa prueba, Verify, design-critic y uak done

## History
- 1798249871 | CLAIMED | cris-terminal-27 | claim; next: CierreEnPantallaTest: cerrar una pelea en ResultStepScreen y contar Window.getWindows(); lessons shown #24,#23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1798250378 | CLAIMED | cris-terminal-27 | checkpoint; next: Con el allow: cambiar esa prueba, Verify, design-critic y uak done | Harness: unknown | Model: unknown
