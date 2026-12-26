# ADR 0011 · El evento abierto se guarda
- Status: proposed (falta que cris lo acepte) · Date: 2026-12-25 · Decider: cris · Spec: 014 §D · Relacionado: ADR 0007 (torneos) · reemplaza la regla de la spec 012 de que un evento anterior es solo de consulta

## Context
La central trabajaba siempre con el evento más nuevo: Evento, Sesiones, Resultado, Bitácora y el reporte lo calculaban con `ORDER BY created_ms DESC`. Con dos eventos a medias, crear el segundo dejaba al primero sin manera de continuarlo. cris pidió poder cambiar de evento y seguir cualquiera.

## Decision
- La migración `V6` agrega la tabla `evento_abierto`, de una sola fila, con el id del evento. Es solo de expansión: no toca V1–V5.
- `FuncionRepository.abierto()` es la única lectura. Sin fila, el abierto es el más nuevo; así una base anterior abre igual que antes.
- Crear un evento lo deja abierto, en la misma transacción.
- `FuncionService.abrir(id)` cambia de evento. Se rechaza si hay una pelea sin cerrar, sea de un evento o suelta, porque la central lleva una pelea activa a la vez en toda la base (`PeleaRepository.findActive`). El cambio no se anota en la Bitácora: no altera ningún resultado.
- Los jueces no cambian de evento: cada pelea copia sus lugares solo de peleas del mismo evento, como ya hacían `FuncionService.siguiente` y `CombateService.pelearEnVivo`.

## Alternatives
- **Guardarlo en memoria:** se pierde al reiniciar, justo cuando más importa volver al mismo evento.
- **Una columna `abierto` en `funcion`:** permite dos eventos abiertos por error; la tabla de una fila no.
- **Una base por evento:** separa bien los datos, pero obliga a cambiar de archivo con el servidor de jueces en marcha. Es un cambio mayor para el mismo resultado.

## Consequences
- Crear un evento con una pelea abierta sigue permitido, como antes: el nuevo queda abierto y la pelea activa se cierra normalmente. Para volver al otro evento hay que cerrarla.
- La versión anterior de la app abre una base con `V6`: ignora la tabla y trabaja con el evento más nuevo. Si crea un evento, no lo marca como abierto, y al volver a esta versión sigue abierto el que lo estaba.
- Rollback: instalar la versión anterior. No hay que tocar la base ni se pierde ningún dato.
