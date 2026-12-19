# worklog/WL-1797656619-cris-devin-1-CORE-014-hack.13UwTh.md · CORE-014

## Live summary
- Done: criterios 1-5 con pruebas; commit 86a5580; build verde, líneas core 98 %
- Decision: IdCombate(ronda desde 1, posicion desde 1 arriba); ganador de (r,p) va a (r+1,(p+1)/2), Roja si p impar; WO automático de origen SISTEMA; votos PAPEL solo reglamento, SISTEMA ganador>=perdedor
- Why: coherente con combate(division,ronda,posicion) y sesión k; votación en vivo puede tener empates de juez o desempate 1:1 por la central
- Failing: test 23 esperaba nombre 'Ronda de 32' (es Dieciseisavos) y listos solo de ronda 1 (L22 y L23 descansan juntos: (2,8) listo); corregidas las pruebas
- Commands: uak red CORE-014; bash .uak/bin/q core/gradlew -p core build
- Next: contrato + push + PR + done (líder)

## History
- 1797656619 | CLAIMED | cris-devin-1 | claim; next: prueba: llave de 5 (un combate preliminar) con WP en el preliminar y DWO en una semifinal da la final con un WO; lessons shown #22,#20,#13 | Harness: unknown | Model: unknown
- 1797656789 | CLAIMED | cris-devin-1 | checkpoint; next: contrato + push + PR + done (líder) | Harness: unknown | Model: unknown
