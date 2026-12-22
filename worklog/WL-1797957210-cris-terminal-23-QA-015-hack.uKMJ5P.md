# worklog/WL-1797957210-cris-terminal-23-QA-015-hack.uKMJ5P.md · QA-015

## Live summary
- Done: Arnés central: torneo sin cartelera (8 inscritos, llave bloqueada, 5 jueces con 1 pendiente, sesiones); En vivo a 1100x700. Arnés juez: nombres reales, borrador limpio, conexión, mantener a medio llenar. recorrido.md reescrito con criterio UX/UI y clasificación de cris. Capturas abiertas: 40 del SHA final.
- Decision: Estructura/flujo = decidido (cris 22/12); apariencia = PENDIENTE P1/P2; cobertura = no montado
- Why: Decisión de cris del 22/12: la referencia guía el UI, no el UX
- Failing: ninguno en la corrida final; PIL no disponible para medir contraste del Aprobar oscuro (medido a ojo)
- Commands: central/gradlew -p central test --tests com.sigebox.central.ui.V7Recorrido (con y sin SIGEBOX_SCREENSHOTS: BUILD SUCCESSFUL, 1 skipped sin variable); android/gradlew -p android :app:testDebugUnitTest --tests com.sigebox.juez.shots.V7Recorrido (con y sin variable: BUILD SUCCESSFUL, 1 skipped sin variable)
- Next: Coordinación: decidir P1 (fondo central, Aprobar oscuro, En vivo 1100x700) y P2 (22); cobertura: juez p2 con datos, p8 siguiente pelea, central p5 tras cerrar

## History
- 1797957210 | CLAIMED | cris-terminal-23 | claim; next: prueba: `V7Recorrido` sin `SIGEBOX_SCREENSHOTS` se salta sin fallar; lessons shown #23,#20,#13 | Harness: unknown | Model: unknown
- 1797958153 | CLAIMED | cris-terminal-23 | checkpoint; next: cris o zoe: aceptar o abrir tarea para cada PENDIENTE de recorrido.md; montar los casos no montados (requiere JudgeSimRig fuera de Paths) | Harness: unknown | Model: unknown
- 1797958998 | CLAIMED | cris-terminal-23 | pending decision QA-015-1797958998; option: Las referencias v7 guían el UI, no el UX: las diferencias de estructura o flujo (barra de navegación, secciones nuevas, «Qué sigue», acciones o columnas de funciones nuevas) se anotan como decididas; solo las de aspecto (colores, tipografía, contraste, componentes) quedan pendientes; Why: Dicho por cris en el chat el 22/12: «no deben ser exactamente iguales, porque ahora existen nuevas funcionalidades que son las correctas… las pantallas guía solo son una guía del UI más que del UX» | Harness: unknown | Model: unknown
- 1797959521 | CLAIMED | cris-terminal-23 | checkpoint; next: Coordinación: decidir P1 (fondo central, Aprobar oscuro, En vivo 1100x700) y P2 (22); cobertura: juez p2 con datos, p8 siguiente pelea, central p5 tras cerrar | Harness: unknown | Model: unknown
