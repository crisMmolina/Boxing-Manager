# STATE

Phase: execution
Updated: 1798254286
AVAILABLE: (18; last 12) ... DSK-135 QA-016 DSK-136 DSK-137 DSK-138 DSK-139 AND-056 DSN-012 DSK-140 DSK-141 AND-057 QA-017 
CLAIMED: DSK-129 
BLOCKED: -
REVIEW: DSK-125 DSK-126 DSK-127 
INTEGRATED: (225; last 12) ... QA-004 QA-005 QA-006 QA-007 QA-008 QA-009 QA-010 QA-011 QA-012 QA-013 QA-014 QA-015 
CANCELLED: -

Claims (first 24; status --task ID shows detail):
DSK-125 | REVIEW | cris-terminal-26 | until 1798338873
DSK-126 | REVIEW | cris-terminal-27 | until 1798338881
DSK-127 | REVIEW | cris-terminal-28 | until 1798338856
DSK-129 | CLAIMED | cris-terminal-29 | until 1798268686

Blockers: BLOCKED tasks; use status --task ID --summary.
Current decisions (last 5):
- 1798250378 | DSK-126 | UltimaCerrada vive en App y vale solo en su evento | Why: findActive excluye CERRADA: sin eso el paso saltaba a la siguiente pelea sin ganador
- 1798252268 | DSK-127 | Tabla de una fila; sin fila, el más nuevo | Why: Una base anterior abre igual y la versión anterior ignora la tabla
- 1798252437 | allow | cris | test change: DSK-126 | Why: Se quita el boton Ver resultado; el resultado se queda en pantalla
- 1798252448 | allow | cris | test change: DSK-125 | Why: El round se muestra como lo puso el juez; el descuento va aparte y el total no cambia
- 1798254286 | DSK-129 | la barra del combate lleva Editar roja/azul; clic en quien descansa elige su combate de ronda 2 | Why: LlaveView esta fuera de Paths

Global next step: available P0; else review PRs, tests, demo, rehearsal.
Why: bounded snapshot to resume without rereading history.
