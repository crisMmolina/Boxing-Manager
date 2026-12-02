# STATE

Phase: execution
Updated: 1796170856
AVAILABLE: DSK-060 
CLAIMED: -
BLOCKED: -
REVIEW: DSK-065 DSN-008 
INTEGRATED: (131; last 12) ... DSN-006 DSN-007 QA-001 QA-002 QA-003 QA-004 QA-005 QA-006 QA-007 QA-008 QA-009 QA-010 
CANCELLED: -

Claims (first 24; status --task ID shows detail):
DSK-065 | REVIEW | zoe-devin-1 | until 1796257256
DSN-008 | REVIEW | cris-devin-1 | until 1796230277

Blockers: BLOCKED tasks; use status --task ID --summary.
Current decisions (last 5):
- 1796093702 | DSK-064 | sin conexión: la fila de enlace solo dice 'visto hace N s' (el chip ya dice el estado); aserciones de FX en HelpRedisenoTest con enFx propio porque FxTest
- 1796096529 | allow | crisMmolina | test change: QA-010 | Why: ComponentsTest busca la etiqueta «SIGEBOX» y la marca es «Box Central»; la aserción nunca se ejecutaba (ejecuta
- 1796097201 | AND-041 | pasos en un TextView por sección con spans; número dibujado en la sangría; el ? de la barra no cambia | Why: las pruebas existentes fijan top_help como 
- 1796097562 | AND-041 | fila sin ícono (con ícono el aviso pasa a 4 líneas); con fontScale >= 1.3 o ancho < 360 dp el botón baja con ícono | Why: la franja apilada dejaba Env
- 1796170856 | DSK-065 | App.enVivo es el unico registro de En vivo en la ventana y crea DescuentoService con LiveRefresh.EVENTS; registro publico nuevo en RoundsScreen con descuen

Global next step: available P0; else review PRs, tests, demo, rehearsal.
Why: bounded snapshot to resume without rereading history.
