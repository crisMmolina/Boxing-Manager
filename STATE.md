# STATE

Phase: execution
Updated: 1797652722
AVAILABLE: CORE-013 CORE-014 CORE-015 DSK-075 DSK-076 DSK-077 DSK-078 DSK-079 DSK-080 DSK-081 DSK-082 DSK-083 DSK-084 QA-013 
CLAIMED: CORE-012 DSN-009 
BLOCKED: -
REVIEW: CORE-011 DSK-074 
INTEGRATED: (147; last 12) ... QA-001 QA-002 QA-003 QA-004 QA-005 QA-006 QA-007 QA-008 QA-009 QA-010 QA-011 QA-012 
CANCELLED: -

Claims (first 24; status --task ID shows detail):
CORE-011 | REVIEW | cris-devin-1 | until 1797738942
CORE-012 | CLAIMED | cris-v6 | until 1797666593
DSK-074 | REVIEW | cris-devin-3 | until 1797739028
DSN-009 | CLAIMED | cris-devin-2 | until 1797667115

Blockers: BLOCKED tasks; use status --task ID --summary.
Current decisions (last 5):
- 1797360366 | DSK-073 | el veredicto llega a la hoja como 6º componente nullable; ResultService.sheet aún no lo pasa (fuera de Paths) | Why: Paths solo export/; sin tocar Result
- 1797360580 | QA-011 | campo desempate del guion = objeto lugar→ROJA/AZUL; SimJudge.desempate(Esquina) fluido sin cambiar constructores | Why: no tocar JudgeSimRig ni pruebas ex
- 1797652304 | CORE-011 | solo INCOMPLETA queda fuera de divisiones; REPETIDA se marca en todas las filas del nombre y NO_RECONOCIDA sigue en su division; agrupar llama a revisar (
- 1797652529 | DSK-074 | ganador/metodo/estado como String con CHECK (los enums de core los traen CORE-011..015); LlaveRepository cubre llave+llave_lugar+sorteo_log; índice único
- 1797652715 | DSN-009 | Roja arriba/Azul abajo con punto de 10 px y nombre en ink; ganador en negrita + check + línea método; sorteo ≤3,8 s con escalones acotados; sin animaci

Global next step: available P0; else review PRs, tests, demo, rehearsal.
Why: bounded snapshot to resume without rereading history.
