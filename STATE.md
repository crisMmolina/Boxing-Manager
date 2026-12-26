# STATE

Phase: execution
Updated: 1798252257
AVAILABLE: (19; last 12) ... DSK-135 QA-016 DSK-136 DSK-137 DSK-138 DSK-139 AND-056 DSN-012 DSK-140 DSK-141 AND-057 QA-017 
CLAIMED: DSK-125 DSK-126 DSK-127 
BLOCKED: -
REVIEW: -
INTEGRATED: (225; last 12) ... QA-004 QA-005 QA-006 QA-007 QA-008 QA-009 QA-010 QA-011 QA-012 QA-013 QA-014 QA-015 
CANCELLED: -

Claims (first 24; status --task ID shows detail):
DSK-125 | CLAIMED | cris-terminal-26 | until 1798264251
DSK-126 | CLAIMED | cris-terminal-27 | until 1798264778
DSK-127 | CLAIMED | cris-terminal-28 | until 1798266448

Blockers: BLOCKED tasks; use status --task ID --summary.
Current decisions (last 5):
- 1797965960 | DSK-123 | Arreglar por que la fila sesion/divisiones reserva ~240 px, no estirar las tarjetas | Why: Estirarlas mueve el hueco adentro de las tarjetas
- 1797966561 | deadline decision/DSK-121-1797965613/1797966513 | BLOCKED_OTHER_TASK | Option: Ampliar Paths de DSK-121 con central/src/test/java/com/sigebox/central/ui/rounds/Round
- 1797966608 | allow | cris | test change: DSK-121 | Why: pedido de cris 22/12: v7 En vivo (CERRAR ROUND N, Shift, Terminar sin rojo, sin franja en −1)
- 1798249851 | DSK-125 | ResultSheet.Cell sigue descontada; se muestra puesto() = celda + descuentos | Why: ResultServiceTest fija que sheet() suma al total
- 1798250378 | DSK-126 | UltimaCerrada vive en App y vale solo en su evento | Why: findActive excluye CERRADA: sin eso el paso saltaba a la siguiente pelea sin ganador

Global next step: available P0; else review PRs, tests, demo, rehearsal.
Why: bounded snapshot to resume without rereading history.
