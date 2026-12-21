# worklog/WL-1797883209-cris-terminal-13-DSK-107-hack.ViHJdT.md · DSK-107

## Live summary
- Done: Divisiones v7: cifras, filtros Varonil/Femenil, barra de avance, menú ⋯ con Desbloquear llave…; DivisionesV7Test 11 verdes; commits 585b21d1 y b050680b
- Decision: El rojo solo en la acción principal; campeones no va en rojo (guía v7 §8.14); En curso y Terminadas detrás de Más filtros
- Why: ThemeV7Test prohíbe rojo fuera de la esquina y la guía lo dice explícito
- Failing: 2 pruebas existentes fallan por el título en mayúsculas: DivisionesScreenTest.java:180 y ConcentradoScreenTest.java:229 esperan el Label exacto «Divisiones»
- Commands: central/gradlew -p central --no-daemon --no-build-cache cleanTest test --tests 'com.sigebox.central.ui.torneo.*'
- Next: esperar decisión sobre las 2 aserciones; luego uak done tras design-critic

## History
- 1797883209 | CLAIMED | cris-terminal-13 | claim; next: prueba: 3 divisiones con 1 campeón muestran «3» y «1» en sus cifras; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1797884441 | CLAIMED | cris-terminal-13 | checkpoint; next: esperar decisión sobre las 2 aserciones; luego uak done tras design-critic | Harness: unknown | Model: unknown
- 1797884855 | CLAIMED | cris-terminal-13 | pending decision DSK-107-1797884855; option: Ampliar Paths de DSK-107 con central/src/test/java/com/sigebox/central/ui/torneo/DivisionesScreenTest.java (línea 180) y central/src/test/java/com/sigebox/central/ui/torneo/ConcentradoScreenTest.java (línea 229), solo para cambiar «Divisiones» por «DIVISIONES» en esas dos aserciones; Why: El título v7 (PageHeader.eyebrow) sale en mayúsculas y ya no existe un Label «Divisiones»; las pruebas cadaDivisionMuestraRamaCategoriaPesoInscritosYEstadoAunConUnSoloInscrito y conConcentradoLaEntradaTorneoMuestraLasDivisiones fallan y con ellas el Verify y la suite completa. Autorizado por cris el 21/12 («autorizo, extiende los Paths de DSK-107»). Falta que un humano corra uak allow DSK-107 --tests. ConcentradoScreenTest.java también está en los Paths de DSK-108 (otra línea, la 218): editar en orden, DSK-107 primero. | Harness: unknown | Model: unknown
