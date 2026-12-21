# STATE

Phase: execution
Updated: 1797845094
AVAILABLE: (29; last 12) ... DSK-100 DSK-101 DSK-102 DSK-103 DSK-104 DSK-105 DSK-106 DSK-107 DSK-108 DSK-109 DSK-110 QA-015 
CLAIMED: DSK-095 
BLOCKED: AND-045 
REVIEW: AND-043 CORE-018 DSK-090 DSK-099 
INTEGRATED: (175; last 12) ... QA-002 QA-003 QA-004 QA-005 QA-006 QA-007 QA-008 QA-009 QA-010 QA-011 QA-012 QA-013 
CANCELLED: -

Claims (first 24; status --task ID shows detail):
AND-043 | REVIEW | cris-terminal-3 | until 1797931104
AND-045 | BLOCKED | cris-devin-2 | until 1797858470
CORE-018 | REVIEW | vigia-2 | until 1797929541
DSK-090 | REVIEW | cris-terminal-2 | until 1797929608
DSK-095 | CLAIMED | cris-terminal-1 | until 1797857531
DSK-099 | REVIEW | cris-devin-1 | until 1797930706

Blockers: BLOCKED tasks; use status --task ID --summary.
Current decisions (last 5):
- 1797844013 | allow | cris | test change: AND-053 | Why: spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- 1797844070 | AND-045 | chip de 32x31 dp (toque 48 dp de ConnectionChip); TopBar.Estado con ESPERANDO (ámbar) sin cablear en WaitingActivity | Why: ConnectionChip.java fuera de P
- 1797844340 | AND-043 | Reuso NextFightActivity y su layout (sin tocar res/layout); host y nombre por extras | Why: Paths no incluyen layouts
- 1797844597 | AND-043 | Con exploracion tactil no vuelve solo; sin ella usa getRecommendedTimeoutMillis(4000, TEXT|CONTROLS) | Why: TalkBack/texto 200% cortaban la lectura
- 1797845081 | deadline decision/DSK-095-1797843989/1797844889 | BLOCKED_OTHER_TASK | Option: Ampliar Paths de DSK-095 con central/src/test/java/com/sigebox/central/ui/LiveRefreshT

Global next step: available P0; else review PRs, tests, demo, rehearsal.
Why: bounded snapshot to resume without rereading history.
