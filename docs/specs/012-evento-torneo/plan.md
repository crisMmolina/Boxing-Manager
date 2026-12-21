# Plan 012 · Un evento es un torneo

## Design
- **`service/PeleasDelEvento`** (nuevo, central): lectura sin estado sobre `SesionService.sesiones(evento)`. Da `List<PeleaDelEvento>` con número, sesión, división, esquinas, estado, `peleaId` y si es papel; más `siguiente()`, `progreso()` («N de M») y `numero(peleaId)`. Para un evento sin divisiones y con `funcion_card`, devuelve la cartelera (modo consulta).
- **Un solo camino en vivo:** `CombateService.pelearEnVivo` decide si copiar lugares: busca la última pelea en vivo del evento (por `combate.pelea_id`, la creada más reciente) y, si es de la misma división, copia sus lugares aprobados como `FuncionService.copiarLugares` y llama `alSiguiente` → `JudgeHub.nextFight`. Si es de otra división, llama `JudgeHub.divisionTerminada(peleaAnterior, nombreDivision)`. `copiarLugares` sale de `FuncionService` a un ayudante compartido para no duplicarlo.
- **Protocolo:** mensaje nuevo `DIVISION_ENDED { v, type, id, fightId, division }`, de la central al teléfono (ADR 0008). No cambia ningún mensaje existente.
- **Teléfono:** `FightEndFlow` trata `DIVISION_ENDED` como `EVENT_ENDED` (vacía la bandeja, borra la sesión), pero muestra «Terminó tu división» y vuelve a Unirse con nombre e IP guardados.
- **Pantallas:** todas cambian `FuncionService.cartelera(...)` por `PeleasDelEvento`. `FuncionFlow.start()` llama a `PeleasDelEvento.siguiente()` y al camino en vivo; para eventos anteriores sigue con `FuncionService.siguiente`.
- **Bitácora:** `LogQuery` une `event_log` de las peleas del evento (las de `funcion_card` y las de `combate.pelea_id`) con `funcion_log` del evento, ordenadas por hora.

## Data and migrations
- Ninguna tabla nueva. `combate.pelea_id` ya liga el combate con su pelea; `funcion_card` deja de llenarse en eventos nuevos.
- Si hace falta saber la división de una pelea desde `fight`, se lee por `combate.pelea_id` (índice ya existente o uno nuevo en `V6`, solo aditivo).

## Contracts
- **CORE-017:** `division_ended.schema.json` + record `DivisionEnded` + fixture `demo_data/mensajes/DIVISION_ENDED.json`. Mensaje de contrato a `impact:CORE-017` antes de empujar (consumen DSK-090 y AND-043).
- **DSK-088:** `PeleasDelEvento` es el contrato de lectura de todas las pantallas del evento.

## Threat model (STRIDE)
- **Spoofing/Tampering:** `DIVISION_ENDED` solo va de la central al teléfono; la central rechaza uno entrante como hoy rechaza `NEXT_FIGHT` (`JudgeHub.java:314`). Un `DIVISION_ENDED` falso solo haría que un juez vuelva a Unirse: sin pérdida, porque la bandeja se vacía antes.
- **Information disclosure:** la Bitácora del evento muestra nombres de inscritos (menores): sigue solo en la laptop (principio 4); no hay export nuevo de bitácora.
- Sin cambios de autenticación: copiar lugares reusa la aprobación por huella de ADR 0004.

## Observability
- `NEXT_FIGHT_SENT` y `DIVISION_ENDED_SENT` en `event_log` por teléfono; `COMBATE_EN_VIVO` en `funcion_log` con «misma división» o «cambio de división».

## Rollout and rollback
- Las apps se instalan juntas (la central y el APK con `DIVISION_ENDED`). Un teléfono viejo rechaza el tipo desconocido (`Messages.decode` estricto) y se queda en «Espera la siguiente pelea»; por eso el runbook pide reinstalar ambos.
- Revertir: la lista es una lectura; volver atrás deja los datos intactos.

## Cost
Sin dependencias ni servicios nuevos.

## Tasks
Cuatro fases:
1. **La lista y el contrato:** DSK-088 (lista), CORE-017 (mensaje). En paralelo, sin dependencias: DSK-097 (desbloquear).
2. **Los jueces siguen la división:** DSK-090 (hub), AND-043 (teléfono), DSK-089 (un solo camino en vivo).
3. **Las pantallas leen la lista:** DSK-091 (Resultado), DSK-092 (Nuevo evento y Evento), DSK-093 (barra), DSK-094 (Inicio), DSK-095 (Bitácora), DSK-096 (Reporte del evento), DSK-098 (Llave → Jueces).
4. **Amarre:** QA-014, un evento de punta a punta.

Tocan `App.java`: DSK-089, DSK-092, DSK-093 y DSK-098; van encadenadas por `Depends on`. Varias cambian pruebas existentes de la cartelera (`NavTest`, `InicioTest`, `FuncionV5Test`, `ResultStepScreenTest`, `LogNombresTest`, `ReporteDelEventoTest`): cada tarea lo dice y pide a cris `allow --tests` antes de tocarlas.
