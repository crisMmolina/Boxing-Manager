# worklog/WL-1797957210-cris-terminal-23-QA-015-hack.uKMJ5P.md · QA-015

## Live summary
- Done: recorrido juez (8 pantallas) y central (8, incluido Resultado 1100x700) con capturas en claro y oscuro; marca juez y central; recorrido.md con cada pantalla y sus diferencias; DESIGN.md §15 v7; pushed 432f1e8e
- Decision: las diferencias quedan marcadas «PENDIENTE» o «decidido (spec 012)»; no se aceptó ninguna ni se crearon tareas
- Why: la aceptación o la tarea es decisión de cris o zoe
- Failing: no montado: central Jueces pendiente de aprobación (arnés aprueba solo), En vivo con 5 jueces a 1100x700 y club, Llave con 8 jugadores, Sesiones con datos; juez p2 con datos, p8 con siguiente pelea; impact msg: uak dijo no contract needed, nothing sent
- Commands: central/gradlew -p central test --rerun --tests com.sigebox.central.ui.V7Recorrido: sin variable 1 saltada + sinLaVariableSeSalta ok; con SIGEBOX_SCREENSHOTS 2/2 ok (38 archivos entre juez y central); android/gradlew -p android :app:testDebugUnitTest --tests com.sigebox.juez.shots.V7Recorrido: sin variable 1 saltada + sinLaVariableSeSalta ok; con variable 2/2 ok
- Next: cris o zoe: aceptar o abrir tarea para cada PENDIENTE de recorrido.md; montar los casos no montados (requiere JudgeSimRig fuera de Paths)

## History
- 1797957210 | CLAIMED | cris-terminal-23 | claim; next: prueba: `V7Recorrido` sin `SIGEBOX_SCREENSHOTS` se salta sin fallar; lessons shown #23,#20,#13 | Harness: unknown | Model: unknown
- 1797958153 | CLAIMED | cris-terminal-23 | checkpoint; next: cris o zoe: aceptar o abrir tarea para cada PENDIENTE de recorrido.md; montar los casos no montados (requiere JudgeSimRig fuera de Paths) | Harness: unknown | Model: unknown
- 1797958998 | CLAIMED | cris-terminal-23 | pending decision QA-015-1797958998; option: Las referencias v7 guían el UI, no el UX: las diferencias de estructura o flujo (barra de navegación, secciones nuevas, «Qué sigue», acciones o columnas de funciones nuevas) se anotan como decididas; solo las de aspecto (colores, tipografía, contraste, componentes) quedan pendientes; Why: Dicho por cris en el chat el 22/12: «no deben ser exactamente iguales, porque ahora existen nuevas funcionalidades que son las correctas… las pantallas guía solo son una guía del UI más que del UX» | Harness: unknown | Model: unknown
