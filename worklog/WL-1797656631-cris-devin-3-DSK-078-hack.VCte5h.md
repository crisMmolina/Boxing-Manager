# worklog/WL-1797656631-cris-devin-3-DSK-078-hack.VCte5h.md · DSK-078

## Live summary
- Done: sortear/llave/sorteos/bloquear/bloquearPorPrimerCombate/mover/desbloquear en TorneoService + etiquetas; 12 pruebas TorneoSorteoTest + 1 LabelsTest; commit 74a434e3
- Decision: semilla de LongSupplier inyectable (SecureRandom por omisión), reintenta si repite; orden guardado = inscritos activos por id; combates afectados = camino del lugar: ronda r, posición ceil(p/2^(r-1)), p = cruce de Llave.primeraRonda
- Why: spec 011 §C, ADR 0007: reproducible y sin guardar avance
- Failing: ninguno
- Commands: uak red DSK-078 (RED_OK); Verify 134/0; suite central 613 tests 0 fallos
- Next: contrato + push + PR + done (líder)

## History
- 1797656631 | CLAIMED | cris-devin-3 | claim; next: prueba: sortear dos veces guarda dos filas en `sorteo_log` con semillas distintas; tras `bloquear`, sortear lanza; lessons shown #20,#19,#13,#12,#11 | Harness: unknown | Model: unknown
- 1797656927 | CLAIMED | cris-devin-3 | checkpoint; next: contrato + push + PR + done (líder) | Harness: unknown | Model: unknown
