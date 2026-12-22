# worklog/WL-1797924632-cris-terminal-22-DSK-110-hack.lKWATJ.md · DSK-110

## Live summary
- Done: En vivo: club bajo cada nombre (09db02b9); RoundService.esquinas con club; JudgeHub.clubDe único
- Decision: clubDe público estático en JudgeHub; RoundService.Esquinas con clubes (constructor de dos nombres conservado); sin CSS, clase support
- Why: una sola búsqueda para teléfono y pantalla; sin club la etiqueta no ocupa sitio
- Failing: con club en una sola esquina, la fila de Descuentos de la otra tarjeta queda 20 px más arriba (consecuencia de no ocupar sitio)
- Commands: central/gradlew -p central cleanTest test (server.*, ui.rounds.*, it.*, LabelsTest, LiveRefreshTest, ConsistencyTest, ScreensTourTest, ui.theme.*, RoundServiceTest): 378 pruebas, 0 fallos, 8 omitidas
- Next: esperar revisión de design-critic (cris); #318 pendiente para que la línea Paths incluya RoundService y DescuentosPanel

## History
- 1797924632 | CLAIMED | cris-terminal-22 | claim; next: prueba: una pelea de un combate con Roja de «Club Tlalpan» manda `redClub` en NEXT_FIGHT; lessons shown #23,#21,#20,#19,#17,#13 | Harness: unknown | Model: unknown
- 1797925355 | CLAIMED | cris-terminal-22 | checkpoint; next: pedir Paths para RoundService.java y EnVivoClubTest; luego En vivo y capturas | Harness: unknown | Model: unknown
- 1797955336 | CLAIMED | cris-terminal-22 | pending decision DSK-110-1797955336; option: Ampliar Paths de DSK-110 con central/src/main/java/com/sigebox/central/service/RoundService.java (leer el club) y central/src/main/java/com/sigebox/central/ui/rounds/DescuentosPanel.java (pintarlo bajo cada nombre); Why: A la pregunta explicita sobre sumar esos dos archivos mediante un PR de plan, cris respondio en el chat: «acaba la tarea». Sin ellos En vivo no recibe ni pinta el club; no money, accounts or publishing | Harness: unknown | Model: unknown
- 1797956056 | CLAIMED | cris-terminal-22 | checkpoint; next: esperar revisión de design-critic (cris); #318 pendiente para que la línea Paths incluya RoundService y DescuentosPanel | Harness: unknown | Model: unknown
