# Barrido final: logo y diseño v7 (QA-017)

Repite el sondeo de [QA-016](pantallas.md) después de DSK-136 a DSK-141, AND-056 y AND-057, para saber si queda alguna pantalla con el diseño o el logo anterior.

**Resultado:** ninguna pantalla conserva el diseño anterior. La careta es el logo en las dos apps, los PDF, los Excel, el ícono y el instalador. Quedan diez detalles (D1 a D10); solo D1 deja una pantalla a medias. Van en una tarea de seguimiento, DSK-150.

## Resumen

| App | Pantallas y diálogos | v7 | v7 a medias | Anterior | En QA-016 (v7 / a medias / anterior) |
|---|---|---|---|---|---|
| Central | 75 | 74 | 1 | 0 | 26 / 29 / 20 |
| Juez | 18 | 18 | 0 | 0 | 14 / 0 / 4 |

## Cómo se hizo

- **Código base:** `e8e50144` (28/12/2026). Datos ficticios y una base nueva en una carpeta temporal.
- **Central:** el sondeo completo se repitió. Las 75 pantallas y diálogos se abrieron con su botón o menú real, a 1280 × 800 y 1100 × 700, en claro y oscuro: 300 capturas. A 1100 × 700 se miraron todas; a 1280 × 800, todas las pantallas y paneles y una muestra de los diálogos.
- **Juez:** el sondeo **no se pudo repetir** en esta laptop. El Control de aplicaciones de Windows bloquea la biblioteca nativa de Robolectric (`UnsatisfiedLinkError` en 79 de 80 pruebas) y esa protección no se tocó. Se usaron las capturas del 27/12; ver «Juez».
- **Logo:** `MarcaEnArchivosTest`, `MarcaNuevaTest`, `MarcaV7Test` y `BoxCentralBrandTest`, más la vista de cada archivo que generan.

```bash
SIGEBOX_SCREENSHOTS=<carpeta> central/gradlew -p central test --tests '*SondeoPantallas'
SIGEBOX_SCREENSHOTS=<carpeta> central/gradlew -p central test --tests '*MarcaEnArchivosTest' --tests '*MarcaNuevaTest' --tests '*MarcaV7Test' --tests '*BoxCentralBrandTest'
```

Las capturas quedan en `.uak-shots/QA-017/` (fuera de git): `central/` y `logo/`.

## Logo

| Dónde | Qué se revisó | Resultado |
|---|---|---|
| Barra de la central | Todas las capturas con barra, claro y oscuro | Careta |
| Pantalla de carga y su error | `carga`, `carga-error` | Careta |
| Ícono de la ventana | `MarcaNuevaTest` | Careta |
| Instalador de Windows | `central/packaging/box-central.ico`, 7 tamaños de 16 a 256 px. No se generó un instalador nuevo | Careta |
| PDF: pelea, evento (dos reportes), avance del evento, llave y sesión (dos reportes) | Los 7 archivos: encabezado y marca de agua | Careta |
| Excel: evento, avance del evento, avance de división, llave, llave con un inscrito y sesión | La imagen incrustada en los 6 archivos | Careta |
| Juez: arranque, barra e ícono | Capturas de AND-057, claro y oscuro | Careta |

`MarcaNuevaTest.noQuedanLosGuantesNiElRing` comprueba que los dibujos anteriores ya no estén en la central.

## Central

Las capturas se llaman `<captura>-<1280|1100>-<claro|oscuro>.png`. Cómo se abre cada pantalla está en [pantallas.md](pantallas.md).

### Pantallas y paneles

| Pantalla | Captura | En QA-016 | Hoy |
|---|---|---|---|
| Carga | `carga` | Anterior (guantes) | v7 |
| Error de carga | `carga-error` | Anterior | v7 |
| Términos | `terminos` | Anterior | v7 |
| Eventos, sin eventos | `eventos-vacio` | v7 a medias | v7 |
| Eventos | `eventos` | v7 | v7 |
| Nuevo evento | `nuevo-evento` | Anterior | v7 |
| Cartelera de un evento anterior | `cartelera` | Anterior | v7 |
| Evento sin concentrado | `evento-sin-concentrado` | v7 | v7 |
| Evento de torneo | `evento-torneo` | v7 | v7 |
| Evento con cartelera a mano | `evento-a-mano` | v7 | v7 |
| Evento a mano, todo resuelto | `evento-a-mano-terminado` | v7 | v7 (D2) |
| Evento de torneo, todo resuelto | `evento-torneo-terminado` | v7 | v7 |
| Base del evento abierta | `evento-cambiar-base` | v7 a medias | v7 a medias (D1) |
| Concentrado vacío | `concentrado-vacio` | Anterior | v7 |
| Concentrado con filas | `concentrado` | Anterior | v7 (D7) |
| Fila nueva | `concentrado-fila-nueva` | Anterior | v7 |
| Corregir fila | `concentrado-corregir-fila` | Anterior | v7 |
| Divisiones | `divisiones` | v7 | v7 |
| Más filtros | `divisiones-mas-filtros` | v7 | v7 (D10) |
| Inscritos de una división | `divisiones-inscritos` | v7 | v7 |
| Llave sin sortear | `llave-sin-sortear` | v7 | v7 (D2, D4, D5) |
| Llave sorteada | `llave-sorteada` | v7 | v7 (D2, D4, D10) |
| Llave bloqueada | `llave-bloqueada` | v7 | v7 (D4, D9, D10) |
| Llave con resultado | `llave-con-resultado` | v7 | v7 (D4, D9, D10) |
| Animación del sorteo | `llave-sorteo-animacion` | v7 a medias | v7 (D9) |
| Sesiones | `sesiones` | v7 | v7 |
| Jueces | `jueces` | v7 a medias | v7 |
| En vivo, round por abrir | `en-vivo-por-abrir` | v7 a medias | v7 |
| En vivo, round abierto | `en-vivo` | v7 a medias | v7 |
| En vivo, rounds completos | `en-vivo-rounds-completos` | v7 a medias | v7 |
| Resultado por cerrar | `resultado-por-cerrar` | v7 | v7 (D6) |
| Resultado con la pelea cerrada | `resultado-cerrada` | v7 | v7 (D6) |
| Resultado, evento terminado | `resultado-evento-terminado` | v7 | v7 (D2, D6) |
| Resultado empatado | `resultado-empate` | v7 a medias | v7 (D6) |
| Desempate pedido | `resultado-desempate-pedido` | v7 a medias | v7 (D6) |
| Bitácora | `bitacora` | Anterior | v7 (D7) |
| Ayuda de conexión (panel) | `ayuda` | Anterior | v7 |

### Diálogos

| Pantalla | Captura | En QA-016 | Hoy |
|---|---|---|---|
| Editar esquinas | `evento-editar-esquinas` | v7 a medias | v7 |
| Cambiar rounds y jueces | `evento-rounds-jueces` | v7 a medias | v7 |
| Agregar pelea | `evento-agregar-pelea` | v7 a medias | v7 |
| Quitar fila | `concentrado-quitar-fila` | v7 | v7 |
| Crear divisiones | `concentrado-crear-divisiones` | v7 | v7 |
| Nueva división | `divisiones-nueva` | v7 a medias | v7 |
| Renombrar división | `divisiones-renombrar` | v7 a medias | v7 |
| Agregar inscrito | `divisiones-agregar-inscrito` | v7 a medias | v7 |
| Unir con otra división | `divisiones-unir` | v7 a medias | v7 |
| Editar inscrito (Divisiones) | `divisiones-editar-inscrito` | v7 a medias | v7 |
| Mover a otra división | `divisiones-mover-inscrito` | v7 a medias | v7 |
| Dar de baja | `divisiones-dar-de-baja` | v7 | v7 |
| Bloquear sorteo | `llave-bloquear` | v7 | v7 |
| Desbloquear sorteo | `llave-desbloquear` | v7 a medias | v7 |
| Mover de lugar | `llave-mover-lugar` | v7 a medias | v7 |
| Resultado de papel (Llave) | `llave-resultado-papel` | v7 a medias | v7 |
| Anular resultado | `llave-anular-resultado` | v7 a medias | v7 |
| Editar inscrito (Llave) | `llave-editar-inscrito` | v7 a medias | v7 |
| Resultado de papel (Sesiones) | `sesiones-resultado-papel` | v7 a medias | v7 |
| Mover a otra sesión | `sesiones-mover` | v7 a medias | v7 |
| Cerrar round sin un juez | `en-vivo-cerrar-sin-juez` | v7 | v7 (D8) |
| Escribir AVANZAR | `en-vivo-cerrar-palabra` | v7 a medias | v7 |
| Aplicar −1 | `en-vivo-descuento` | v7 a medias | v7 |
| Anular descuento | `en-vivo-anular-descuento` | v7 a medias | v7 |
| Terminar pelea | `en-vivo-terminar` | v7 a medias | v7 |
| Confirmar que termina | `en-vivo-terminar-confirmar` | v7 | v7 |
| Pedir desempate | `resultado-pedir-desempate` | v7 | v7 |
| Capturar la elección de un juez | `resultado-capturar-eleccion` | v7 | v7 |
| Cerrar pelea | `resultado-cerrar-pelea` | v7 | v7 |

### Menús

| Pantalla | Captura | En QA-016 | Hoy |
|---|---|---|---|
| ⋯ de una pelea a mano | `evento-menu-pelea` | Anterior en oscuro | v7 (D3) |
| ⋯ de una fila del concentrado | `concentrado-menu-fila` | Anterior en oscuro | v7 (D3) |
| ⋯ de una división | `divisiones-menu-division` | Anterior en oscuro | v7 (D3) |
| ⋯ de un inscrito | `divisiones-menu-inscrito` | Anterior en oscuro | v7 (D3) |
| ⋯ de la llave | `llave-menu` | Anterior en oscuro | v7 (D3, D9, D10) |
| PDF, CSV y Excel del reporte (Evento) | `evento-menu-reporte` | Anterior en oscuro | v7 (D2) |
| PDF, CSV y Excel de la pelea (Resultado) | `resultado-menu-exportar` | Anterior en oscuro | v7 |
| Roja o Azul de «Capturar su elección» | `resultado-menu-eleccion` | Anterior en oscuro | v7 |
| ⋯ de una pelea en Sesiones | `sesiones-menu-pelea` | Anterior en oscuro | v7 (D3) |

### Pantallas nuevas desde QA-016

No están en el sondeo, así que no cuentan en el resumen. Todas son v7 en los dos temas.

| Pantalla | Captura | De dónde sale |
|---|---|---|
| Escoger otra pelea (lista, búsqueda, vacía) | `logo/dialogo-escoger-*`, `logo/lista-*` | `ElegirPeleaTest`, repetida hoy |
| Cambiar de división | `logo/dialogo-aviso-*` | `ElegirPeleaTest`, repetida hoy |
| En vivo sin pelea activa | `logo/en-vivo-sin-pelea-*` | `ElegirPeleaTest`, repetida hoy |
| Restaurar respaldo: confirmación, en curso, éxito y rechazos | `logo/01-*` a `logo/08-*` | `RestaurarAppTest`, repetida hoy |
| Calendario de Fecha | `calendario-*` | Capturas de DSK-137, 27/12 |
| Lista desplegable abierta | `lista-esquina-*` | Capturas de DSK-139 |

## Juez

Entre QA-016 y hoy, en `android/app/src/main` solo entraron AND-056, AND-057 y AND-058. Las capturas de esas tareas muestran lo que cambiaron. Las pantallas que no tocaron salen de QA-016: su contenido sigue igual, pero su barra todavía muestra el logo anterior, porque son previas a AND-057. La barra con la careta se comprobó aparte, en las capturas de AND-057.

| Pantalla | Captura | Fuente | En QA-016 | Hoy |
|---|---|---|---|---|
| Arranque | `arranque` | AND-057 | Anterior | v7 |
| Antes de empezar | `terminos` | AND-056 | v7 | v7 |
| Términos completos | `terminos-completos` | AND-056 | v7 | v7 |
| Unirme | `unirme-*` | QA-016 | v7 | v7 |
| Escanear QR | `escanear` | AND-056 | Anterior | v7 |
| Esperando aprobación | `esperando` | QA-016 | v7 | v7 |
| No aprobado | `esperando-rechazado` | QA-016 | v7 | v7 |
| Puntuar | `puntuar-v7-abierto` | QA-016 | v7 | v7 |
| Puntuar sin conexión | `puntuar-v7-sin-conexion` | QA-016 | v7 | v7 |
| Tu tarjeta | `tu-tarjeta` | QA-016 | v7 | v7 |
| Round enviado | `puntuar-v7-enviado` | QA-016 | v7 | v7 |
| Round tardío | `tardio-v7-una` | QA-016 | v7 | v7 |
| Desempate | `desempate-v7-roja` | QA-016 | v7 | v7 |
| Espera la siguiente pelea | `siguiente-entregadas` | QA-016 | v7 | v7 |
| Terminó tu división | `fin-division` | QA-016 | v7 | v7 |
| El evento terminó | `fin-evento` | QA-016 | v7 | v7 |
| Ayuda de conexión | `hoja`, `hoja-fin` | AND-056 | Anterior | v7 |
| «¿La pelea sigue?» | `sigue`, `sigue-pendientes` | AND-056 | Anterior | v7 |

## Descuadres

Ninguno impide usar la app. Todos van en **DSK-150 · Detalles que dejó el barrido final**.

| # | Qué se ve | Captura | Dónde |
|---|---|---|---|
| D1 | Los contadores − + de «Base del evento» siguen con el diseño anterior: caja gris, casi negra en oscuro | `evento-cambiar-base-1100-oscuro` | `FuncionScreen.java:245`; el estilo v7 solo cubre Nuevo evento y los diálogos |
| D2 | En oscuro, el ícono de los botones marino sale casi negro y no se distingue: «Reporte del evento», «Sortear» y «Bloquear sorteo» | `llave-sorteada-1100-oscuro`, `llave-sin-sortear-1100-oscuro`, `evento-a-mano-terminado-1100-oscuro`, `resultado-evento-terminado-1100-oscuro` | `app.css:709` pinta `-sg-on-primary`, que en oscuro es `#111110` |
| D3 | En oscuro, el botón ⋯ con su menú abierto (o con el cursor encima) tiene fondo casi negro | `concentrado-menu-fila-1100-oscuro`, `sesiones-menu-pelea-1100-oscuro` | `app.css:783`, `-sg-surface-2` |
| D4 | La llave no aprovecha la tarjeta: a 1280 × 800 en claro, la última fila sale cortada aunque sobra espacio debajo | `llave-bloqueada-1280-claro` | `LlaveScreen.lienzo` |
| D5 | Antes de sortear, debajo de la llave queda una franja vacía: la barra del combate seleccionado, sin combate | `llave-sin-sortear-1100-claro` | `LlaveScreen`, barra del combate seleccionado |
| D6 | El nombre del juez se corta («Juez 2 · Jue…») aunque la tabla tiene espacio, también a 1280 px | `resultado-cerrada-1280-claro` | `ResultTable.java:99` |
| D7 | A 1100 px se cortan textos: el encabezado «CATEGO…» en Concentrado, y la pelea y el detalle en Bitácora (el detalle también a 1280) | `concentrado-1100-claro`, `bitacora-1100-claro` | Anchos de columna de cada tabla |
| D8 | «Falta la tarjeta de el juez 3»: debe decir «del juez 3» | `en-vivo-cerrar-sin-juez-1100-claro` | `RoundsScreen.cierreSinJueces` |
| D9 | A 1100 px, la barra «Combate seleccionado» corta los nombres de los peleadores («CARLA FICTICIA VS ELENA…»). El nombre completo solo sale al dejar el cursor encima | `llave-bloqueada-1100-claro`, `llave-con-resultado-1100-oscuro`, `llave-menu-1100-oscuro` | `LlaveScreen.llenarBarra` |
| D10 | A 1100 px se cortan textos de apoyo: la línea del bloqueo («la mesa pulsó «…») y la semilla del sorteo en la Llave, y el texto de ayuda del buscador en Divisiones con «Más filtros». El título de la Llave baja a dos o tres renglones | `llave-bloqueada-1100-claro`, `llave-sorteada-1100-claro`, `divisiones-mas-filtros-1100-claro` | Encabezado de `LlaveScreen`; buscador de Divisiones |

El código sin uso que señaló QA-016 (`ResultScreen.show` y `TerminationScreen.register`) sigue ahí. No se ve en la app, así que no cuenta como descuadre. Quitarlo toca pruebas existentes: se decide aparte.

Los hallazgos 1 a 4 y 6 de QA-016 ya no se ven en las capturas de hoy, salvo lo que se corta en Bitácora (D7).

Los fondos de los diálogos se abren sobre estas mismas pantallas, así que detrás de ellos se ven los mismos descuadres; se anotan solo en la pantalla.

## Qué no se comprobó

- Las pantallas del juez en un teléfono real y con el código de hoy (ver «Cómo se hizo»).
- Los diálogos de Windows para elegir o guardar archivos y el permiso de cámara: los dibuja el sistema.
- «La central decide» y su confirmación: el evento del sondeo tiene tres jueces. Usa la misma tarjeta y los mismos diálogos ya revisados.
