# Plan 011 · Torneos

## Design

```
Evento (funcion) ─┬─ concentrado (filas, revisión)
                  └─ División (rama + categoría + peso) ─ Llave (lugares, semilla, bloqueo)
                                                          └─ Combate (ronda, lugar) ─┬─ pelea en vivo (fight, como hoy)
                                                                                     └─ resultado de papel
Sesión k = combates de la ronda k de todas las divisiones, con orden y número de pelea
```

**`core` (Java 17 puro, paquete nuevo `com.sigebox.core.torneo`).** Todo lo que decide quién pelea con quién y quién avanza es determinista y vive aquí, con pruebas y el gate de cobertura del 80 %.
- `Concentrado`: normaliza las filas (`FilaConcentrado`), las valida (`Observacion`: incompleta, repetida, peso no reconocido) y las agrupa en `ClaveDivision(rama, categoria, peso)`. No lee archivos: recibe filas de texto.
- `Llave.para(n)`: tamaño, lugares de descanso y cruces de la primera ronda. Es una regla general para cualquier N ≥ 1, probada contra las plantillas de `GRAFICA BOX` (de 2 a 25, 32 y 64) como fixtures. Los fixtures solo guardan números de lugar, sin nombres.
- `Sorteo.sortear(inscritos, semilla)`: acomodo al azar reproducible (`SplittableRandom(semilla)` y Fisher–Yates, el equivalente a `RAND()` + `RANK()` de `GRAFICA BOX`). `Sorteo.intercambiar(acomodo, a, b)` para los movimientos a mano.
- `Avance.calcular(llave, acomodo, resultados)`: quién está en cada lugar de cada ronda.
  - Los descansos avanzan solos.
  - Con DWO no avanza nadie, y el rival que espera gana por WO; la regla se aplica hacia arriba.
  - Da el campeón.
  - Recalcula desde cero con los resultados vigentes: sin estado escondido.
- `ResultadoCombate(ganador ROJA|AZUL|NINGUNO, metodo, round?, votos?, origen SISTEMA|PAPEL)`, con `Metodo` WP, RSC, KO, WO, DWO, DSQ, ABD.
- `ResultadoCombate.desde(Resultado, Terminacion)` traduce el resultado de una pelea en vivo (`MotivoTerminacion` KO/KOT → KO, MEDICO/DECISION_TECNICA → RSC, DESCALIFICACION → DSQ, ABANDONO → ABD). Los números siguen saliendo de `ResultCalculator` (principio 2).
- `Sesiones.proponer(divisiones)`:
  - sesión k = ronda k de todas las divisiones;
  - orden por rama, categoría y peso;
  - número de pelea corrido.
  - Respeta los cambios a mano (`orden`/`sesion` fijados) que se le pasen.
- Nombres de ronda contados desde la final: Final, Semifinal, Cuartos, Octavos, Dieciseisavos, «Ronda de 64», «Ronda de 128».

**`central`.**
- `db/`: migración `V5__torneos.sql` y un repositorio por tabla.
- `service/TorneoService` (concentrado → divisiones, sorteo, bloqueo, movimientos) y `service/CombateService` (combate → pelea en vivo, resultado de papel, anulación, avance). Orquestan y llaman a `core`; no deciden cruces ni ganadores.
- `CombateService` escucha el cierre de una pelea (`ResultService`) para alimentar la llave. El bloqueo automático ocurre al **crear** la pelea del primer combate de la división.
- Pantallas nuevas en `ui/torneo/`, una clase por pantalla:
  - `ConcentradoScreen`: subir y revisar;
  - `DivisionesScreen`: lista con estado;
  - `LlaveScreen`: gráfica, sorteo animado, bloqueo y movimientos;
  - `SesionesScreen`;
  - `ResultadoPapelDialog`.
- La gráfica se dibuja con nodos JavaFX (no `Canvas`) para poder animarlos con `ui/theme/Motion` y probarlos con TestFX.
- `export/`: `ReporteSesion`, `ReporteLlave`, `ReporteAvance` (división y evento), en PDF (OpenPDF + `HojaMembretada`) y XLSX (fastexcel).
- Lectura del `.xlsx`: `fastexcel-reader` (hoy solo está en las pruebas) pasa a `implementation`, aprobado por cris. La librería lee en streaming. El tamaño se revisa antes de abrir el archivo (≤ 5 MB) y las filas mientras se leen (≤ 5 000).

**Alternativas descartadas.**
- *Llave y avance en la central:* violaría el principio 2 (el ganador que avanza es un resultado) y no se podría probar sin JavaFX.
- *Copiar las 26 plantillas de `GRAFICA BOX`:* no sirve para N = 26–31 ni para 33 o más, que cris pidió explícitamente.
- *Guardar el avance como estado (quién está en cada lugar):* una corrección obligaría a mutar en cascada. Se guarda solo el acomodo y los resultados, y el avance se calcula.
- *Reusar `funcion_card` para los combates:* la cartelera plana no tiene ronda ni lugar. El combate apunta a `fight` igual que hoy lo hace `funcion_card`.

## Data and migrations
`V5__torneos.sql`, **solo expansión** (no toca V1–V4):
- `concentrado_fila`: funcion_id, fila, nombre, club, rama, categoria, peso, estado (`OK`/`APARTADA`/`DESCARTADA`), observaciones.
- `peleador`: id, funcion_id, nombre, club, rama, categoria, peso, baja.
- `division`: id, funcion_id, rama, categoria, peso, nombre, orden.
- `llave`: division_id, tamano, semilla, numero_sorteo, bloqueada, bloqueada_ms, motivo_bloqueo.
- `llave_lugar`: division_id, lugar, peleador_id.
- `sorteo_log`: division_id, numero, semilla, time_ms.
- `combate`: id, division_id, ronda, posicion, sesion, orden, numero, fight_id NULL → fight, fijado_a_mano.
- `resultado_papel`: id, combate_id, ganador, metodo, round, votos, totales_json, arbitros_json, capturado_ms, anulado, motivo_anulacion, anulado_ms.

La bitácora va en `funcion_log` (ya existe) con tipos nuevos (`CONCENTRADO_*`, `SORTEO`, `LLAVE_BLOQUEADA`, `LUGAR_MOVIDO`, `RESULTADO_PAPEL`, `RESULTADO_ANULADO`, `SESION_*`) y sus etiquetas en `ui/Labels`.

Rollback: los eventos de cartelera plana no leen estas tablas, así que una versión anterior de la central abre la base y las ignora. No hay fase de contracción.

## Contracts
- **Protocolo v1:** sin cambios. El teléfono recibe una pelea como hoy, con los nombres del combate en las esquinas.
- **API de `core`, nueva (`com.sigebox.core.torneo`):** `Concentrado`, `Llave`, `Sorteo`, `Avance`, `ResultadoCombate`, `Sesiones`. Las consume solo la central. Antes de empujar va un mensaje de contrato a `impact:` (ADR 0001/0003).
- **Dependencia:** `org.dhatim:fastexcel-reader:0.20.2` en `central` `implementation` (licencia Apache-2.0, misma versión que el escritor). Se registra con `uak decision` (aprobado por cris el 2026-12-18).

## Threat model (STRIDE)
El sistema solo funciona en local, pero hay datos personales de menores y resultados que deciden quién avanza.

| Threat | Vector | Mitigation | Test |
|---|---|---|---|
| Spoofing | alguien captura un resultado de papel como si fuera la mesa | la central no tiene cuentas: cada captura y anulación queda en la bitácora con hora; el resultado en vivo sigue firmado por los teléfonos | bitácora en `CombateServiceTest` |
| Tampering | re-sortear tras ver la llave, o cambiar un resultado sin dejar rastro | bloqueo al pulsar el botón o al crear la pelea del primer combate; cada sorteo se guarda con semilla y número; los movimientos y anulaciones exigen motivo y nunca borran | `TorneoServiceTest`, `CombateServiceTest` |
| Repudiation | «ese sorteo no fue el que salió» | la semilla guardada reproduce el acomodo exacto | `SorteoTest` (misma semilla = mismo acomodo) |
| Information disclosure | nombres de menores fuera de la laptop | sin red externa (principio 4); fixtures inventados en el repo; nada del concentrado en logs de consola | revisión del PR; prueba de que el log de import no imprime nombres |
| Denial of service | `.xlsx` gigante o zip bomb en la importación | tamaño ≤ 5 MB antes de abrir, ≤ 5 000 filas mientras se lee (streaming) y error claro | `ConcentradoImportTest` |
| Elevation of privilege | — | sin cambios de permisos ni red | — |

## Observability
- Todo en la bitácora del evento (pantalla Bitácora), sin nombres en la salida de consola.
- El reporte del evento cuenta los combates en papel, en vivo, WO y DWO.

## Rollout and rollback
- Sin bandera. «Torneo» es una sección nueva del evento, y un evento sin concentrado se ve igual que hoy.
- Pasa a uso real después de QA-013: el escenario de extremo a extremo con un concentrado inventado de más de 200 inscritos, sorteo, resultados mezclados (vivo con `judge-sim`, papel, WO y DWO) y el reporte de la sesión.
- Rollback: instalar la versión anterior. Las tablas nuevas se ignoran.

## Cost
$0: todo es local. Una dependencia nueva de ~100 KB en el instalador.

## Tasks
Seis fases. Cada fase deja algo usable y su propio Verify:
1. **Concentrado y divisiones:** CORE-011, DSK-074, DSK-075, DSN-009, DSK-076.
2. **Llave para cualquier N, sin sortear:** CORE-012, DSK-077.
3. **Sorteo animado, bloqueo y movimientos:** CORE-013, DSK-078, DSK-079.
4. **Resultados (vivo y papel) y avance:** CORE-014, DSK-080, DSK-081.
5. **Sesiones y su reporte:** CORE-015, DSK-082, DSK-083.
6. **Exportaciones de llave y avance, y prueba de extremo a extremo:** DSK-084, QA-013.

Sin dependencias entre sí, pueden arrancar en paralelo: CORE-011, CORE-012, DSK-074 y DSN-009.

Todas empiezan con una prueba (`uak red`). Las de UI terminan con capturas y design-critic.
