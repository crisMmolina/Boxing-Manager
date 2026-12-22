# worklog/WL-1797924632-cris-terminal-22-DSK-110-hack.lKWATJ.md · DSK-110

## Live summary
- Done: JudgeHub: club en JOIN_APPROVED, STATE y NEXT_FIGHT (4d68a2f5)
- Decision: club por nombre de esquina dentro de la división del combate; sin DISTINCT; sin migración
- Why: combate no guarda los peleadores de cada esquina (se calculan del cuadro)
- Failing: En vivo bloqueado: RoundService.esquinas no lleva club y RoundService está fuera de Paths
- Commands: central/gradlew -p central cleanTest test (server.*, ui.rounds.*, it.*, LabelsTest, LiveRefreshTest, ConsistencyTest, ScreensTourTest, ui.theme.*): 356 tests, 0 fallos
- Next: pedir Paths para RoundService.java y EnVivoClubTest; luego En vivo y capturas

## History
- 1797924632 | CLAIMED | cris-terminal-22 | claim; next: prueba: una pelea de un combate con Roja de «Club Tlalpan» manda `redClub` en NEXT_FIGHT; lessons shown #23,#21,#20,#19,#17,#13 | Harness: unknown | Model: unknown
- 1797925355 | CLAIMED | cris-terminal-22 | checkpoint; next: pedir Paths para RoundService.java y EnVivoClubTest; luego En vivo y capturas | Harness: unknown | Model: unknown
- 1797955336 | CLAIMED | cris-terminal-22 | pending decision DSK-110-1797955336; option: Ampliar Paths de DSK-110 con central/src/main/java/com/sigebox/central/service/RoundService.java (leer el club) y central/src/main/java/com/sigebox/central/ui/rounds/DescuentosPanel.java (pintarlo bajo cada nombre); Why: A la pregunta explicita sobre sumar esos dos archivos mediante un PR de plan, cris respondio en el chat: «acaba la tarea». Sin ellos En vivo no recibe ni pinta el club; no money, accounts or publishing | Harness: unknown | Model: unknown
