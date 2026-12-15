# worklog/WL-1797317965-cris-devin-3-DSK-071-hack.9FSJpK.md · DSK-071

## Live summary
- Done: 7 criterios con prueba; Verify verde 226/226; commits 571441ac e592a30f 3cf35bed
- Decision: V4 tablas desempate_pedido+desempate; Veredicto de core aparte (sin TipoDecision.DESEMPATE); desempate solo sin terminación
- Why: core no cambia Resultado; la spec pide desempate solo con todas las tarjetas finales; DECISION_TECNICA en round 1 da 0-0 y rompía JudgeHubCodeTest
- Failing: Verify verde (226) pero la suite de central da 4 fallos fuera de Paths: EventoTest:268 y FuncionUiFlowTest/JudgeSimRig:94 usan peleas empatadas que ahora exigen desempate (spec 010; cambiar esas pruebas necesita decisión humana); LabelsTest:73 pide etiquetas en ui/Labels.EVENTOS; ScreensTourTest revienta en ResultStepScreen:238/:295 (archivo que retiene DSK-070 en REVIEW)
- Commands: bash .uak/bin/q central/gradlew -p central test --tests 'com.sigebox.central.server.*' --tests 'com.sigebox.central.db.*' --tests 'com.sigebox.central.service.*'; central/gradlew -p central test
- Next: líder: decidir los 4 fallos fuera de Paths (Labels y ResultStepScreen -> DSK-072/followup; EventoTest/JudgeSimRig empatan a propósito -> decisión humana), luego security-reviewer + push + PR + done

## History
- 1797317965 | CLAIMED | cris-devin-3 | claim; next: prueba en JudgeHub: SUBMIT_TIEBREAK firmado de un juez aprobado → ACK ok y fila en desempate; lessons shown #21,#20,#13,#11 | Harness: unknown | Model: unknown
- 1797319347 | CLAIMED | cris-devin-3 | checkpoint; next: líder: decidir los 4 fallos fuera de Paths (Labels y ResultStepScreen -> DSK-072/followup; EventoTest/JudgeSimRig empatan a propósito -> decisión humana), luego security-reviewer + push + PR + done | Harness: unknown | Model: unknown
- 1797319398 | BLOCKED | cris-devin-3 | Verify verde (226) pero la suite de central da 4 fallos fuera de Paths: EventoTest:268 y FuncionUiFlowTest/JudgeSimRig:94 usan peleas empatadas que ahora exigen desempate (spec 010; cambiar esas pruebas necesita decisión humana); LabelsTest:73 pide etiquetas en ui/Labels.EVENTOS; ScreensTourTest revienta en ResultStepScreen:238/:295 (archivo que retiene DSK-070 en REVIEW) | Harness: unknown | Model: unknown
- 1797320537 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797334937 | Harness: unknown | Model: unknown
- 1797321635 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797336035 | Harness: unknown | Model: unknown
- 1797322737 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797337137 | Harness: unknown | Model: unknown
- 1797323835 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797338235 | Harness: unknown | Model: unknown
- 1797324386 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797338786 | Harness: unknown | Model: unknown
- 1797325001 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797339401 | Harness: unknown | Model: unknown
- 1797325616 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797340016 | Harness: unknown | Model: unknown
- 1797326231 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797340631 | Harness: unknown | Model: unknown
- 1797326849 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797341249 | Harness: unknown | Model: unknown
- 1797327464 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797341864 | Harness: unknown | Model: unknown
- 1797328080 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797342480 | Harness: unknown | Model: unknown
- 1797328696 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797343096 | Harness: unknown | Model: unknown
- 1797329313 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797343713 | Harness: unknown | Model: unknown
- 1797329930 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797344330 | Harness: unknown | Model: unknown
- 1797330547 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797344947 | Harness: unknown | Model: unknown
- 1797331170 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797345570 | Harness: unknown | Model: unknown
- 1797331784 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797346184 | Harness: unknown | Model: unknown
- 1797332398 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797346798 | Harness: unknown | Model: unknown
- 1797333020 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797347420 | Harness: unknown | Model: unknown
- 1797333634 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797348034 | Harness: unknown | Model: unknown
- 1797334255 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797348655 | Harness: unknown | Model: unknown
- 1797334871 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797349271 | Harness: unknown | Model: unknown
- 1797335486 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797349886 | Harness: unknown | Model: unknown
- 1797336102 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797350502 | Harness: unknown | Model: unknown
- 1797336718 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797351118 | Harness: unknown | Model: unknown
- 1797337335 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797351735 | Harness: unknown | Model: unknown
- 1797337949 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797352349 | Harness: unknown | Model: unknown
- 1797338565 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797352965 | Harness: unknown | Model: unknown
- 1797339179 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797353579 | Harness: unknown | Model: unknown
- 1797339794 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797354194 | Harness: unknown | Model: unknown
- 1797340410 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797354810 | Harness: unknown | Model: unknown
- 1797341026 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797355426 | Harness: unknown | Model: unknown
- 1797341641 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797356041 | Harness: unknown | Model: unknown
- 1797342255 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797356655 | Harness: unknown | Model: unknown
- 1797342869 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797357269 | Harness: unknown | Model: unknown
- 1797343485 | BLOCKED | cris-devin-3 | heartbeat; lease until 1797357885 | Harness: unknown | Model: unknown
