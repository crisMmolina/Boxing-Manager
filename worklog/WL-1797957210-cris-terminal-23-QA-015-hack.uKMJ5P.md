# worklog/WL-1797957210-cris-terminal-23-QA-015-hack.uKMJ5P.md · QA-015

## Live summary
- Done: recorrido.md con dueño para cada diferencia pendiente (AND-055 12, DSK-120 16, DSK-121 8, DSK-122 5); decisiones de la guía §10.4 y §10.6 marcadas; 0 pendientes sin dueño
- Decision: Reparto por la PR de plan #321 aprobada por cris; 'Qué sigue' y franjas sin cambio de decisión
- Why: Instrucción de cris al cerrar QA-015: cada PENDIENTE con su tarea
- Failing: ninguno; solo se editó el documento, sin recapturar ni tocar código
- Commands: git diff --stat (solo docs/specs/013-rediseno-v7/recorrido.md); grep de marcadores PENDIENTE: 0 sin dueño
- Next: Coordinación: aprobación de DSK-120, DSK-121, DSK-122 y AND-055; decidir la nota de 2 divisiones contra 3 con cris

## History
- 1797957210 | CLAIMED | cris-terminal-23 | claim; next: prueba: `V7Recorrido` sin `SIGEBOX_SCREENSHOTS` se salta sin fallar; lessons shown #23,#20,#13 | Harness: unknown | Model: unknown
- 1797958153 | CLAIMED | cris-terminal-23 | checkpoint; next: cris o zoe: aceptar o abrir tarea para cada PENDIENTE de recorrido.md; montar los casos no montados (requiere JudgeSimRig fuera de Paths) | Harness: unknown | Model: unknown
- 1797958998 | CLAIMED | cris-terminal-23 | pending decision QA-015-1797958998; option: Las referencias v7 guían el UI, no el UX: las diferencias de estructura o flujo (barra de navegación, secciones nuevas, «Qué sigue», acciones o columnas de funciones nuevas) se anotan como decididas; solo las de aspecto (colores, tipografía, contraste, componentes) quedan pendientes; Why: Dicho por cris en el chat el 22/12: «no deben ser exactamente iguales, porque ahora existen nuevas funcionalidades que son las correctas… las pantallas guía solo son una guía del UI más que del UX» | Harness: unknown | Model: unknown
- 1797959521 | CLAIMED | cris-terminal-23 | checkpoint; next: Coordinación: decidir P1 (fondo central, Aprobar oscuro, En vivo 1100x700) y P2 (22); cobertura: juez p2 con datos, p8 siguiente pelea, central p5 tras cerrar | Harness: unknown | Model: unknown
- 1797959960 | CLAIMED | cris-terminal-23 | checkpoint; next: Coordinación: decidir el P1 discutible (En vivo 1100x700) y los 39 P2; cobertura pendiente: juez p1 aceptado, juez p2 con datos, juez p4 historial | Harness: unknown | Model: unknown
- 1797960326 | CLAIMED | scheduler | deadline decision QA-015-1797958998; option: Las referencias v7 guían el UI, no el UX: las diferencias de estructura o flujo (barra de navegación, secciones nuevas, «Qué sigue», acciones o columnas de funciones nuevas) se anotan como decididas; solo las de aspecto (colores, tipografía, contraste, componentes) quedan pendientes; Why: Dicho por cris en el chat el 22/12: «no deben ser exactamente iguales, porque ahora existen nuevas funcionalidades que son las correctas… las pantallas guía solo son una guía del UI más que del UX»
- 1797960430 | CLAIMED | cris-terminal-23 | checkpoint; next: Coordinación: aprobación de DSK-120, DSK-121, DSK-122 y AND-055; decidir la nota de 2 divisiones contra 3 con cris | Harness: unknown | Model: unknown
