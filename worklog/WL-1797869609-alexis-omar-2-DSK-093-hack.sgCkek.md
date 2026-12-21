# worklog/WL-1797869609-alexis-omar-2-DSK-093-hack.sgCkek.md · DSK-093

## Live summary
- Done: dc8af300 pushed; App.barra probada; capturas de dc8af300 en .uak-shots/DSK-093
- Decision: Nav.STEPS intacto; STEPS_CON_TORNEO nuevo orden
- Why: InicioTest y SideNavTest fijan STEPS/doneBefore
- Failing: ConcentradoScreenTest:202 y SesionesScreenTest:357 (afirman barra anterior, fuera de Paths, msg #772)
- Commands: central/gradlew -p central test --tests 'com.sigebox.central.ui.inicio.*'; bash .uak/bin/smoke
- Next: tras allow: cambiar solo esas aserciones (mismos nombres de prueba), smoke, recapturar, design-critic, done

## History
- 1797869609 | CLAIMED | alexis-omar-2 | claim; next: prueba: STEPS_CON_TORNEO da Evento, Divisiones, Sesiones, Jueces, En vivo, Resultado; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1797870374 | CLAIMED | alexis-omar-2 | checkpoint; next: tras allow: actualizar esas aserciones, suite+smoke, recapturar, design-critic, done | Harness: unknown | Model: unknown
- 1797870710 | CLAIMED | alexis-omar-2 | checkpoint; next: tras allow: cambiar solo esas aserciones (mismos nombres de prueba), smoke, recapturar, design-critic, done | Harness: unknown | Model: unknown
