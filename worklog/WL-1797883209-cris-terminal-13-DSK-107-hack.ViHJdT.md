# worklog/WL-1797883209-cris-terminal-13-DSK-107-hack.ViHJdT.md · DSK-107

## Live summary
- Done: Menores del crítico: motivo del desbloqueo en el menú, puntos con forma distinta; suite 905/35/0
- Decision: Campeones sin rojo por decisión de cris; DONDE_DESBLOQUEAR y la línea Bloqueada se quedan por DivisionesScreenTest:344
- Why: pruebas existentes las exigen
- Failing: ninguna
- Commands: central/gradlew -p central --no-daemon --no-build-cache cleanTest test
- Next: 2ª pasada del design-critic; no uak done

## History
- 1797883209 | CLAIMED | cris-terminal-13 | claim; next: prueba: 3 divisiones con 1 campeón muestran «3» y «1» en sus cifras; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1797884441 | CLAIMED | cris-terminal-13 | checkpoint; next: esperar decisión sobre las 2 aserciones; luego uak done tras design-critic | Harness: unknown | Model: unknown
- 1797884855 | CLAIMED | cris-terminal-13 | pending decision DSK-107-1797884855; option: Ampliar Paths de DSK-107 con central/src/test/java/com/sigebox/central/ui/torneo/DivisionesScreenTest.java (línea 180) y central/src/test/java/com/sigebox/central/ui/torneo/ConcentradoScreenTest.java (línea 229), solo para cambiar «Divisiones» por «DIVISIONES» en esas dos aserciones; Why: El título v7 (PageHeader.eyebrow) sale en mayúsculas y ya no existe un Label «Divisiones»; las pruebas cadaDivisionMuestraRamaCategoriaPesoInscritosYEstadoAunConUnSoloInscrito y conConcentradoLaEntradaTorneoMuestraLasDivisiones fallan y con ellas el Verify y la suite completa. Autorizado por cris el 21/12 («autorizo, extiende los Paths de DSK-107»). Falta que un humano corra uak allow DSK-107 --tests. ConcentradoScreenTest.java también está en los Paths de DSK-108 (otra línea, la 218): editar en orden, DSK-107 primero. | Harness: unknown | Model: unknown
- 1797885389 | CLAIMED | cris-terminal-13 | checkpoint; next: design-critic del coordinador; no uak done | Harness: unknown | Model: unknown
- 1797888089 | CLAIMED | cris-terminal-13 | pending decision DSK-107-1797888089; option: La cifra «campeones» de Divisiones NO va en rojo: manda docs/design/v7.md (línea 408: «el rojo es de las esquinas») sobre la maqueta y el criterio de la tarea, que la piden en rojo. Se retira el P1 del design-critic sobre c6deb9e; Why: Contradicción entre la guía de diseño v7.md y la maqueta/criterio; cris decidió el 21/12 («La guía manda, sin rojo»). Además ThemeV7Test solo permite el rojo en la esquina roja y .accion-principal; no se esquiva con un selector que contenga «red». Reversible: cambiar una clase CSS. | Harness: unknown | Model: unknown
- 1797888349 | CLAIMED | cris-terminal-13 | checkpoint; next: 2ª pasada del design-critic; no uak done | Harness: unknown | Model: unknown
