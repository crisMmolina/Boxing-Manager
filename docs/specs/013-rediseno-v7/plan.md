# Plan 013 · Rediseño v7 «Rojo, blanco y azul»

## Design
- **Después de la spec 012.** Las pantallas de la central que la 012 cambia se visten después de su tarea: Inicio tras DSK-094, Evento tras DSK-092, barra tras DSK-093 y DSK-098, Jueces tras DSK-090, Resultado tras DSK-091, Divisiones tras DSK-097, Llave tras DSK-098; en el teléfono, Unirme y Espera tras AND-043. Así ninguna tarea comparte archivos sin orden.
- **Referencias en el repo.** `referencias/*.pdf` son la fuente visual: cada tarea de pantalla cita su página y design-critic compara las capturas con ella. El Read de Claude Code abre el PDF completo sin poppler.
- **La guía primero (DSN-010).** `docs/design/v7.md` (DSK-093 de la spec 012 tiene `docs/DESIGN.md`; QA-015 lo enlaza al final) trae:
  - los tokens (los 5 de la marca y los derivados medidos de las referencias: superficies suaves de esquina, líneas, texto secundario, estados verde, ámbar y gris, y la variante oscura) y su tabla AA;
  - Montserrat y las cifras tabulares;
  - el logo y los íconos;
  - los componentes: barra lateral, encabezado «PASO N DE 4», cifra grande, tabla con franjas de esquina, estado con punto, estado con ícono, casillas de código, barra segmentada, botón mantener e insignia de método;
  - una fila de receta por pantalla;
  - las decisiones de las preguntas abiertas.

  Ninguna tarea de pantalla empieza antes de que DSN-010 esté integrada.
- **Aditivo, como la v6.** Los tokens v7 tienen nombres nuevos:
  - Android: `values/colors_v7.xml` y `values-night/colors_v7.xml`, `styles_v7.xml`.
  - Central: tokens `-sg7-*` agregados a `light.css` y `dark.css` (ningún valor viejo cambia), y `app.css` importa `v7.css` y las hojas de pantalla con `@import`, como las `v5-*.css`. `Theme.stylesheets` no cambia: `ThemeTest` fija dos hojas.

  Ningún valor fijado de v4, v5 o v6 cambia. Cada pantalla pasa a los tokens v7 en su propia tarea. Las reglas que el rediseño contradice se retiran solo con `uak allow --tests` de un humano (spec §Pruebas).
- **Montserrat.** Los TTF de Montserrat ExtraBold y Medium, con `OFL.txt`, van en `android/app/src/main/res/font/` y en `central/src/main/resources/com/sigebox/central/fonts/` (AND-044 y DSK-099), y se agregan a `Theme.FONTS`. JavaFX no tiene `font-feature-settings`. Si la fuente no trae cifras tabulares por defecto, DSK-099 deja un componente de número con ancho fijo por cifra, y su prueba compara anchos de «1» y «8».
- **Logo (DSN-011).** Un SVG maestro en `docs/design/logo/`, la versión vector drawable del juez (`drawable/logo_v7.xml` y el ícono adaptable) y la versión JavaFX (`Logo.java` dibuja el ring con `Path`). La marca nunca es texto en cursiva.
- **Shell de la central (DSK-100).** `SideNav` v7 lee del contexto que ya tiene (`App`) el evento, el paso y los jueces conectados sobre los esperados, más la dirección. El chip es nuevo; la cuenta sale de `JudgeHub`, sin consultas nuevas a la base de datos.
- **Un archivo de estilo por pantalla.** DSK-099 crea vacíos `v7-shell.css`, `v7-inicio.css`, `v7-evento.css`, `v7-jueces.css`, `v7-envivo.css`, `v7-resultado.css`, `v7-divisiones.css`, `v7-llave.css` y `v7-sesiones.css`, ya importados desde `app.css`. Cada tarea de pantalla es dueña del suyo, para que las tareas no compartan archivos.
- **Juez:** un `strings_*_v7.xml` por pantalla cuando haga falta texto nuevo, para no compartir `strings_join.xml`.

## Data and migrations
Ninguna. El club (ADR 0009) sale de `peleador.club`: toda pelea de un evento nuevo es un combate del torneo (spec 012).

## Contracts
- CORE-018 (ADR 0009): `redClub` y `blueClub` opcionales en `JOIN_APPROVED`, `STATE` y `NEXT_FIGHT`. Es compatible en los dos sentidos. DSK-110 y AND-054 dependen de esta tarea.
- El resto del rediseño no toca el protocolo, los ViewModel ni los servicios. La entrada «Desbloquear sorteo» de Divisiones (DSK-107) abre el diálogo de DSK-097 (spec 012).

## Threat model (STRIDE, solo lo que cambia)
- **Spoofing:** la huella en 4 grupos debe ser la misma cadena que `DeviceProof.fingerprint` en las dos apps; una prueba por app compara el texto mostrado con el valor calculado.
- **Tampering y Repudiation:** Desbloquear sorteo pide confirmación, queda en la bitácora con hora y motivo, y se niega si un combate ya tiene resultado (DSK-085).
- **Information disclosure:** principio 3. La lista de rounds enviados del juez muestra solo sus propias tarjetas, sin totales. La matriz de En vivo sigue sin puntos hasta el cierre.
- **Elevation, DoS:** sin cambios.

## Observability
Desbloquear sorteo escribe en la bitácora. No hay más cambios.

## Rollout and rollback
- Cada tarea es un PR que deja la app usable. Las pantallas que todavía no migran siguen en v5 o v6 con los mismos tokens viejos.
- QA-015 cierra con un recorrido de capturas de las 17 pantallas contra las referencias.
- Rollback: revertir el PR de la pantalla.

## Cost
Ninguno en dinero. Montserrat es OFL. No hay dependencias de código nuevas.
