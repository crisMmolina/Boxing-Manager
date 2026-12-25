# Spec 014 · Correcciones tras usar el evento completo

- Status: draft · Date: 2026-12-25 · Owner: cris

## Problem
Al probar un evento de principio a fin salieron once puntos. Lo que hoy hace el código, punto por punto:

| # | Punto | Hoy |
|---|---|---|
| 1 | Corregir datos de un inscrito | «Editar» (nombre y club) ya existe en Divisiones ⋯ › Ver inscritos ⋯, también con la llave bloqueada. Está escondido y no está en la Llave ni se puede editar en el concentrado más allá de una fila. |
| 2 | Agregar y quitar inscritos | «Agregar inscrito» se desactiva con la llave bloqueada. «Dar de baja» solo marca la baja: la llave sigue mostrando al inscrito. En el concentrado no se agregan ni se quitan filas. |
| 3 | Escoger la pelea en vivo | Sesiones y Llave ya ofrecen «Pelear en vivo» por combate. Evento, En vivo y Resultado solo ofrecen la siguiente en orden. Una pelea iniciada por error no se puede cambiar. |
| 4 | Pantallas sin rediseño | v7 (docs/design/v7.md, línea 13) excluyó a propósito Concentrado, sorteo, Bitácora, Terminación y los diálogos fuera de las referencias. |
| 5 | Cierre de pelea | Al cerrar se abre una ventana aparte sin ganador, encima del paso Resultado, que sí lo muestra. |
| 6 | Descuentos en el total | El total guardado **sí** los resta. La tabla muestra cada round ya descontado **y además** la columna DESC., así que la cuenta parece no cuadrar. |
| 7 y 11 | Logo | Ring v7. El arranque de la central aún usa los guantes anteriores; no hay ícono de ventana ni de instalador. |
| 8 | Sesiones | La sesión k ya reúne la ronda k de todas las divisiones sorteadas (spec 011 §E). La pantalla no lo explica. |
| 9 | Varios eventos | El evento de trabajo es siempre el más nuevo; los anteriores solo se consultan. |
| 10 | Respaldo | No hay. |

## Stories
- Como mesa, quiero corregir, agregar y quitar peleadores en cualquier momento en que no se altere un resultado ya dado.
- Como mesa, quiero escoger qué pelea sale en vivo y cambiarla si me equivoqué antes de que empiece.
- Como organizador, quiero pasar de un evento a otro y continuar cada uno, y guardar un respaldo.
- Como público, quiero ver quién ganó al cerrar la pelea, en la misma pantalla.

## Acceptance criteria (EARS)

### A. Resultado
- La tabla y las exportaciones DEBERÁN mostrar cada round como lo calificó el juez, el descuento y el total, de modo que suma de rounds − DESC. = TOTAL. El cálculo de `core` no cambia.
- Al cerrar o terminar una pelea, la central DEBERÁ quedarse en Resultado, con el banner del ganador, sin abrir otra ventana.

### B. Inscritos (cambia la spec 011 §C; reglas propuestas que cris vio antes de pedir que se subiera el plan, 25/12)
- Nombre y club DEBERÁN poder corregirse siempre. Una pelea creada y sin rounds abiertos toma el nombre nuevo; una cerrada no cambia.
- Sin sorteo: se agrega y se quita libremente.
- Sorteada sin bloquear: agregar o quitar DEBERÁ avisar que hay que volver a sortear.
- Bloqueada: se agrega solo en un lugar libre (descanso) cuyo combate no tenga resultado ni pelea en vivo, con motivo. Sin lugar libre, hay que desbloquear (solo posible sin resultados).
- Bloqueada: al quitar a un inscrito sin resultado, su lugar queda libre y el rival avanza, con motivo. Quien ya tiene un resultado no se quita.
- Todo cambio queda en la bitácora.

### C. Pelea en vivo
- Evento, En vivo (sin pelea activa) y Resultado DEBERÁN permitir escoger cualquier combate «por pelear» de una división sorteada. La siguiente en orden sigue siendo la opción por defecto.
- Sigue habiendo una sola pelea en vivo a la vez.
- Una pelea creada sin ningún round abierto DEBERÁ poder cambiarse por otra.

### D. Eventos y respaldo
- La mesa DEBERÁ poder abrir cualquier evento y continuarlo; toda la app sigue al evento abierto, también tras reiniciar. Esto reemplaza la regla de la spec 012 de que un evento anterior (cartelera a mano) es solo de consulta.
- Con una pelea sin cerrar no se cambia de evento.
- La mesa DEBERÁ poder guardar un respaldo de toda la base (todos los eventos) en el archivo que elija.
- Restaurar un respaldo reemplaza la base, guardando antes una copia de la actual.

### E. Diseño y marca
- Toda pantalla y diálogo alcanzable de ambas apps DEBERÁ seguir la guía v7.
- El logo nuevo lo elige una persona entre opciones de careta y de ring, y DEBERÁ quedar en todos los lugares donde hoy sale la marca.

## Out of scope
- Dos peleas en vivo al mismo tiempo (dos eventos abiertos a la vez en la misma laptop).
- Respaldo automático o en la nube (principio 4).
- Exportar o importar un solo evento de una base a otra.
