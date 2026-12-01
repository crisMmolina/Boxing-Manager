# Recuperar la conexión

Texto de la ayuda que abre el botón de ayuda en las dos apps (DESIGN.md §5.8). Las dos lo copian tal cual: no requiere internet. Cada app muestra primero su parte y después la otra. Se basa en `docs/runbook.md` §1 y §5; la regla del cortafuegos se crea como dice `docs/runbook.md` §1, paso 4 (esa ruta no se muestra en pantalla).

Reglas de estilo: pasos numerados, título imperativo de 6 palabras o menos, cuerpo de 160 caracteres o menos. Lo que va en **negritas** es el título del paso.

## En el teléfono del juez

Título: **Recuperar la conexión**

1. **Espera unos segundos.** La app reconecta sola, casi siempre en menos de 6 segundos. Tus puntos están guardados y se envían al reconectar.
2. **Revisa el Wi‑Fi.** Abre Ajustes → Wi‑Fi y confirma que estás en la red del evento (el hotspot de la mesa), no en otra.
3. **Acepta la red sin internet.** Si Android pregunta por internet, pulsa Continuar o Mantener conexión. La red del evento no tiene internet y así debe ser.
4. **Revisa la IP.** Debe ser la misma que la central muestra en «Dirección para los jueces». Si no coincide, vuelve a escanear el QR de tu lugar.
5. **Vuelve a abrir la app.** Ciérrala y ábrela con la pantalla encendida. Te regresa a donde ibas.
6. **Avisa a la mesa.** ¿Sigue sin conectar? Di tu número de juez. No borres la app ni sus datos.

## En la central (laptop)

Título: **Recuperar la conexión**

1. **Enciende el hotspot.** Revisa que el teléfono de la mesa tenga la Zona Wi‑Fi prendida y la pantalla sin bloqueo por inactividad.
2. **Conecta la laptop al hotspot.** Su Wi‑Fi debe estar en la red del evento. Desconecta el cable de red con internet si lo tiene.
3. **Confirma la IP en Jueces.** La dirección elegida debe ser la de la laptop en el hotspot. Si cambiaste de red, elígela de nuevo y pide a los jueces escanear otra vez.
4. **Revisa el cortafuegos de Windows.** El cortafuegos deja pasar a Box Central con la regla «BoxCentral WS 8765» (puerto 8765). Si falta, créala como administrador o pídela a quien instaló la laptop.
5. **Vuelve a abrir la central.** Ciérrala y ábrela. Los datos del evento están guardados y los teléfonos se reconectan solos.
6. **Guía al juez desconectado.** Si solo falta un juez, pídele seguir los pasos de su teléfono. Sus puntos llegan cuando se reconecte.

## Bloque de estado

- Teléfono: "Estado: Sin conexión" e "IP de la central: 192.168.43.10".
- Central: "Dirección para los jueces: 192.168.43.1:8765" y "2 de 3 jueces conectados".

## Texto corto para avisos

- Teléfono: "Sin conexión. Tus puntos se guardan y se envían al reconectar." + botón "Cómo reconectar".
- Central: chip "Sin conexión" en la tarjeta del juez + botón "Cómo reconectar".
