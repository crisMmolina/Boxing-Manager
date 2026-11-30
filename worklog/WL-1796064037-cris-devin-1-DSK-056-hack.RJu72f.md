# worklog/WL-1796064037-cris-devin-1-DSK-056-hack.RJu72f.md · DSK-056

## Live summary
- Done: 4 criterios en verde con RoundShortcutsTest (10 pruebas); commit local
- Decision: Cerrar round = Ctrl+Mayús+Enter; Ctrl+Enter abre round, lleva al tablero o pulsa Cerrar pelea; ventana de 1 s compartida que cada pulsación reinicia; atajo en el tooltip
- Why: RoundsScreenTest fija el texto del botón, por eso tooltip; reiniciar la ventana evita que la tecla mantenida actúe de nuevo
- Failing: ninguno
- Commands: central/gradlew -p central test --tests 'com.sigebox.central.ui.rounds.*' ; central/gradlew -p central test
- Next: push + PR + done (lo hace el líder)

## History
- 1796064037 | CLAIMED | cris-devin-1 | claim; next: prueba: Ctrl+Enter dos veces con el round 2 abierto y todas las tarjetas → el round 2 sigue abierto; lessons shown #16,#15,#13,#11 | Harness: unknown | Model: unknown
- 1796064499 | CLAIMED | cris-devin-1 | checkpoint; next: push + PR + done (lo hace el líder) | Harness: unknown | Model: unknown
