# worklog/WL-1797957210-cris-terminal-23-QA-015-hack.uKMJ5P.md · QA-015

## Live summary
- Done: juez p8 monta la tarjeta de la siguiente pelea (NextFight de prueba); recorrido.md corregido según el FIX del coordinador (fuentes y color del club verificados en código; severidades revisadas; recuento 0 P1 firmes, 1 discutible, 39 P2)
- Decision: Aprobar oscuro y fondo de la app pasan a P2 (fondo: P2 alta); En vivo 1100x700 queda P1 discutible
- Why: Revisión del crítico de la coordinación sobre fidelidad y severidad
- Failing: ninguno en la corrida final; PIL no disponible (contraste del Aprobar sale de la revisión de coordinación, no medido aquí)
- Commands: central/gradlew -p central test --tests com.sigebox.central.ui.V7Recorrido (con y sin variable: exit 0; sin variable 1 saltada, 0 fallos); android/gradlew -p android :app:testDebugUnitTest --tests com.sigebox.juez.shots.V7Recorrido (con variable: 2 tests, 0 saltados, 0 fallos; sin variable: 1 saltada, 0 fallos)
- Next: Coordinación: decidir el P1 discutible (En vivo 1100x700) y los 39 P2; cobertura pendiente: juez p1 aceptado, juez p2 con datos, juez p4 historial

## History
- 1797957210 | CLAIMED | cris-terminal-23 | claim; next: prueba: `V7Recorrido` sin `SIGEBOX_SCREENSHOTS` se salta sin fallar; lessons shown #23,#20,#13 | Harness: unknown | Model: unknown
- 1797958153 | CLAIMED | cris-terminal-23 | checkpoint; next: cris o zoe: aceptar o abrir tarea para cada PENDIENTE de recorrido.md; montar los casos no montados (requiere JudgeSimRig fuera de Paths) | Harness: unknown | Model: unknown
- 1797958998 | CLAIMED | cris-terminal-23 | pending decision QA-015-1797958998; option: Las referencias v7 guían el UI, no el UX: las diferencias de estructura o flujo (barra de navegación, secciones nuevas, «Qué sigue», acciones o columnas de funciones nuevas) se anotan como decididas; solo las de aspecto (colores, tipografía, contraste, componentes) quedan pendientes; Why: Dicho por cris en el chat el 22/12: «no deben ser exactamente iguales, porque ahora existen nuevas funcionalidades que son las correctas… las pantallas guía solo son una guía del UI más que del UX» | Harness: unknown | Model: unknown
- 1797959521 | CLAIMED | cris-terminal-23 | checkpoint; next: Coordinación: decidir P1 (fondo central, Aprobar oscuro, En vivo 1100x700) y P2 (22); cobertura: juez p2 con datos, p8 siguiente pelea, central p5 tras cerrar | Harness: unknown | Model: unknown
- 1797959960 | CLAIMED | cris-terminal-23 | checkpoint; next: Coordinación: decidir el P1 discutible (En vivo 1100x700) y los 39 P2; cobertura pendiente: juez p1 aceptado, juez p2 con datos, juez p4 historial | Harness: unknown | Model: unknown
