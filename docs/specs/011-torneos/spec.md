# Spec 011 · Torneos: concentrado, divisiones, llaves, sorteo, resultados y sesiones
- Status: approved (pedido y respuestas de cris, 2026-12-18) · Owner: cris · PROJECT principles: 2, 4, 5
- Decisión que cuesta revertir: [ADR 0007](../../adr/0007-torneos.md) (llave y avance en `core`, resultados en papel, dependencia de lectura de Excel).
- Alcance: `core/` (concentrado, llave, sorteo, avance, sesiones) y `central/` (datos, pantallas, exportaciones). El teléfono del juez y el protocolo v1 **no cambian**.
- Referencias que mandó cris: un concentrado de prueba (477 inscritos), `GRAFICA BOX 2.2.xlsm` (llaves de 2 a 25, 32 y 64 peleadores) y «Resultados sesión 5» (reporte Swiss Timing de una sesión). Los datos de esos archivos son de personas reales, muchas menores de edad: **no entran al repo**; las pruebas usan datos inventados.

## Problem
Hoy un evento de SIGEBOX es una cartelera plana: una lista de peleas escrita a mano. En un torneo amateur real (Copa, selectivo, campeonato) un evento lleva decenas de torneos al mismo tiempo, uno por **división**, y la mesa arma todo en Excel:
- el **concentrado** de inscritos (nombre, alcaldía/club, rama, categoría de edad, peso);
- una **gráfica** por división en `GRAFICA BOX`, con un sorteo por `RAND()` y una plantilla distinta para cada número de peleadores (solo hasta 25, 32 y 64);
- los resultados en papel y un reporte por sesión de varias hojas.

Nada de eso queda ligado a las peleas que califican los jueces en SIGEBOX, ni queda registro del avance de cada torneo.

Lo que dice el concentrado de prueba:
- 477 inscritos forman 71 divisiones, y la más grande tiene 23.
- 11 divisiones tienen un solo inscrito.
- 3 filas no traen peso.
- La misma categoría aparece escrita de varias formas («SUB 15 (2012-2013)» y «SUB 15 (2012 - 2013)», a veces con espacio al inicio).
- Los pesos completos vienen como texto («MAS 80 KG», «mas 81 kg», «mas de 90 kg»).
- Hay espacios duros (NBSP) en los nombres y un nombre repetido.

En la sesión 5 del reporte, 8 de las 16 peleas fueron WO o DWO.

## Vocabulario
- **Evento:** lo que hoy es la función (`funcion`). Tiene un concentrado y varias divisiones.
- **Rama:** Femenil o Varonil.
- **Categoría:** el grupo de edad (SUB 15, SUB 17, SUB 19…).
- **Peso:** la división de peso del concentrado (50, 54, +90…).
- **División:** rama + categoría + peso. Es **un torneo** con su propia llave dentro del evento.
- **Llave (gráfica):** el cuadro de eliminación directa de una división.
- **Ronda:** cada columna de la llave, contada desde la primera.
- **Combate:** un cruce de la llave. Se pelea en vivo con los teléfonos (una pelea de SIGEBOX como hoy) o se captura desde papel.
- **Sesión:** todos los combates de una misma ronda, en orden y con número de pelea. La sesión 1 son las primeras peleas, la sesión 2 la ronda siguiente, y así.

## Stories
- Como organizador, quiero subir el concentrado del evento y que salgan solas las divisiones, para no armarlas a mano en Excel.
- Como mesa de control, quiero ver la gráfica de cada división antes y después del sorteo, sortear las veces que haga falta con una animación clara y bloquearla al final, para que todos vean un sorteo limpio.
- Como mesa de control, quiero capturar el resultado de una pelea que se juzgó en papel (o que no se peleó: WO, DWO), para que la llave avance igual que con las peleas de los teléfonos.
- Como organizador, quiero descargar en PDF o Excel el resultado de una sesión, el avance de cada división y el del evento completo, en un formato corto con la identidad de SIGEBOX.
- Como mesa de control, quiero poder corregir a mano cualquier cosa rara (un inscrito mal escrito, una división de uno, un cruce), para que el sistema nunca me deje atorado.

## Acceptance criteria (EARS)

### A. Concentrado
- CUANDO se sube un concentrado `.xlsx` a un evento, el sistema DEBERÁ leer las columnas NOMBRE COMPLETO, ALCALDIA/CLUB, RAMA, CATEGORIA y DIVISION por su encabezado (sin importar el orden, las mayúsculas, los acentos ni los espacios) y mostrar una **revisión** antes de crear nada.
- La revisión DEBERÁ:
  - normalizar los textos: espacios duros, espacios dobles y espacios al inicio o al final, y mayúsculas;
  - unir las variantes de una misma categoría («2012-2013» = «2012 - 2013»);
  - convertir los pesos completos en una forma única («MAS 80 KG», «mas 81 kg», «mas de 90 kg» → «+80», «+81», «+90»);
  - marcar las filas incompletas, los nombres repetidos dentro del evento y las rama/categoría/peso que no reconoce;
  - dejar corregir cada fila a mano.
- SI una fila sigue incompleta, el sistema NO DEBERÁ crear divisiones con ella. La deja apartada y visible hasta que se corrija o se descarte.
- CUANDO se confirma la revisión, el sistema DEBERÁ crear una división por cada combinación rama + categoría + peso con sus inscritos, **para cualquier número de inscritos y de divisiones**. Una división de un solo inscrito también tiene su división y su llave.
- SI el archivo no es un `.xlsx` válido, pesa más de 5 MB o tiene más de 5 000 filas, el sistema DEBERÁ rechazarlo con un mensaje claro y no cambiar nada.
- Un evento tiene un solo concentrado. Volver a subir uno solo se permite mientras ninguna división esté bloqueada; después, los cambios son a mano.
- A mano DEBERÁ poder agregarse, editarse, moverse de división o darse de baja un inscrito, y crearse, renombrarse o unirse una división. Cada cambio queda en la bitácora.

### B. Llave antes del sorteo
- CUANDO existe una división de N inscritos, el sistema DEBERÁ mostrar su llave sin sortear:
  - tamaño = la potencia de 2 que sigue (o N si ya lo es);
  - **descansos (byes) = tamaño − N**, repartidos en los mismos lugares que en las plantillas de `GRAFICA BOX`;
  - nombres de ronda contados desde la final (Final, Semifinal, Cuartos, Octavos, Dieciseisavos…).
- Para N de 2 a 25, 32 y 64, los cruces y descansos de la primera ronda DEBERÁN coincidir con `GRAFICA BOX 2.2`. Para cualquier otro N (26–31, 33–63, 65 o más), la misma regla general.
- Con N = 1, la llave muestra al único inscrito como campeón de su división, sin combates.

### C. Sorteo y bloqueo
- CUANDO la mesa pulsa «Sortear», el sistema DEBERÁ:
  - acomodar a los inscritos en los lugares de la llave al azar (como el `RAND()` de `GRAFICA BOX`, sin separar por club);
  - **animar** el acomodo: cada nombre viaja a su lugar y los cruces se forman uno por uno;
  - guardar la semilla del sorteo, para que ese mismo acomodo pueda reproducirse y revisarse.
- Mientras la llave no esté bloqueada, la mesa DEBERÁ poder volver a sortear las veces que quiera. Cada sorteo queda en la bitácora con su número y su semilla.
- La llave DEBERÁ quedar bloqueada para el sorteo cuando la mesa pulse «Bloquear sorteo» o cuando empiece el primer combate de esa división, lo que pase primero. Una llave bloqueada no muestra «Sortear».
- Con la llave bloqueada, la mesa DEBERÁ poder mover a mano a un inscrito de lugar (intercambiar dos lugares) con un motivo obligatorio, mientras ninguno de los dos combates afectados tenga resultado. El movimiento queda en la bitácora.
- El desbloqueo DEBERÁ pedir confirmación y motivo, y solo es posible mientras ningún combate de la división tenga resultado.
- **Agregar y quitar inscritos después del sorteo** (spec 014 §B, DSK-130):
  - Sorteada sin bloquear: agregar, quitar o mover DEBERÁ avisar que hay que volver a sortear. El sorteo se descarta (la llave queda sin sortear) y sigue en el registro de sorteos.
  - Bloqueada, agregar: el inscrito entra, con motivo, en un descanso cuyo camino no tenga resultado ni pelea en vivo; de preferencia, contra alguien de otra alcaldía o club. Sin lugar libre no se agrega y se dice por qué: solo queda desbloquear, si no hay resultados.
  - Bloqueada, quitar: con motivo, su lugar queda libre y el rival avanza sin pelear. Quien ya tiene un resultado o una pelea sin cerrar no se quita.
  - Mover a otra división sigue las dos reglas: quitar en la suya y agregar en la otra. Todo o nada.
  - Nadie más cambia de cruce, y los resultados siguen siendo de quien los peleó. Con un resultado capturado, la división sigue las reglas de bloqueada aunque nadie haya pulsado «Bloquear sorteo», y ya no se vuelve a sortear.
  - Una central anterior a DSK-130 lee mal la forma de una llave cambiada así: no abrir con ella esa base.

### D. Combates y resultados
- CUANDO los dos lugares de un combate tienen inscrito, el combate DEBERÁ aparecer listo para pelearse.
- Un descanso hace avanzar solo al inscrito.
- Un combate DEBERÁ poder pelearse **en vivo** y **capturarse desde papel**:
  - **En vivo:** crea una pelea de SIGEBOX con los nombres de las esquinas y la configuración del evento (rounds, jueces); su resultado de `core` alimenta la llave al cerrarse.
  - **Desde papel:** se capturan
    - el ganador (Roja, Azul o ninguno);
    - el método: decisión por puntos (WP), RSC con su round, KO, WO, DWO, descalificación o abandono;
    - para WP, la votación de los jueces (5:0, 4:1, 3:2…) y, si se quiere, los totales de cada juez;
    - para cualquier método, opcionalmente el réferi y los jueces.
  - El resultado queda marcado como «papel».
- El resultado de cada combate DEBERÁ mostrar **de forma explícita quién ganó** (nombre, esquina y método) en la llave, en la sesión y en las exportaciones.
- CUANDO un combate tiene resultado:
  - el ganador DEBERÁ pasar a su lugar en la ronda siguiente;
  - con **DWO** (no se presentó ninguno) nadie avanza, y el rival que espera en la ronda siguiente gana por WO;
  - si los dos lugares de un combate quedan vacíos por DWO, ese combate tampoco tiene ganador y la regla sigue hacia arriba;
  - el campeón de la división sale del ganador de la final.
- SI un resultado se corrige, el sistema DEBERÁ anular el anterior con motivo, sin borrarlo, y rehacer el avance hacia adelante. Lo rechaza si el ganador ya peleó (tiene un resultado posterior) hasta que ese resultado se anule.
- Los números de un resultado en vivo salen solo de `core` (principio 2). Un resultado de papel es una captura, no un cálculo: se guarda tal como se escribió, con quién y cuándo lo capturó.

### E. Sesiones
- El sistema DEBERÁ proponer las sesiones solo:
  - la **sesión k** reúne todos los combates de la ronda k de todas las divisiones del evento;
  - el orden propuesto es por rama, categoría y peso;
  - el número de pelea corre seguido en todo el evento (como «Bout» en el reporte de referencia).
- Un combate de una ronda posterior entra a su sesión en cuanto se conocen sus dos esquinas.
- A mano DEBERÁ poder cambiarse el orden de los combates dentro de una sesión y moverse un combate a otra sesión. El cambio queda en la bitácora.

### F. Registro y exportaciones (PDF y Excel)
- Todo cambio DEBERÁ quedar en la bitácora del evento con hora: concentrado, divisiones, sorteos, bloqueos, movimientos, resultados, anulaciones y sesiones.
- El sistema DEBERÁ exportar en PDF y en Excel, con la hoja membretada de SIGEBOX:
  1. **Resultados de una sesión** (lo más importante): fecha y hora, y una fila por combate con orden, pelea, división, Roja (nombre y club), Azul (nombre y club), ganador, método y decisión (votación o round). Debe ser compacto: la sesión 5 de referencia cabe en una o dos hojas. Lleva una leyenda de las siglas.
  2. **Llave de una división**, sorteada o no, con los resultados que haya.
  3. **Avance de una división**: sus combates por ronda con resultado y campeón (o «en curso»).
  4. **Avance del evento**: por división, en qué ronda va, campeón si ya lo hay, y totales de combates jugados, en papel, WO y DWO.
- Las exportaciones usan la identidad de SIGEBOX (DESIGN.md), no el formato Swiss Timing.

## Non-functional
- Volumen: hasta 5 000 inscritos y 300 divisiones por evento. Llaves de hasta 128.
- Velocidad: generar las divisiones de 500 inscritos en ≤ 2 s. Un sorteo, sin la animación, en ≤ 100 ms. La animación acomoda las peleas una por una, con zoom a cada caja, y tarda 10 s por pelea (DSK-120, pedido de cris del 22/12; DSK-114 la dejó en 4 s por pelea y antes era ≤ 4 s en total). Se puede saltar en cualquier momento. Con movimiento reducido no hay animación ni zoom.
- Privacidad: los datos del concentrado (nombres de menores) nunca salen de la laptop (principio 4) y no se escriben en logs fuera de la bitácora del evento.
- Determinismo: misma lista de inscritos + misma semilla = mismo acomodo, en cualquier máquina.
- Compatibilidad: los eventos de cartelera plana de hoy siguen funcionando igual (la migración solo agrega).

## Out of scope
- **Tercer lugar** (dos bronces o pelea por el bronce): cris lo deja sin definir por ahora. La llave guarda a los perdedores de semifinal para poder agregarlo después.
- Separar por club en el sorteo y sembrar por ranking.
- Combates en vivo de dos divisiones al mismo tiempo (sigue habiendo una pelea activa).
- Pesaje y control de peso.
- Cambios en el teléfono del juez o en el protocolo v1.

## Decisiones de cris (2026-12-18)
1. **División de un solo inscrito:** también tiene su división y su gráfica. Todo debe poder hacerse a mano para casos raros. El concentrado de prueba es solo un ejemplo: debe funcionar con cualquiera.
2. **Sesión:** no se define a mano. La sesión es la ronda: todas las primeras peleas son una sesión, y así sucesivamente.
3. **Sorteo:** totalmente al azar, como `GRAFICA BOX`. Si no gusta, se vuelve a sortear o se mueve a mano.
4. **Tercer lugar:** no se define de momento.
5. **Leer Excel:** sí, se agrega la librería de lectura (`fastexcel-reader`, la misma familia que ya escribe el Excel).

## Open questions
- [ ] Si la sesión agrupa la ronda k de **todas** las divisiones del evento o de **cada categoría** por separado. Se toma «todas» por la sesión 5 de referencia, que mezcla categorías, y se puede reacomodar a mano · answered by cris
- [ ] Tercer lugar · answered by cris (más adelante)
