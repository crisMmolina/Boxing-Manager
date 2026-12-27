# Inventario de pantallas y diálogos (QA-016)

Todas las pantallas, diálogos, hojas, paneles y menús que se pueden abrir en Box Central y Box Juez, con el diseño que tienen **hoy** según su captura (no según sus clases CSS) y la tarea que rediseña cada una que falta. Las recetas están en [`docs/design/v7.md`](../../design/v7.md) §8.

## Cómo se hizo

- Código base: `965a4cd7` (27/12/2026). Datos ficticios y una base nueva en una carpeta temporal.
- Central: a 1280 × 800 y 1100 × 700, en claro y oscuro. Cada diálogo se abrió con su botón o su menú real.
- Juez: a 390 × 844 dp, en claro y oscuro.
- Las capturas quedan en `.uak-shots/QA-016/` (fuera de git). Para repetirlas:

```bash
SIGEBOX_SCREENSHOTS=<carpeta> central/gradlew -p central test --tests '*SondeoPantallas'
SIGEBOX_SCREENSHOTS=<carpeta> android/gradlew -p android :app:testDebugUnitTest --tests '*shots.*'
```

`SondeoPantallas` falla y dice cuál si un diálogo ya no se puede abrir. No corras los dos comandos a la vez en el mismo checkout: comparten `core/build`.

Etiquetas:
- **v7**: sigue la guía en los dos temas.
- **v7 a medias**: la caja, los títulos y los botones son v7, pero los campos (fondo casi negro en oscuro) y el foco (dorado) son anteriores.
- **Anterior**: conserva el diseño v4 o v5: botón principal negro o dorado, tarjetas casi negras en oscuro, títulos en negro. En el juez, letra condensada y fondo crema.

## Resumen

| App | Pantallas y diálogos | v7 | v7 a medias | Anterior |
|---|---|---|---|---|
| Central | 75 | 26 | 29 | 20 |
| Juez | 18 | 14 | 0 | 4 |

## Central

Las capturas se llaman `<captura>-<1280|1100>-<claro|oscuro>.png`.

### Pantallas y paneles

| Pantalla | Cómo se abre | Captura | Hoy | Tarea | Receta |
|---|---|---|---|---|---|
| Carga | Al abrir la app | `carga` | Anterior (guantes) | DSK-140 | 31 |
| Error de carga | La base no abre | `carga-error` | Anterior | DSK-140 | 31 |
| Términos | Primer arranque; Inicio › Términos | `terminos` | Anterior | DSK-136 | 18 |
| Eventos, sin eventos | Inicio | `eventos-vacio` | v7 a medias (5) | Sin tarea | 9 |
| Eventos | Inicio | `eventos` | v7 | — | 9 |
| Nuevo evento | Inicio › Nuevo evento | `nuevo-evento` | Anterior | DSK-137 | 20 |
| Cartelera de un evento anterior | Inicio › Ver cartelera | `cartelera` | Anterior | DSK-137 | 21 |
| Evento sin concentrado | Barra › Evento | `evento-sin-concentrado` | v7 | — | 10 |
| Evento de torneo | Barra › Evento | `evento-torneo` | v7 | — | 10 |
| Evento con cartelera a mano | Barra › Evento | `evento-a-mano` | v7 | — | 10 |
| Evento a mano, todo resuelto | Tras cerrar o saltar sus peleas | `evento-a-mano-terminado` | v7 | — | 10 |
| Evento de torneo, todo resuelto | Tras el último resultado | `evento-torneo-terminado` | v7 | — | 10 |
| Base del evento abierta | Evento › Cambiar | `evento-cambiar-base` | v7 a medias (3) | DSK-137 | 10 |
| Concentrado vacío | Divisiones › Ver concentrado | `concentrado-vacio` | Anterior | DSK-138 | 22 |
| Concentrado con filas | Divisiones › Ver concentrado | `concentrado` | Anterior | DSK-138 | 22 |
| Fila nueva | Concentrado › Agregar fila | `concentrado-fila-nueva` | Anterior | DSK-138 | 22 |
| Corregir fila | Concentrado › ⋯ › Editar | `concentrado-corregir-fila` | Anterior | DSK-138 | 22 |
| Divisiones | Barra › Divisiones | `divisiones` | v7 | — | 14 |
| Más filtros | Divisiones › Más filtros | `divisiones-mas-filtros` | v7 | — | 14 |
| Inscritos de una división | Divisiones › Ver inscritos | `divisiones-inscritos` | v7 | — | 14 |
| Llave sin sortear | Divisiones › Ver llave | `llave-sin-sortear` | v7 | — | 15 |
| Llave sorteada | Llave › Sortear | `llave-sorteada` | v7 | — | 15 |
| Llave bloqueada | Llave › Bloquear sorteo | `llave-bloqueada` | v7 | — | 15 |
| Llave con resultado | Tras capturar un resultado | `llave-con-resultado` | v7 | — | 15 |
| Animación del sorteo | Llave › Sortear | `llave-sorteo-animacion` | v7 a medias (1) | DSK-138 | 23 |
| Sesiones | Barra › Sesiones | `sesiones` | v7 | — | 16 |
| Jueces | Barra › Jueces | `jueces` | v7 a medias (5) | Sin tarea | 11 |
| En vivo, round por abrir | Barra › En vivo | `en-vivo-por-abrir` | v7 a medias (5) | Sin tarea | 12 |
| En vivo, round abierto | En vivo › Abrir round | `en-vivo` | v7 a medias (5) | Sin tarea | 12 |
| En vivo, rounds completos | Tras el último round | `en-vivo-rounds-completos` | v7 a medias (5) | Sin tarea | 12 |
| Resultado por cerrar | Barra › Resultado | `resultado-por-cerrar` | v7 | — | 13 |
| Resultado con la pelea cerrada | Resultado › Cerrar pelea | `resultado-cerrada` | v7 | — | 13 |
| Resultado, evento terminado | Tras el último resultado | `resultado-evento-terminado` | v7 | — | 13 |
| Resultado empatado | Suma igual en las tarjetas | `resultado-empate` | v7 a medias (2) | DSK-139 | 29 |
| Desempate pedido | Resultado › Pedir desempate | `resultado-desempate-pedido` | v7 a medias (2) | DSK-139 | 29 |
| Bitácora | Barra › Bitácora | `bitacora` | Anterior | DSK-136 | 17 |
| Ayuda de conexión (panel) | Barra › Ayuda de conexión | `ayuda` | Anterior | DSK-136 | 19 |

(1) El marco y las tarjetas son v7. Falta que la franja se pinte en el color de su esquina cuando cae cada nombre.
(2) El banner y la tabla son v7. La tarjeta «Empate: los jueces deben elegir ganador» no sigue los componentes de la guía.
(5) Restos del tema anterior en oscuro. Ver «Hallazgos», punto 6.

### Diálogos

Todos usan el mismo modal, así que el foco dorado y los campos anteriores se corrigen una sola vez, en `v7-dialogos.css` (DSK-139). La receta 26 es la base de todos.

| Diálogo | Cómo se abre | Captura | Hoy | Tarea | Receta |
|---|---|---|---|---|---|
| Editar esquinas | Evento a mano › ⋯ | `evento-editar-esquinas` | v7 a medias | DSK-139 | 26 |
| Cambiar rounds y jueces | Evento a mano › ⋯ | `evento-rounds-jueces` | v7 a medias (3) | DSK-139 | 26 |
| Agregar pelea | Evento a mano › Agregar pelea | `evento-agregar-pelea` | v7 a medias | DSK-139 | 26 |
| Quitar fila | Concentrado › ⋯ | `concentrado-quitar-fila` | v7 | — | 26 |
| Crear divisiones | Concentrado › Crear N divisiones | `concentrado-crear-divisiones` | v7 | — | 26 |
| Nueva división | Divisiones › Nueva división | `divisiones-nueva` | v7 a medias | DSK-139 | 26 |
| Renombrar división | Divisiones › ⋯ | `divisiones-renombrar` | v7 a medias | DSK-139 | 26 |
| Agregar inscrito | Divisiones › ⋯ | `divisiones-agregar-inscrito` | v7 a medias | DSK-139 | 26 |
| Unir con otra división | Divisiones › ⋯ | `divisiones-unir` | v7 a medias | DSK-139 | 26 |
| Editar inscrito (Divisiones) | Inscritos › Editar | `divisiones-editar-inscrito` | v7 a medias | DSK-139 | 26 |
| Mover a otra división | Inscritos › ⋯ | `divisiones-mover-inscrito` | v7 a medias | DSK-139 | 26 |
| Dar de baja | Inscritos › ⋯ | `divisiones-dar-de-baja` | v7 | — | 26 |
| Bloquear sorteo | Llave › Bloquear sorteo | `llave-bloquear` | v7 | — | 26 |
| Desbloquear sorteo | Llave › ⋯ | `llave-desbloquear` | v7 a medias | DSK-139 | 26 |
| Mover de lugar | Llave › Mover de lugar | `llave-mover-lugar` | v7 a medias | DSK-138 | 24 |
| Resultado de papel (Llave) | Llave › Capturar resultado de papel | `llave-resultado-papel` | v7 a medias | DSK-138 | 25 |
| Anular resultado | Llave › Anular resultado | `llave-anular-resultado` | v7 a medias | DSK-139 | 26 |
| Editar inscrito (Llave) | Llave › Editar roja o azul | `llave-editar-inscrito` | v7 a medias | DSK-139 | 26 |
| Resultado de papel (Sesiones) | Sesiones › ⋯ | `sesiones-resultado-papel` | v7 a medias (4) | DSK-138 | 25 |
| Mover a otra sesión | Sesiones › ⋯ | `sesiones-mover` | v7 a medias | DSK-139 | 26 |
| Cerrar round sin un juez | En vivo › Cerrar round | `en-vivo-cerrar-sin-juez` | v7 | — | 28 |
| Escribir AVANZAR | Después del anterior | `en-vivo-cerrar-palabra` | v7 a medias | DSK-139 | 28 |
| Aplicar −1 | En vivo › Aplicar −1 | `en-vivo-descuento` | v7 a medias | DSK-139 | 28 |
| Anular descuento | En vivo › Anular | `en-vivo-anular-descuento` | v7 a medias | DSK-139 | 28 |
| Terminar pelea | En vivo › Terminar pelea | `en-vivo-terminar` | v7 a medias | DSK-139 | 27 |
| Confirmar que termina | Después del anterior | `en-vivo-terminar-confirmar` | v7 | — | 28 |
| Pedir desempate | Resultado › Pedir desempate | `resultado-pedir-desempate` | v7 | — | 28 |
| Capturar la elección de un juez | Resultado › Capturar su elección | `resultado-capturar-eleccion` | v7 (6) | DSK-139 | 28 |
| Cerrar pelea | Resultado › Cerrar pelea | `resultado-cerrar-pelea` | v7 | — | 28 |

(3) Los contadores − + son de `Stepper`, que cambia DSK-137.
(4) Ver «Hallazgos», punto 1.
(6) El estilo es v7, pero el texto no cabe y se corta en «como capturada desde». DSK-139 lo corrige con el modal.

### Menús

| Menú | Captura | Hoy | Tarea | Receta |
|---|---|---|---|---|
| ⋯ de una pelea a mano | `evento-menu-pelea` | Anterior en oscuro | DSK-139 | 30 |
| ⋯ de una fila del concentrado | `concentrado-menu-fila` | Anterior en oscuro | DSK-139 | 30 |
| ⋯ de una división | `divisiones-menu-division` | Anterior en oscuro | DSK-139 | 30 |
| ⋯ de un inscrito | `divisiones-menu-inscrito` | Anterior en oscuro | DSK-139 | 30 |
| ⋯ de la llave | `llave-menu` | Anterior en oscuro | DSK-139 | 30 |
| PDF, CSV y Excel del reporte (Evento) | `evento-menu-reporte` | Anterior en oscuro | DSK-139 | 30 |
| PDF, CSV y Excel de la pelea (Resultado) | `resultado-menu-exportar` | Anterior en oscuro | DSK-139 | 30 |
| Roja o Azul de «Capturar su elección» | `resultado-menu-eleccion` | Anterior en oscuro | DSK-139 | 30 |
| ⋯ de una pelea en Sesiones | `sesiones-menu-pelea` | Anterior en oscuro | DSK-139 | 30 |

## Juez

Las capturas se llaman `<captura>-<claro|oscuro>.png`. Solo escanear y arranque salen de `Sondeo`; las demás, de los arneses que ya existían en `shots/`.

| Pantalla | Cuándo aparece | Captura | Hoy | Tarea | Receta |
|---|---|---|---|---|---|
| Arranque | Al abrir la app | `arranque` | Anterior (guantes) | AND-057 | 36 |
| Antes de empezar | Primer arranque | `terminos` | v7 | — | 1 |
| Términos completos (diálogo) | Antes de empezar › Leer los términos | `terminos-completos` | v7 | AND-056 lo comprueba | 35 |
| Unirme | Tras aceptar | `unirme-vacia`, `unirme-completo`, `unirme-no-valido` | v7 | — | 2 |
| Escanear QR | Unirme › Escanear QR | `escanear` | Anterior, con cabecera v7 | AND-056 | 32 |
| Esperando aprobación | Tras Unirme | `esperando` | v7 | — | 3 |
| No aprobado | La mesa rechaza | `esperando-rechazado` | v7 | — | 3 |
| Puntuar | Round abierto | `puntuar-v7-abierto` | v7 | — | 4 |
| Puntuar sin conexión | Se cae la red | `puntuar-v7-sin-conexion` | v7 | — | 4 |
| Tu tarjeta (hoja) | Puntuar › Enviar round | `tu-tarjeta` | v7 | — | 5 |
| Round enviado | Tras enviar | `puntuar-v7-enviado` | v7 | — | 4 |
| Round tardío | Se cerró sin su tarjeta | `tardio-v7-una` | v7 | — | 6 |
| Desempate | La central lo pide | `desempate-v7-roja` | v7 | — | 7 |
| Espera la siguiente pelea | Al terminar la pelea | `siguiente-entregadas` | v7 | — | 8 |
| Terminó tu división | Cambia la división | `fin-division` | v7 | — | 8 |
| El evento terminó | Fin del evento | `fin-evento` | v7 | — | 8 |
| Ayuda de conexión (hoja) | «?» o Cómo reconectar | `hoja`, `hoja-fin` | Anterior | AND-056 | 33 |
| «¿La pelea sigue?» (diálogo) | 10 minutos sin señal | `sigue`, `sigue-pendientes` | Anterior | AND-056 | 34 |

## Hallazgos para el backlog

Ninguna pantalla anterior se queda sin tarea, pero cinco a medias sí (punto 6). Esto necesita decisión o ajuste al plan:

1. **Resultado de papel de Sesiones corta los nombres** («Roja · DORA FICTIC…», «Ningu…»). El diálogo se arma en `SesionesScreen.java`, que no está en los Paths de DSK-138; con solo CSS no alcanza. Falta sumar ese archivo a DSK-138.
2. **La ayuda aplasta En vivo**: con el panel abierto, los botones dicen «CERR…» y «Aplica…» y la leyenda se escribe en vertical, también a 1280 px. Va en la receta 19 (DSK-136).
3. **Bitácora no cabe**: «46 eventos» se escribe en vertical y a 1100 px la columna Detalle queda fuera de la tabla. Va en la receta 17 (DSK-136).
4. **Términos a 1100 × 700**: «Aceptar y continuar» queda cortado abajo. Va en la receta 18 (DSK-136).
5. **Código que la app ya no abre**: la ventana de Resultado (`ResultScreen.show`) y la pantalla de Terminación (`TerminationScreen.register`) no tienen quien las llame en `central/src/main`; de la segunda solo se usa `confirmacion`. No se rediseñan. Conviene una tarea para quitarlas con sus pruebas.
6. **Restos anteriores en pantallas que ya son v7, sin tarea.** Se ven en oscuro: la tarjeta de «Aún no hay eventos» (Eventos), la lista «Red de esta laptop» (Jueces), y el aviso «Juez N sin conexión», las etiquetas «En espera» y «Sin conexión» y el foco dorado del botón principal (En vivo). También la barra de desplazamiento de toda la app, casi negra. Las hojas `v7-inicio.css`, `v7-jueces.css`, `v7-envivo.css` y `app.css` no están en los Paths de DSK-136 a DSK-139: conviene una tarea corta que las cubra antes de QA-017.

## Qué no se capturó

- Los diálogos de Windows para elegir o guardar archivos y el permiso de cámara de Android: los dibuja el sistema.
- El calendario de Fecha y las listas desplegables abiertas: se abren en su propia ventana y el sondeo solo monta los menús de botón. Las recetas 20 y 30 los cubren.
- «La central decide» (jueces divididos en partes iguales) y su confirmación: el evento del sondeo tiene tres jueces. `DesempatePanel` usa ahí la misma tarjeta (receta 29) y las mismas confirmaciones (receta 28).
- El visor de la cámara sale en negro: la máquina de pruebas no tiene cámara.
