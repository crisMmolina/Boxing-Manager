# Runbook del evento · Box Central y Box Juez

Guía para el día del evento: montar la red sin router ni internet, instalar las dos apps sin tienda, y qué hacer si algo falla. Basado en lo medido en `docs/spikes/AND-002.md` (hotspot y Android 16) y `docs/spikes/DSK-002.md` (servidor, firewall y jpackage).

## 0. Qué llevar

- **Laptop central** con Windows 11, cargador y la central instalada (§2).
- **Teléfono hotspot:** uno dedicado, sin SIM o con datos móviles apagados. Probado: **Honor 200**. El **Galaxy A37 no está probado**: si se usa, repite §1 con él antes del evento.
- **Un teléfono Android por juez** (Android 8.0 o superior) con la app del juez instalada (§3), cargados y con cargador.
- **Tarjetas de papel y pluma** para cada juez: son el respaldo (§6).
- Opcional: la APK y el instalador de la central en una USB, por si hay que reinstalar.

## 1. Montar la red (≈ 10 min)

1. **Teléfono hotspot:** apaga los datos móviles (o quita la SIM) y prende *Zona Wi-Fi / Hotspot personal* con contraseña **WPA2** en **2,4 GHz**. Si tiene opción de apagarse por inactividad, **desactívala**.
2. **Laptop central:** conecta su Wi-Fi al hotspot. **No conectes cable de red con internet.** Con cable, Windows suelta cada 16–30 s el Wi-Fi que no tiene internet y los jueces se desconectan. Si de verdad necesitas el cable, antes aplica como administrador:
   ```powershell
   New-Item -Path "HKLM:\SOFTWARE\Policies\Microsoft\Windows\WcmSvc\GroupPolicy" -Force | Out-Null
   Set-ItemProperty -Path "HKLM:\SOFTWARE\Policies\Microsoft\Windows\WcmSvc\GroupPolicy" -Name "fMinimizeConnections" -Value 0 -Type DWord
   ```
   y **reinicia la laptop** (no reinicies el servicio `WcmSvc` a mano: se queda trabado y apaga el Wi-Fi).
3. Si Windows dice "No es posible conectarse a esta red" al primer intento, vuelve a intentarlo: en la prueba el segundo intento funcionó.
4. **Firewall (una sola vez por laptop),** en PowerShell como administrador:
   ```bat
   netsh advfirewall firewall add rule name="BoxCentral WS 8765" dir=in action=allow protocol=TCP localport=8765 profile=any
   ```
   Para quitarla después: `netsh advfirewall firewall delete rule name="BoxCentral WS 8765"`.
5. **Cada teléfono de juez:** conéctalo al hotspot. Android 16 avisa *"… no está conectado a Internet. ¿Continuar usándolo?"*: pulsa **Continuar**. Apaga "Conectar automáticamente" en cualquier otra red Wi-Fi conocida del lugar, para que no se cambie de red.
6. Los datos móviles de los jueces pueden quedarse encendidos: la app manda todo por el Wi-Fi del hotspot.

## 2. Instalar la central sin internet

Se instala antes del evento; en el evento no hace falta internet.

- **Con instalador `.msi`:** ejecútalo y sigue el asistente; crea acceso en el menú Inicio y no necesita Java instalado. **Aún no se ha generado ni probado un `.msi`**: construirlo pide WiX en la máquina de build (ver `README.md`). Mientras tanto, usa el plan B.
- **Sin `.msi` (plan B):** copia la carpeta *app-image* (`Box Central/`, trae su propio Java; el del spike pesó 128 MB) y abre `Box Central.exe`.
- La central escucha en el puerto **8765** de todas las interfaces. Los datos quedan en SQLite en la laptop.

## 3. Instalar la app del juez sin tienda

- Pasa la APK (`app-debug.apk` o la de release) al teléfono por cable USB, USB-OTG o Bluetooth, ábrela y permite "Instalar apps desconocidas" para el administrador de archivos.
- Con depuración USB: `adb install -r app-debug.apk`.
- La app se llama **Box Juez** y pide la cámara para leer el QR. Sin cámara se puede unir escribiendo el código (§4).

## 4. Antes de la primera pelea (≈ 5 min)

1. Abre la central y acepta los términos (solo la primera vez).
2. **Inicio** → **Nuevo evento:** pon la fecha, los rounds por pelea, los jueces y el número de peleas (el nombre es opcional) y pulsa **Crear evento**.
3. **Evento:** en la **Cartelera** escribe la esquina roja y la azul de cada pelea. Ordénalas con **Subir** y **Bajar**, o usa **Saltar**, **Quitar** y **Agregar pelea**. Pulsa **Iniciar pelea**.
4. **Jueces:** en **Dirección para los jueces**, elige **la IP de la laptop en el hotspot** (en la prueba, `10.202.x.x`). Si eliges otra (cable, VPN, WSL) el QR apunta mal y nadie se une.
5. Cada juez se une a su lugar (abajo). En la central compara la **Huella del teléfono** con la que muestra el juez y pulsa **Aprobar**, o **Rechazar** si no coincide.
6. Con todos aprobados, pulsa **Iniciar pelea**. El botón sigue apagado mientras falte alguien.
7. Regla para los jueces: **no salir de la app ni apagar la pantalla** durante la pelea. La pantalla de puntuar no se apaga sola. Si salen o la apagan, Android corta la red a los ~7 s: no se pierde nada (al volver reconecta en ≤ 6 s y reenvía), pero mientras tanto no reciben avisos ni la vibración de round cerrado.

### Unirse con código

Cada lugar de **Jueces** tiene su QR y su **Código** de 6 dígitos. En el teléfono, tras aceptar los términos, la pantalla **Unirme a la pelea** pide:

- **Nombre** del juez.
- **Código** de su lugar, o **Escanear QR** para llenarlo con la cámara.
- **IP de la central:** la **Dirección para los jueces**.

Al pulsar **Unirme**, el teléfono queda en **Esperando aprobación** y muestra su huella hasta que la mesa lo apruebe.

| Aviso en el teléfono | Qué hacer |
|---|---|
| "Ese código no es válido" | Dicta otra vez el código de ese lugar. Si no funciona, pulsa **Nuevo código** en la central: el anterior ya no sirve |
| "No encontramos la central" | Revisa la IP y que el teléfono siga en el hotspot (guía "?", §6) |
| "No fuiste aprobado" | La mesa lo rechazó: revisa que sea el teléfono correcto y únete de nuevo |

La pantalla Jueces solo muestra el código de 6 números de cada lugar. Si no hay pelea que emparejar, **Ir a Evento** lleva a la cartelera para iniciar la siguiente.

## 5. Durante la pelea

- **En vivo:** `Abrir round N` / `Cerrar round N`, o `Ctrl+Enter`. El tablero marca a cada juez como Pendiente, Enviado, Tardío o Corregido en cuanto llega su tarjeta, **sin puntos, totales ni ganador**.
- **Falta conectar un juez:** `Abrir round N` queda desactivado y dice cuál falta. Si su lugar está vacío y no va a llegar, baja los jueces en **Evento** (solo antes del round 1). Si el juez se cayó, que abra Box Juez en su teléfono: se reconecta solo.
- **Falta un juez al cerrar:** la central pide confirmar y escribir **AVANZAR**. El teléfono de ese juez vibra y le exige calificar; su tarjeta llega marcada **Tardío**.
- **Corregir una tarjeta:** solo el juez puede corregir la suya, desde su teléfono; llega marcada **Corregido**. La mesa no captura ni cambia puntos.
- **Terminación extraordinaria (KO, descalificación, etc.):** **Terminar pelea** en En vivo. Pide solo el motivo (y la esquina o la razón si el motivo las pide); el round y el tiempo los pone la central. Al confirmar, la pelea se cierra con su resultado y se abre su hoja en **Resultado**.
- **Bitácora:** el enlace **Bitácora** muestra todo lo que pasó, con filtros por pelea y tipo.

### Descuentos

Un descuento le quita 1 punto a una esquina en un round. Se aplica en **En vivo**, en la tarjeta **Descuentos** de la derecha, debajo de **Acciones**, con la pelea en curso:

1. Pulsa **−1 roja** o **−1 azul**. No hay límite de descuentos.
2. En la ventana "Quitar 1 punto a la esquina …", elige el **Round** (propone el actual) y pulsa **Aplicar −1 a Roja en el round N**. **No aplicar** la cierra sin descontar.
3. El punto se resta a esa esquina en ese round, en la tarjeta de cada juez. Los jueces no ven los descuentos.
4. Si fue un error, pulsa **Anular** y escribe el **Motivo**. El descuento no se borra: queda anulado y en la bitácora.

### Fin de la pelea

1. Al cerrar el último round la pelea termina sola, y cada teléfono envía solo su tarjeta final firmada. Un teléfono desconectado la envía al reconectar.
2. En **En vivo**, **Cerrar pelea** lleva a **Resultado**. Ahí se ven los puntos de cada juez round por round, los descuentos y la suma, sin ganador ni tipo de decisión.
3. Con todas las tarjetas finales, pulsa **Cerrar pelea**. Si falta alguna, la pantalla dice "Aún sin tarjeta final" y el juez que falta.
4. En la ventana **Resultado final**, usa **Exportar PDF** o **Exportar CSV**: ahí van el ganador y el tipo de decisión.
5. Inicia la siguiente pelea. Mientras tanto, el teléfono dice **Espera la siguiente pelea**. Tras la última dice **El evento terminó** y ofrece **Volver a Unirse**.

## 6. Si algo falla

Primero, la guía **"?"** (**Recuperar la conexión**). Está en la central y en el teléfono, y el aviso de desconexión la abre con **? Cómo reconectar**. Muestra los pasos del teléfono y de la central; en el teléfono también la IP guardada y el estado de la conexión.

| Qué pasa | Qué hacer |
|---|---|
| Un juez sale "sin conexión" | Que vuelva a abrir la app con la pantalla encendida. Reconecta sola en ≤ 6 s y reenvía lo pendiente. Si no, sigue la guía "?": revisa que su Wi-Fi siga en el hotspot y pulsa Continuar en el aviso |
| Se cae el Wi-Fi de un juez | Sigue calificando: la app guarda la tarjeta y la envía sola al volver la red (probado con 40 s y 60 s de corte) |
| La laptop pierde el hotspot cada pocos segundos | Desconecta el cable de red (§1.2) |
| Nadie se puede unir | ¿La laptop está en el hotspot? ¿La IP elegida en la central es la del hotspot? ¿Existe la regla de firewall (§1.4)? |
| Se cierra o se cuelga la central | Ábrela otra vez. Recupera la pelea desde SQLite en el mismo round; los jueces reconectan solos (probado en QA-001 con reinicio a mitad de pelea) |
| Se apaga el teléfono hotspot | Préndelo con la misma red y contraseña. Los teléfonos y la laptop vuelven solos; las tarjetas pendientes se reenvían |
| Se descompone el teléfono de un juez | Ese juez sigue en **tarjetas de papel**. Sin su tarjeta final la central no cierra la pelea: resuélvela con **Volver a papel** |
| Nada funciona | **Volver a papel** (abajo) |

### Volver a papel

La central no captura tarjetas de papel: el plan B es calcular a mano.

1. Avisa a los jueces: siguen en **tarjetas de papel** desde el round actual.
2. Lo ya recibido no se pierde: queda en SQLite y en la bitácora de la central.
3. Al terminar, calcula el resultado a mano con las tarjetas de papel y lo ya recibido, y aplica los descuentos.
4. Si el resultado de la central no coincide con el papel, **gana el papel** (plan del spec 001, Hito 5).

## 7. Respaldo de la base

En **Inicio**, **Guardar respaldo** copia toda la base (todos los eventos) a la carpeta que elijas. El nombre sale solo: `sigebox-respaldo-AAAA-MM-DD-HHmm.db`.

**Cuándo respaldar:**

- Al terminar cada evento, antes de cerrar la laptop.
- Antes de instalar una versión nueva de la central. La versión anterior ignora las tablas nuevas (por ejemplo, la del evento abierto), así que conviene tener la copia de antes.
- Antes de pasar a **Volver a papel**, si una pelea sigue en curso.

No hace falta cerrar la pelea en vivo para respaldar: la copia incluye lo último recibido aunque aún esté en el WAL, y los jueces siguen recibiendo ACK mientras se copia.

**Qué contiene y cuidado:**

- Todos los eventos; los datos de los peleadores (nombre, club, categoría, peso y resultados, también de menores), y los de los jueces (nombre, tarjetas y firmas).
- No va cifrado. Guárdalo en un USB o en una carpeta local, nunca en una que se sincronice (OneDrive, Drive) ni en un correo.
- No copies `sigebox.db` a mano con la central abierta: lo último escrito puede estar en `sigebox.db-wal`. Para una copia a mano, cierra la central y copia toda la carpeta `%APPDATA%\SIGEBOX`.
- Si el respaldo falla, la central dice por qué (permiso, espacio o carpeta). No deja un archivo a medias ni toca un respaldo anterior con el mismo nombre.
- Si cierras la central con una copia en curso, espera hasta 30 segundos a que termine. En ese tiempo no la vuelvas a abrir.

**Si la copia se interrumpe** (se apaga la laptop, se saca el USB o pasan los 30 segundos al cerrar): pueden quedar archivos `.sigebox-respaldo-*` en la carpeta del destino. Son una copia incompleta y traen datos personales: bórralos a mano. Los que quedan junto a `sigebox.db` los borra la central al abrir, cuando tienen más de un día. Un respaldo anterior con el mismo nombre no se toca.

### Restaurar un respaldo

Restaurar **reemplaza toda la base** (todos los eventos, peleas y resultados). Antes de hacerlo, piensa si el respaldo es el que quieres.

1. Cierra la pelea en curso. Con una pelea sin cerrar la central no restaura: **Restaurar respaldo** y **Nuevo evento** se quedan apagados.
2. En **Inicio**, pulsa **Restaurar respaldo** y elige el archivo `.db`.
3. La central lo revisa primero, sin tocar nada. Si está dañado, no es de SIGEBOX, es de una versión más nueva o tiene datos con los que la central no podría seguir (un resultado que no se lee, un contador fuera de rango), lo dice y no cambia nada.
4. El diálogo **¿Restaurar este respaldo?** dice cuántos eventos trae y que reemplaza lo actual. También avisa si trae una pelea sin cerrar, y si parece una copia hecha a mano a la que puede faltarle lo último. El foco empieza en **Cancelar**: para confirmar, elige **Restaurar respaldo**.
5. Al terminar, la central usa la base restaurada. La central cierra todas las conexiones de los jueces y los códigos de la base anterior ya no sirven: **todos los teléfonos de los jueces se vuelven a invitar** con códigos nuevos, y la mesa los aprueba de nuevo.

Si la restauración se rechaza antes de copiar (una pelea sin cerrar, la base ocupada, o una copia previa que no se pudo guardar), nada cambia: los teléfonos conectados siguen conectados y los códigos siguen valiendo.

Si el respaldo tiene una pelea abierta, la central la trae como activa, igual que tras reiniciarse en mitad de una pelea. Para esa pelea hay que invitar a los jueces otra vez.

Si otra parte de la central está usando la base en ese momento (por ejemplo, una escritura en curso), la restauración espera unos segundos y, si no puede, dice que la base está ocupada y no cambia nada. Vuelve a intentarlo.

**Volver atrás:** antes de reemplazar, la central guarda la base anterior junto a `sigebox.db`, con el nombre `sigebox-respaldo-antes-de-restaurar-AAAA-MM-DD-HHmm.db`. El mensaje final dice cómo se llama. Para volver, cierra antes la pelea abierta si la hay (la central no restaura con una pelea sin cerrar) y repite los pasos 2 a 4 con ese archivo.

Si la restauración falla a mitad, la central vuelve a dejar la base anterior y dice que no restauró nada, pero solo cuando ha comprobado que la vuelta atrás funcionó. Si dice que **no pudo comprobar la vuelta atrás**, la base puede tener el respaldo elegido: no borres la copia previa que nombra el mensaje, porque es la base anterior.

**Si la base viva está dañada** (la central no la abre): cierra la central, mueve `sigebox.db`, `sigebox.db-wal` y `sigebox.db-shm` a otra carpeta sin borrarlos, abre la central y restaura el respaldo. Lo que moviste queda ahí por si hace falta.

**Después de restaurar, las peleas que no estaban cerradas en el respaldo:** las llaves y las aprobaciones de sus jueces se quitan. Cada lugar queda rechazado: el teléfono entra con una invitación nueva, sea el mismo teléfono u otro, y la mesa lo aprueba otra vez. Las tarjetas que ya estaban guardadas se conservan. Esto también vale para una pelea que en el respaldo estaba terminada pero no cerrada: sus llaves se quitan, así que no se puede volver a comprobar una firma de esa pelea contra la llave del lugar. Si hace falta esa comprobación, guarda antes el respaldo original.

**Después de restaurar, las peleas ya cerradas del respaldo:** su clave pública se conserva, pero ningún teléfono queda aprobado en ellas. Sus jueces no entran a esas peleas ni mandan tarjetas, y las tarjetas que quedaban pendientes de una pelea cerrada **no se pueden entregar**. Si el respaldo se guardó entre dos peleas, la siguiente pelea empieza sin aprobaciones: cada juez entra con una invitación nueva.

**Cuándo borrar las copias previas** (`sigebox-respaldo-antes-de-restaurar-*.db`): solo cuando el torneo esté cerrado y su resultado esté en un respaldo guardado. Antes, son la única forma de volver atrás.

No copies archivos a mano sobre `sigebox.db`: junto a un `sigebox.db-wal` viejo puede dañar la base.
