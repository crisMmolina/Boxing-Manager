# Spec 012 · Un evento es un torneo: una sola lista de peleas, una sola numeración y una sola bitácora

- Status: draft · Date: 2026-12-21 · Owner: cris · Análisis: `reports/Evento y torneo desconectados.md` (fuera del repo)

## Problem
La spec 011 metió el torneo (concentrado, divisiones, llaves, sesiones) **al lado** del evento, no **dentro**. La central quedó con dos listas de peleas para el mismo evento: la cartelera a mano (`funcion_card`) y los combates del torneo (`combate`). Casi todas las pantallas del evento siguen leyendo solo la cartelera, así que el torneo parece otra app:

1. **Los jueces no pasan a la siguiente pelea del torneo.** `CombateService.pelearEnVivo` crea la pelea sin copiar los lugares ni avisar `NEXT_FIGHT`; cada pelea pide código y aprobación de nuevo. QA-013 no lo vio porque une y aprueba a los jueces en cada pelea.
2. **Tras cerrar una pelea del torneo, Resultado manda a la cartelera** («Sigue con la siguiente pelea en Evento») y su botón arranca la siguiente de la cartelera.
3. **Dos numeraciones:** «Cerrar pelea N» y la Bitácora usan el orden de la cartelera; Sesiones usa su propio número. Las peleas del torneo salen sin número.
4. **La Bitácora no muestra nada del torneo:** lee `event_log`; el torneo escribe en `funcion_log`. Tampoco se filtra por evento.
5. **El avance «N de M», Inicio y el Reporte del evento cuentan solo la cartelera.**
6. **«Nuevo evento» exige «Número de peleas»** y crea peleas falsas en la cartelera.
7. **Evento no muestra el torneo;** «Torneo» y «Sesiones» quedan al final de la barra, debajo de Resultado.
8. **«Pelear en vivo» desde la Llave no lleva a Jueces** (desde Sesiones sí).
9. **No hay botón para desbloquear una llave** (spec 011 §C lo pide; el servicio existe).

## Decisiones de cris (2026-12-21)
- **Todo evento es un torneo.** No hay eventos de cartelera a mano ni eventos mixtos: las peleas del evento salen de sus llaves. (Una pelea estelar o de exhibición es una división de dos inscritos.)
- **Los jueces se unen por división.** Dentro de la misma división, los jueces aprobados pasan solos a la siguiente pelea en vivo. Al cambiar de división, cada teléfono vuelve a Unirse y la mesa aprueba a los jueces de la nueva división.

## Vocabulario
- **Peleas del evento:** los combates del torneo de todas sus divisiones, en el orden de las sesiones (sesión 1, 2, …; dentro de cada sesión, su orden). Es la única lista de peleas del evento.
- **Número de pelea:** el número que Sesiones ya da a cada combate, seguido en todo el evento. Es el único número que se muestra en cualquier pantalla, reporte o bitácora.
- **Siguiente pelea:** la primera pelea del evento, en ese orden, que todavía no tiene resultado ni pelea en vivo y tiene sus dos esquinas.
- **Evento anterior:** un evento creado antes de esta spec, con cartelera a mano y sin concentrado. Se sigue pudiendo abrir y exportar como hoy, solo para consulta.

## Stories
- Como mesa, quiero que el evento sea una sola cosa: subo el concentrado, sorteo, y la siguiente pelea sale sola, en vivo o en papel, sin pensar en dos listas.
- Como juez, quiero quedarme en mi lugar mientras juzgo la misma división, y que el teléfono me diga claramente cuándo terminó mi división y tengo que unirme a otra.
- Como organizador, quiero que el número de pelea sea el mismo en la central, en Sesiones, en la Bitácora y en los reportes.

## Acceptance criteria (EARS)

### A. Una sola lista
- El sistema DEBERÁ leer las peleas del evento de un solo lugar (`PeleasDelEvento`), que junta los combates de todas las divisiones en el orden de las sesiones, con su número, división, esquinas, estado (por pelear, por definir, en vivo, con resultado en vivo, con resultado de papel) y la pelea de SIGEBOX si la tiene.
- Toda pantalla que muestre «la pelea N», «la siguiente pelea» o «N de M» DEBERÁ tomarlo de esa lista: barra lateral, Inicio, Evento, Jueces, En vivo, Resultado, Bitácora y Reporte del evento.
- Para un evento anterior, esa misma lista DEBERÁ devolver su cartelera a mano, con su orden como número, para que las pantallas de consulta no cambien.

### B. Pelear en vivo
- Iniciar la siguiente pelea (desde Evento, Resultado, Sesiones o la Llave) DEBERÁ pasar por un solo camino que crea la pelea con los rounds y jueces del evento.
- CUANDO la pelea en vivo anterior es de la **misma división**, el sistema DEBERÁ copiar sus lugares aprobados a la nueva pelea y avisar `NEXT_FIGHT` a esos teléfonos, como hoy en la cartelera (ADR 0002).
- CUANDO la pelea en vivo anterior es de **otra división**, el sistema NO DEBERÁ copiar lugares; DEBERÁ avisar a los teléfonos de la pelea anterior que su división terminó (`DIVISION_ENDED`), y la nueva pelea DEBERÁ mostrar en Jueces códigos nuevos para cada lugar.
- Los combates capturados en papel no cuentan como pelea en vivo anterior.
- CUANDO se crea la pelea en vivo desde cualquier pantalla, la central DEBERÁ llevar a Jueces.

### C. En el teléfono del juez
- CUANDO llega `DIVISION_ENDED`, el teléfono DEBERÁ entregar lo pendiente de su bandeja, mostrar «Terminó tu división» con el nombre de la división, y volver a Unirse con el nombre y la IP de la central ya escritos, para que el juez solo escriba el código nuevo o escanee el QR.

### D. Resultado
- «Cerrar pelea N» DEBERÁ usar el número de pelea del evento.
- Tras cerrar, Resultado DEBERÁ ofrecer la siguiente pelea del evento: «Iniciar pelea N» si va en vivo, o llevar a Sesiones para capturarla en papel. Con todas las peleas resueltas, DEBERÁ ofrecer el Reporte del evento.

### E. Evento, Nuevo evento y la barra
- «Nuevo evento» DEBERÁ pedir solo nombre, fecha, rounds y jueces del evento; NO DEBERÁ pedir número de peleas ni crear cartelera.
- Evento DEBERÁ ser la puerta del torneo:
  - sin concentrado, «Subir concentrado» como acción principal;
  - con divisiones, su resumen (cuántas, sorteadas, bloqueadas, con campeón);
  - la sesión en curso con su avance;
  - la siguiente pelea con «Iniciar pelea N» o «Capturar en papel».
- La barra lateral DEBERÁ seguir el orden real del evento: **Evento → Divisiones → Sesiones → Jueces → En vivo → Resultado**, con Inicio y Bitácora como enlaces. Concentrado y Llave se abren desde Divisiones. El avance «N de M» cuenta las peleas del evento.

### F. Inicio, Bitácora y Reporte del evento
- Inicio DEBERÁ mostrar cada evento con su estado («Sin empezar», «En curso», «Terminado»), sus divisiones y «N de M peleas», desde la lista del evento.
- La Bitácora DEBERÁ mostrar la bitácora **del evento abierto**: lo de sus peleas (`event_log`) y lo del torneo (`funcion_log`) juntos por hora, cada pelea con «Pelea N · Roja vs Azul», y filtros por pelea, por división y por tipo. Los tipos del torneo llevan su nombre en español (`Labels`).
- El Reporte del evento DEBERÁ listar todas las peleas del evento con número, división, esquinas, ganador, método y la marca «papel», y el campeón de cada división. DEBERÁ poder generarse cuando todas las peleas tienen resultado.

### G. Desbloquear la llave
- La Llave bloqueada DEBERÁ ofrecer «Desbloquear sorteo» con confirmación y motivo obligatorio, solo mientras ningún combate de la división tenga resultado ni pelea en vivo. El desbloqueo queda en la bitácora.
- El aviso de Divisiones con la llave bloqueada DEBERÁ decir dónde desbloquearla.

## Non-functional
- Sin migración destructiva: los eventos anteriores se siguen abriendo. Si hace falta una columna nueva, la migración solo agrega.
- `PeleasDelEvento` responde en < 50 ms para 300 divisiones y 5 000 inscritos (la barra lateral la lee en cada cambio de pantalla).
- Los números de un resultado siguen saliendo solo de `core` (principio 2).

## Out of scope
- Asignar jueces por división desde la central (qué juez va a qué división). Los jueces se unen con el código de su lugar, como hoy.
- Peleas a mano fuera del torneo en eventos nuevos.
- Rehacer el diseño visual de Divisiones, Llave o Sesiones.

## Open questions
- [ ] Si la mesa salta una pelea de otra división en medio (por ejemplo, adelanta una), los jueces de la división anterior vuelven a unirse al regresar. Se toma la regla simple de §B (solo cuenta la pelea en vivo inmediata anterior) · por confirmar con cris en QA-014.
