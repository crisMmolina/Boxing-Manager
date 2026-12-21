# worklog/WL-1797883227-cris-terminal-14-DSK-108-hack.evTyUG.md · DSK-108

## Live summary
- Done: LlaveView/LlaveScreen/v7-llave.css v7 y pruebas reescritas
- Decision: Pelear en vivo en mixto (sin text-transform); trofeo en marino, no rojo (regla v7 del rojo)
- Why: reglas ThemeV7Test
- Failing: ninguno
- Commands: central/gradlew -p central --no-daemon --no-build-cache cleanTest test --tests 'com.sigebox.central.ui.torneo.*'
- Next: suite completa, capturas, reporte

## History
- 1797883227 | CLAIMED | cris-terminal-14 | claim; next: prueba: una llave bloqueada el 18 dic a las 10:42 en el sorteo 3 muestra esa línea; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1797884346 | CLAIMED | cris-terminal-14 | pending decision DSK-108-1797884346; option: Opción B (Llave v7 fiel a la referencia): ampliar Paths de DSK-108 con central/src/test/java/com/sigebox/central/ui/torneo/DivisionesLlaveTest.java, LlaveScreenTest.java, LlaveViewTest.java, LlaveEnVivoTest.java y ConcentradoScreenTest.java (esta última solo la línea 218), únicamente para cambiar las aserciones que contradicen la referencia v7: título «LLAVE», rastro «Divisiones › X» por «← Divisiones», botón «Volver a Divisiones», panel «Inscritos», línea «Qué sigue», chip «Bloqueada» por la línea de bloqueo, y los pares de botones por combate por la barra «Combate seleccionado»; Why: La referencia torneo.pdf p.2 no tiene esos elementos y el criterio de la tarea pide esa pantalla; 8 choques con aserciones de 5 pruebas existentes (informe del agente). Autorizado por cris el 21/12 («autorizo, b»). Falta que un humano corra uak allow DSK-108 --tests: sin él el gate rechaza editar aserciones. | Harness: unknown | Model: unknown
- 1797885025 | CLAIMED | cris-terminal-14 | checkpoint; next: suite completa, capturas, reporte | Harness: unknown | Model: unknown
