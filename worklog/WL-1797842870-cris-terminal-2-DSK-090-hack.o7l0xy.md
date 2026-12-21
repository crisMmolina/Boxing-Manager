# worklog/WL-1797842870-cris-terminal-2-DSK-090-hack.o7l0xy.md · DSK-090

## Live summary
- Done: divisionTerminada + rechazo DIVISION_ENDED en JudgeHub; SimJudge acepta DIVISION_ENDED
- Decision: sin cerrar socket en la central: el teléfono cierra; aviso de otra pelea se ignora en SimJudge
- Why: spec 012 / ADR 0008 §3
- Failing: ninguno
- Commands: central/gradlew -p central --no-daemon cleanTest test --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.judgesim.*'
- Next: uak done

## History
- 1797842870 | CLAIMED | cris-terminal-2 | claim; next: prueba: dos jueces aprobados en la pelea A reciben DIVISION_ENDED con «Femenil · Sub 15 · 50 kg»; lessons shown #21,#20,#13,#11 | Harness: unknown | Model: unknown
- 1797843204 | CLAIMED | cris-terminal-2 | checkpoint; next: uak done | Harness: unknown | Model: unknown
