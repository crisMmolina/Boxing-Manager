# Runbook del evento · Box Central y Box Juez

Guía para el día del evento: montar la red sin router ni internet, instalar las dos apps sin tienda, y qué hacer si algo falla. Basado en lo medido en `docs/spikes/AND-002.md` (hotspot y Android 16) y `docs/spikes/DSK-002.md` (servidor, firewall y jpackage).

## 0. Qué llevar

- **Laptop central** con Windows 11, cargador y la central instalada (§2).
- **Teléfono hotspot:** uno dedicado, sin SIM o con datos móviles apagados. Probado: **Honor 200**. El **Galaxy A37 no está probado**: si se usa, repite §1 con él antes del evento.
- **Un teléfono Android por juez** (Android 8.0 o superior) con la app del juez instalada (§3), cargados y con cargador.
- **Un teléfono de repuesto** con la app instalada. Sirve entre peleas o antes de la primera tarjeta del juez (§6).
- **Tarjetas de papel y pluma** para cada juez: son el respaldo (§6).
- **El concentrado de inscritos** en Excel (`.xlsx`) y una **USB** para los respaldos.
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

## 4. Preparar el evento

Hazlo con calma, antes de que lleguen los jueces.

1. Abre la central y acepta los términos (solo la primera vez).
2. **Inicio** → **Nuevo evento:** nombre, fecha, rounds (1 a 12) y jueces (1 a 5). Pulsa **Crear evento**.
3. **Evento** → **Subir concentrado:** elige el Excel de inscritos (`.xlsx`). Necesita las columnas NOMBRE COMPLETO, ALCALDIA/CLUB, RAMA, CATEGORIA y DIVISION (el peso).
4. En **Concentrado**, corrige las filas de **Por revisar** y pulsa **Crear divisiones** (el botón dice cuántas).
5. **Divisiones:** abre cada división, revisa sus inscritos y pulsa **Sortear**. Cuando la llave esté bien, pulsa **Bloquear sorteo**. La primera pelea en vivo de una división también bloquea su sorteo.
6. **Sesiones:** revisa el orden. La sesión 1 reúne la primera ronda de todas las divisiones; la 2, la segunda. Una pelea se mueve con **Subir**, **Bajar** o **Mover a otra sesión**, en su menú **⋯**.
7. En **Inicio**, pulsa **Guardar respaldo** (§7).

Los rounds y los jueces se cambian en **Evento** → **Base del evento** → **Cambiar**. Solo afecta a las peleas que no han empezado.

### Unir a los jueces

1. En **Evento**, pulsa **Iniciar pelea N**. Para empezar por otra, usa **Escoger otra pelea**. Ya iniciada, se cambia con **Cambiar pelea** hasta abrir el round 1.
2. En **Jueces**, revisa la **Dirección para los jueces**. Si la laptop tiene varias redes, elige en **Red de esta laptop** la IP del hotspot (en la prueba, `10.202.x.x`). Con otra IP (cable, VPN, WSL) nadie se puede unir.
3. Cada juez abre Box Juez, acepta los términos y llena **Unirme a la pelea**:
   - **Nombre.**
   - **Código** de 6 dígitos de su lugar, o **Escanear QR** para llenarlo con la cámara.
   - **IP de la central:** la **Dirección para los jueces**.
4. El teléfono queda en **Esperando aprobación** y muestra su huella. Compárala con la de la central y pulsa **Aprobar**, o **Rechazar** si no coincide.
5. Con todos aprobados, pulsa **Iniciar pelea**. El botón sigue apagado mientras falte alguien.

| Aviso en el teléfono | Qué hacer |
|---|---|
| "Ese código no es válido" | Dicta otra vez el código de ese lugar. Si no funciona, pulsa **Nuevo código** en la central: el anterior ya no sirve |
| "No encontramos la central" | Revisa la IP y que el teléfono siga en el hotspot (guía "?", §6) |
| "No fuiste aprobado" | La mesa lo rechazó: revisa que sea el teléfono correcto y únete de nuevo |

**Regla para los jueces: no salir de la app ni apagar la pantalla durante la pelea.** La pantalla de puntuar no se apaga sola. Si salen o la apagan, Android corta la red a los ~7 s. No se pierde nada (al volver reconecta en ≤ 6 s y reenvía), pero mientras tanto no reciben avisos ni la vibración de round cerrado.

## 5. Durante la pelea

Todo se lleva desde **En vivo**. Nadie ve puntos, totales ni ganador hasta que la pelea termina.

| Para | Botón | Teclado |
|---|---|---|
| Abrir un round | **Abrir round N** | `Ctrl+Enter` |
| Cerrar un round | **Cerrar round N** | `Ctrl+Shift+Enter` |

- **Tarjetas recibidas:** el tablero marca a cada juez como **Calificando**, **Enviado**, **Tardío** o **Corregido**.
- **Falta conectar un juez:** **Abrir round N** queda apagado y dice cuál falta. Si se cayó, que abra Box Juez: se reconecta solo. Si nunca llegó, baja los jueces en **Evento** (solo antes del round 1).
- **Falta una tarjeta al cerrar:** la central pide escribir **AVANZAR**. El teléfono de ese juez vibra y le exige calificar; su tarjeta llega marcada **Tardío**.
- **Corregir una tarjeta:** solo el juez corrige la suya, desde su teléfono. Llega marcada **Corregido**.
- **Bitácora:** muestra todo lo que pasó, con filtros.

> [!WARNING]
> **Antes de cerrar el último round, comprueba que todos los jueces estén conectados.** Al cerrarlo la pelea termina sola y ya no se puede usar **Terminar pelea**. Si después falta la tarjeta final de un juez, la pelea no se cierra ni se puede iniciar otra hasta que **ese mismo teléfono** vuelva y la envíe.

### Descuentos

Un descuento le quita 1 punto a una esquina en un round. No hay límite.

1. En **En vivo**, pulsa **Aplicar −1 a Roja** o **Aplicar −1 a Azul**.
2. Elige el **Round** (propone el actual) y confirma con **Aplicar −1 a Roja en el round N**.
3. El punto se resta en la tarjeta de cada juez. Los jueces no ven los descuentos.
4. Si fue un error, pulsa **Anular** y escribe el **Motivo**. El descuento no se borra: queda anulado y en la bitácora.

### Terminar antes de tiempo

Para un KO, una descalificación o una detención médica, pulsa **Terminar pelea** en **En vivo**. Se puede desde que se abre el round 1 hasta que se cierra el último.

1. Elige el **Motivo**. La mayoría pide la **Esquina ganadora**; **Otro** pide escribir la razón. El round y el tiempo los pone la central.
2. Confirma. La pelea se cierra con su resultado y **no se puede deshacer**.

> [!CAUTION]
> **Sin decisión** y **Otro** cierran la pelea sin ganador. Hoy la llave la sigue mostrando **En vivo** y ninguna pantalla deja ponerle ganador, así que **la llave no avanza**. No los uses para pasar una pelea a papel.

### Fin de la pelea

1. Al cerrar el último round, cada teléfono envía solo su tarjeta final firmada. Un teléfono desconectado la envía al reconectar.
2. En **En vivo**, **Cerrar pelea** lleva a **Resultado**. Ahí se ven el ganador, los puntos de cada juez por round, los descuentos y la suma.
3. Si falta una tarjeta final, la pantalla dice de qué juez.
4. **Si la suma empata,** pulsa **Pedir desempate a los jueces** y confirma. Cada teléfono vibra y pide elegir **Gana Roja** o **Gana Azul**. Gana la esquina que elija la mayoría.
5. Pulsa **Cerrar pelea N**. El resultado se sella y no se puede cambiar.
6. Descarga el resultado en **PDF**, **CSV** o **Excel**.
7. Pulsa **Iniciar pelea N** para seguir con la siguiente, o **Capturar en papel** para ir a Sesiones.

| El teléfono dice | Qué sigue |
|---|---|
| **Espera la siguiente pelea** | La siguiente es de la misma división: el juez pasa solo, sin código nuevo |
| **Terminó tu división** | La siguiente es de otra división: el juez se une con el código nuevo de su lugar y la mesa lo aprueba |
| **El evento terminó** | Ya no hay más peleas |

Con todas las peleas resueltas, **Reporte del evento** descarga el reporte completo. Después guarda un respaldo (§7).

### Capturar una pelea hecha en papel

Sirve para una pelea que **no se inició en la central**. Sus dos esquinas ya tienen que estar definidas.

1. En **Sesiones**, abre el menú **⋯** de la pelea y elige **Capturar resultado de papel**. También está en la llave de su división.
2. Elige el **Ganador** y el **Método**. Según el método, la central pide el round o la votación de los jueces (por ejemplo, `3:2`).
3. Pulsa **Guardar resultado**. Queda marcado como papel y el ganador avanza en la llave.

Si te equivocas, abre la llave de la división, elige el combate y pulsa **Anular resultado** con su motivo. Solo se puede mientras el ganador no haya peleado la ronda siguiente.

## 6. Si algo falla

Primero, la guía **"?"** (**Recuperar la conexión**). Está en la central (**Ayuda de conexión**) y en el teléfono. Muestra los pasos de los dos lados; en el teléfono también la IP guardada y el estado de la conexión.

| Qué pasa | Qué hacer |
|---|---|
| Un juez sale "Sin conexión" | Que vuelva a abrir la app con la pantalla encendida. Reconecta sola en ≤ 6 s y reenvía lo pendiente. Si no, sigue la guía "?": revisa que su Wi-Fi siga en el hotspot y pulsa Continuar en el aviso |
| Se cae el Wi-Fi de un juez | Sigue calificando: la app guarda la tarjeta y la envía sola al volver la red (probado con 40 s y 60 s de corte) |
| La laptop pierde el hotspot cada pocos segundos | Desconecta el cable de red (§1.2) |
| Nadie se puede unir | ¿La laptop está en el hotspot? ¿La IP elegida en la central es la del hotspot? ¿Existe la regla de firewall (§1.4)? ¿Otro programa usa el puerto 8765? |
| Se cierra o se cuelga la central | Ábrela otra vez. Recupera la pelea desde SQLite en el mismo round; los jueces reconectan solos (probado en QA-001 con reinicio a mitad de pelea) |
| Se apaga el teléfono hotspot | Préndelo con la misma red y contraseña. Los teléfonos y la laptop vuelven solos; las tarjetas pendientes se reenvían |
| Se descompone el teléfono de un juez | No cierres el último round. Sigue **Cambiar de teléfono** (abajo) |
| Nada funciona | **Volver a papel** (abajo) |

### Cambiar de teléfono

> [!CAUTION]
> Hoy el cambio solo es seguro **antes de que el juez haya enviado su primera tarjeta de la pelea**. Un teléfono nuevo no recupera los rounds que mandó el anterior, así que no envía la tarjeta final y la pelea no se puede cerrar.

Si el juez ya envió algún round, **recupera el mismo teléfono**: cárgalo, reinícialo y abre Box Juez. No borres los datos de la app ni la desinstales: ahí están sus tarjetas y su llave. Si no se puede recuperar y la pelea sigue en curso, no cierres el último round y decide con **Volver a papel**.

Para cambiarlo antes de la primera tarjeta:

1. Apaga la app en el teléfono anterior, si aún enciende. El cambio solo se permite cuando ese lugar está **Sin conexión**.
2. En **Jueces**, pulsa **Nuevo código** en ese lugar.
3. El juez se une desde el teléfono nuevo con ese código.
4. Compara la huella nueva y pulsa **Cambiar teléfono**. El anterior ya no entra.

### Volver a papel

El papel es el respaldo de todo el evento. Avisa a los jueces y sigue según el punto en que está la pelea:

| La pelea | Qué hacer |
|---|---|
| No se ha iniciado | Peléenla en papel y captúrala después (§5) |
| Está iniciada, sin abrir el round 1 | Pulsa **Cambiar pelea** y elige otra para soltarla. Peléenla en papel y captúrala después |
| Ya abrió el round 1 | La central **no puede** pasarla a papel. Intenta primero recuperar los teléfonos o reabrir la central |

Si una pelea que ya abrió el round 1 no se puede recuperar:

1. Guarda un respaldo de la base (§7).
2. Terminen en papel y calculen a mano, con las tarjetas de papel, lo ya recibido y los descuentos. Lo recibido queda en la base y en la bitácora.
3. Para poder iniciar otra pelea hay que cerrar esta con **Terminar pelea**, mientras no se haya cerrado el último round. El motivo tiene efecto en la llave:
   - **Decisión técnica:** la central da ganador con las tarjetas de los rounds ya cerrados. Compruébalo contra el papel antes de elegirla: si no coinciden, no la uses.
   - **Sin decisión** u **Otro:** la pelea queda sin ganador y esa llave no avanza en la central. Llévala a mano.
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

1. Comprueba que los teléfonos ya entregaron todo: dicen **Tus tarjetas ya llegaron a la central**. Después cierra la pelea en curso. Con una pelea sin cerrar la central no restaura: **Restaurar respaldo** y **Nuevo evento** se quedan apagados.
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
