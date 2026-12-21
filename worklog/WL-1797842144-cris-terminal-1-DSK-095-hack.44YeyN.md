# worklog/WL-1797842144-cris-terminal-1-DSK-095-hack.44YeyN.md · DSK-095

## Live summary
- Done: LogQuery del evento abierto (event_log+funcion_log por hora, número de PeleasDelEvento, filtro de división), LogScreen con 3 filtros, capturas
- Decision: sin evento abierto se ve toda la bitácora; LogQuery(db) usa el evento más reciente y arma PeleasDelEvento por sí mismo (App no cambia)
- Why: App.java y otras pruebas no están en Paths
- Failing: LiveRefreshTest:345 espera '0 eventos' pero FUNCION_CREADA ahora cuenta (fuera de Paths)
- Commands: central/gradlew -p central --no-daemon cleanTest test --tests 'com.sigebox.central.ui.log.*'
- Next: design-critic y uak done

## History
- 1797842144 | CLAIMED | cris-terminal-1 | claim; next: prueba: tras sortear y bloquear una llave, la Bitácora del evento muestra «Sorteo» y «Sorteo bloqueado»; lessons shown #20,#19,#13,#12 | Harness: unknown | Model: unknown
- 1797843131 | CLAIMED | cris-terminal-1 | checkpoint; next: design-critic y uak done | Harness: unknown | Model: unknown
