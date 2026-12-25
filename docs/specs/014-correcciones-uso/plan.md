# Plan 014

## Diseño
- **Resultado (A):** cambia solo la presentación. El round del juez es `celda + descuentos aplicados de ese round`; `ResultCalculator` no se toca (restaría dos veces). La ventana `ResultScreen` deja de abrirse sola.
- **Evento abierto (D):** hoy `FuncionQuery.latest()` e `InicioQuery` toman el evento más nuevo. Pasa a guardarse el evento abierto (migración `V6`, solo expansión). Lo documenta el ADR 0011 (DSK-127). La pelea activa sigue siendo una en toda la base (`PeleaRepository.findActive`).
- **Pelea en vivo (C):** se reutiliza `CombateService.pelearEnVivo(evento, combateId)`. Cambiar de pelea descarta una pelea `CREADA` sin rounds abiertos y desliga su combate; no se borra la bitácora. No se añade un estado nuevo a `EstadoPelea` (tocaría `core` y Android): la pelea sigue `CREADA` hasta que se abre el primer round, así que en una transacción se desliga el combate y se borran la fila de la pelea y sus lugares. Los teléfonos reciben `NEXT_FIGHT` o vuelven a Unirse según la división (spec 012 §B).
- **Respaldo (D):** `VACUUM INTO` fuera de una transacción. Nunca copiar `sigebox.db` a mano: con WAL, lo último escrito está en `sigebox.db-wal`.

## Datos y migraciones
`V6` (evento abierto) es la única migración; su dueño es DSK-127.

## Modelo de amenazas (respaldo y restauración)
El archivo lleva datos personales (nombres, clubes, también de menores Sub 15), llaves públicas y firmas de los jueces.

| STRIDE | Riesgo | Mitigación |
|---|---|---|
| Information disclosure | El archivo sale de la laptop sin cifrar | La mesa elige el destino; el diálogo dice que contiene datos de los peleadores; nada se sube solo (principio 4) |
| Tampering | Restaurar un archivo alterado o ajeno | `PRAGMA integrity_check`, versión de esquema conocida y tablas esperadas antes de tocar nada |
| Denial of service | Restaurar a media pelea o quedarse sin base | Se rechaza con pelea sin cerrar; copia automática previa; reemplazo atómico |
| Repudiation | No saber quién restauró | Entrada en la bitácora de la base restaurada |

`security-reviewer` revisa DSK-133 y DSK-134.

## Pruebas que hoy fijan lo que cambia
Cambiar una aserción necesita `uak allow ID --tests` de cris. Candidatas: `XlsxExportTest` (celdas con descuento), `ResultStepScreenTest`/`ResultV5Test` («Ver resultado» y la ventana), pruebas de `FuncionQuery` (evento más nuevo), `LogoTest`, `SplashTest`, `MarcaV7Test`, `BoxCentralBrandTest`, `HojaMembretadaTest` (logo). Cada agente reporta la línea exacta antes de pedirlo.

## Despliegue y vuelta atrás
Sin banderas: instalador y APK nuevos. Antes de instalar en la laptop del evento, copiar `%APPDATA%\SIGEBOX` con la central cerrada (la versión anterior ignora la tabla nueva de `V6`; comprobarlo en DSK-127).
