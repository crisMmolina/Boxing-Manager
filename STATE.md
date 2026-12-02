# STATE

Phase: execution
Updated: 1796225012
AVAILABLE: DSK-067 DSK-069 DSK-070 
CLAIMED: -
BLOCKED: DSK-066 
REVIEW: DSK-060 DSK-068 
INTEGRATED: (133; last 12) ... DSN-007 DSN-008 QA-001 QA-002 QA-003 QA-004 QA-005 QA-006 QA-007 QA-008 QA-009 QA-010 
CANCELLED: -

Claims (first 24; status --task ID shows detail):
DSK-060 | REVIEW | zoe-devin-1 | until 1796276106
DSK-066 | BLOCKED | cris-devin-1 | until 1796208914 (EXPIRED: release --expired --read-summary TOKEN)
DSK-068 | REVIEW | cris-devin-2 | until 1796280982

Blockers: BLOCKED tasks; use status --task ID --summary.
Current decisions (last 5):
- 1796179856 | DSK-060 | Bento 2x2 cuando hay descuentos: izquierda estado (round, Jueces), derecha acciones (Acciones; Descuentos con -1 roja, -1 azul y su lista), columna 280/300
- 1796189706 | DSK-060 | Acciones y Descuentos en una columna de 300 px a la derecha; jueces en ui/theme/Tiles y filas compactas cuando la pantalla no cabe en el alto de la vista (
- 1796194423 | DSK-068 | Logo de fondo acotado al alto del cuerpo (≈36 % del ancho útil en A4 apaisado) en vez de 60 % | Why: El logo es vertical: al 60 % del ancho se salía de
- 1796194514 | DSK-066 | el token se compara siempre; el código solo con cupo o si la conexión ya lo encontró con CODE_LOOKUP | Why: el token de 128 bits no se adivina; el riesg
- 1796225012 | deadline lease/DSK-066/1796208914 | REQUIRES_RECOVERY | Claim kept; read the summary and use release --expired --read-summary. No work is deleted.

Global next step: available P0; else review PRs, tests, demo, rehearsal.
Why: bounded snapshot to resume without rereading history.
