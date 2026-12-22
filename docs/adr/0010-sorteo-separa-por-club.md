# ADR 0010 · El sorteo separa a los de la misma alcaldía o club
- Status: accepted (cris, 2026-12-22) · Date: 2026-12-22 · Decider: cris · Spec: 011 §C (sorteo) · Relacionado: ADR 0007 (torneos) · principios 2 y 4

## Context
La spec 011 dejó fuera de alcance «Separar por club en el sorteo»: el sorteo copiaba el `RAND()` de `GRAFICA BOX` y acomodaba al azar. Pero a cris le encargaron lo contrario: que los de Venustiano Carranza no se enfrenten entre sí directamente ni en las primeras rondas, y que solo se crucen pronto si no hay otra opción. Lo mismo vale para cualquier alcaldía o club. Cambia cómo se acomoda cada llave nueva, y por eso lleva ADR.

## Decision
- `core` gana `Sorteo.sortear(inscritos, club, semilla)`. El acomodo es determinista: misma lista, mismos clubes y misma semilla dan el mismo acomodo en cualquier máquina.
  - **Partida:** el orden al azar es el de siempre, `sortear(inscritos, semilla)`. Si ningún club se repite, el resultado es idéntico al de antes.
  - **Reparto:** por mitades, como `Llave`. En cada bloque van primero los clubes más grandes, y cada inscrito va a la mitad donde su club tiene menos. Los demás llenan los huecos en el orden del azar. Así, dos del mismo club quedan en mitades opuestas, y hasta cuatro, en cuartos distintos.
  - **Mejora:** se intercambian dos lugares mientras baje el costo. Lo más importante son los cruces del mismo club en la ronda 1, luego en la 2, y así. Al final cuentan las parejas del mismo club que tienen pase directo.
- El club se compara sin mayúsculas, sin acentos y sin espacios de más. Vacío o `null` es «sin club», y esos inscritos no se separan.
- `central` (`TorneoService.sortear`) sortea con el club de `peleador.club`. Mover de lugar a mano (`Sorteo.intercambiar`) no aplica la regla: la mesa puede juntar a dos del mismo club si lo decide.
- `sortear(inscritos, semilla)` no cambia: `SorteoTest` sigue fijando su acomodo.

## Alternatives
- **Solo Venustiano Carranza:** es el caso que se pidió, pero la regla es la misma para cualquier alcaldía, y una lista fija de nombres se rompería con la primera alcaldía nueva.
- **Prohibir los cruces del mismo club:** con 5 de una alcaldía en una llave de 8 no hay acomodo posible; se pidió explícitamente «si no hay opción, que se enfrenten».
- **Volver a sortear hasta que salga bien:** no garantiza el mínimo, y su tiempo depende de la suerte.

## Consequences
- La semilla guardada reproduce el acomodo solo con los mismos clubes. Si después se corrige el club de un inscrito, volver a sortear con la misma semilla puede dar otro acomodo. El acomodo vigente se guarda en `sorteo_log`, así que lo ya sorteado no cambia.
- Las llaves sorteadas antes de este cambio se quedan como están; la regla vale para los sorteos nuevos.
- El club no entra al cálculo del resultado (principio 2) ni sale de la laptop (principio 4).
- Costo: medido en una Mac M-series (22/12), un sorteo de 128 con un tercio de una misma alcaldía tarda unos 1.3 ms. Queda muy por debajo de los 100 ms de la spec 011.
- Rollback: revertir el PR de DSK-117. La central vuelve a llamar a `sortear(inscritos, semilla)`.
