# worklog/WL-1797655065-cris-devin-1-CORE-013-hack.gz6JR6.md · CORE-013

## Live summary
- Done: Sorteo.sortear/intercambiar + Acomodo<T>; 27 pruebas SorteoTest verdes; commit 6ad105cd
- Decision: Acomodo<T> generico (semilla, lugares; indice 0 = lugar 1); SplittableRandom(semilla) + Fisher-Yates de atras hacia adelante
- Why: SplitMix64 esta especificado y no cambia entre versiones de Java; generico para que la central elija el tipo de inscrito
- Failing: golden de semilla 42 era placeholder en rojo; se fijo al valor real [I4,I3,I1,I5,I2], verificado con implementacion Python independiente
- Commands: uak red CORE-013 (RED_OK); bash .uak/bin/q core/gradlew -p core build (OK, cobertura lineas 98.1%)
- Next: contrato + push + PR + done (líder)

## History
- 1797655065 | CLAIMED | cris-devin-1 | claim; next: prueba: 5 inscritos con semilla 42 dos veces dan el mismo `Acomodo`; lessons shown #22,#20,#13 | Harness: unknown | Model: unknown
- 1797655122 | CLAIMED | cris-devin-1 | checkpoint; next: contrato + push + PR + done (líder) | Harness: unknown | Model: unknown
