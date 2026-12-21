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
