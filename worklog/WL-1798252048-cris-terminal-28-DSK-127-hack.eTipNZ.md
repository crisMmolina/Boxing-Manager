# worklog/WL-1798252048-cris-terminal-28-DSK-127-hack.eTipNZ.md · DSK-127

## Live summary
- Done: V6, FuncionRepository.abierto/abrir, FuncionService.abrir, ADR 0011; Verify verde
- Decision: Tabla de una fila; sin fila, el más nuevo
- Why: Una base anterior abre igual y la versión anterior ignora la tabla
- Failing: Ninguno
- Commands: caffeinate -d central/gradlew -p central test --tests 'com.sigebox.central.service.*' --tests 'com.sigebox.central.db.*' --tests 'com.sigebox.central.ui.funcion.*'
- Next: Suite completa verde y uak done; cris acepta el ADR 0011

## History
- 1798252048 | CLAIMED | cris-terminal-28 | claim; next: Prueba: con dos eventos, el abierto se conserva al reiniciar; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1798252268 | CLAIMED | cris-terminal-28 | checkpoint; next: Suite completa verde y uak done; cris acepta el ADR 0011 | Harness: unknown | Model: unknown
