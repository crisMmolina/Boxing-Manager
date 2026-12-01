# worklog/WL-1796092878-cris-devin-1-DSK-064-hack.7uvRWg.md · DSK-064

## Live summary
- Done: docs §5.8 + guía (2 copias idénticas); botón Cómo reconectar con ícono 36 px; panel con X/Esc/foco, bloque de estado, pasos con título 700 y cuerpo ink_2, Listo fijo; tarjetas dicen Sin conexión una vez; App alimenta HelpPanel.estado; capturas despues-* en .uak-shots/DSK-064; 4 commits locales hasta 6d1a725a
- Decision: sin conexión: la fila de enlace solo dice 'visto hace N s' (el chip ya dice el estado); aserciones de FX en HelpRedisenoTest con enFx propio porque FxTest.onFx se traga AssertionError
- Why: FxTest.java:33 solo atrapa Exception; está fuera de Paths
- Failing: ninguna; ComponentsTest.java:81 falla tragada y preexistente (etiqueta SIGEBOX), fuera de Paths
- Commands: central/gradlew -p central test --tests 'com.sigebox.central.ui.help.*' ; central/gradlew -p central test ; SIGEBOX_SCREENSHOTS=$PWD/.uak-shots/DSK-064 central/gradlew -p central test --tests 'com.sigebox.central.ui.help.HelpScreenshots' -q
- Next: design-critic + push + PR + done (lo hace el líder)

## History
- 1796092878 | CLAIMED | cris-devin-1 | claim; next: capturar el botón y el panel actuales en los dos temas y escribir la propuesta en §5.8; lessons shown #17,#16,#15,#13,#11 | Harness: unknown | Model: unknown
- 1796093702 | CLAIMED | cris-devin-1 | checkpoint; next: design-critic + push + PR + done (lo hace el líder) | Harness: unknown | Model: unknown
