# STATE

Phase: execution
Updated: 1797304244
AVAILABLE: DSK-071 DSK-072 DSK-073 QA-011 
CLAIMED: AND-042 CORE-010 DSK-067 QA-012 
BLOCKED: -
REVIEW: CORE-009 DSK-070 
INTEGRATED: (137; last 12) ... DSN-007 DSN-008 QA-001 QA-002 QA-003 QA-004 QA-005 QA-006 QA-007 QA-008 QA-009 QA-010 
CANCELLED: -

Claims (first 24; status --task ID shows detail):
AND-042 | CLAIMED | cris-v6 | until 1797317880
CORE-009 | REVIEW | cris-box | until 1797389625
CORE-010 | CLAIMED | cris-box | until 1797317839
DSK-067 | CLAIMED | zoe-devin-1 | until 1797318042
DSK-070 | REVIEW | cris-devin-1 | until 1797390596
QA-012 | CLAIMED | cris-devin-2 | until 1797318644

Blockers: BLOCKED tasks; use status --task ID --summary.
Current decisions (last 5):
- 1796225653 | allow | cris | test change: DSK-066 | Why: Cambiar SeatTokensTest:42, JudgeHubTest:483 y JudgeHubVueltaTest:239: dejan de exigir que el 5.º fallo borre la invitaci�
- 1796226296 | DSK-069 | ReporteEvento recibe las entradas ya armadas; DSK-070 las arma desde los servicios | Why: export/ no depende de service/
- 1797303439 | CORE-010 | TipoDecision sin DESEMPATE: el veredicto va aparte (uak decision) | Why: central tiene switch exhaustivos sobre TipoDecision
- 1797303642 | DSK-067 | Las búsquedas sin cupo esperan su turno en orden de llegada en vez de recibir CODE_UNKNOWN; el cupo sigue en 5 comprobadas por segundo en toda la central 
- 1797303969 | DSK-070 | Botón+ContextMenu (no MenuButton: Ui.why solo acepta Button); pelea suelta (fuera de la cartelera) no muestra el reporte; deshabilitado es secundario, lis

Global next step: available P0; else review PRs, tests, demo, rehearsal.
Why: bounded snapshot to resume without rereading history.
