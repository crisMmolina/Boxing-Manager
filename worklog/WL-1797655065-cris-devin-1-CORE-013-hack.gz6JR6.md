# worklog/WL-1797655065-cris-devin-1-CORE-013-hack.gz6JR6.md · CORE-013

## Live summary
- Done: core build exit 0; cobertura Sorteo 100 %; smoke exit 0; rojo en SorteoTest.java:150 · red at 40f42d4:     org.opentest4j.AssertionFailedError at SorteoTest.java:150
- Decision: Acomodo<T> generico (semilla, lugares; indice 0 = lugar 1); SplittableRandom(semilla) + Fisher-Yates de atras hacia adelante
- Why: SplitMix64 esta especificado y no cambia entre versiones de Java; generico para que la central elija el tipo de inscrito
- Failing: golden de semilla 42 era placeholder en rojo; se fijo al valor real [I4,I3,I1,I5,I2], verificado con implementacion Python independiente
- Commands: uak red CORE-013 (RED_OK); bash .uak/bin/q core/gradlew -p core build (OK, cobertura lineas 98.1%)
- Next: Integrated in main: 00b0b57c5c4d0933f04b161216bb49f888b27ad7

## History
- 1797655065 | CLAIMED | cris-devin-1 | claim; next: prueba: 5 inscritos con semilla 42 dos veces dan el mismo `Acomodo`; lessons shown #22,#20,#13 | Harness: unknown | Model: unknown
- 1797655122 | CLAIMED | cris-devin-1 | checkpoint; next: contrato + push + PR + done (líder) | Harness: unknown | Model: unknown
- 1797655877 | REVIEW | cris-devin-1 | done; PR https://github.com/crisMmolina/Boxing-Manager/pull/235; evidence: core build exit 0; cobertura Sorteo 100 %; smoke exit 0; rojo en SorteoTest.java:150 · red at 40f42d4:     org.opentest4j.AssertionFailedError at SorteoTest.java:150; reviewer: - | Harness: unknown | Model: unknown
- 1797656357 | REVIEW | cris-2 | review; approve; SHA 6ad105cd7c844676f398a7c77b2a54d6857e98c6; reviewer cris-2 (checks green) | Harness: claude-code | Model: claude-opus-5-5
- 1797656373 | REVIEW | cris-devin-1 | heartbeat; lease until 1797742773 | Harness: unknown | Model: unknown
- 1797656607 | INTEGRATED | cris-devin-1 | merge; smoke and Verify PASS (smoke: full); commit 00b0b57c5c4d0933f04b161216bb49f888b27ad7; reviewer cris-2 | Harness: unknown | Model: unknown
