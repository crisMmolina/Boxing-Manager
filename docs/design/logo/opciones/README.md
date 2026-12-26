# Opciones de logo (DSN-012, spec 014 §E, punto 7)

Abre `index.html` para verlas lado a lado, o `comparacion.png` si solo quieres la imagen. Cada una sale a 16, 24, 48 y 192 px, sobre claro y oscuro, en una sola tinta, y puesta en la barra de la central, en el ícono del teléfono y en el encabezado del PDF.

| Opción | Archivo | Idea | A favor | En contra |
|---|---|---|---|---|
| A | `a-careta-mitades.svg` | Careta de frente, media roja y media azul | La forma más simple; se entiende a 16 px | Sin marino en el dibujo |
| B | `b-careta-pomulos.svg` | Casco marino, pómulos rojo y azul | La más parecida a una careta de box; usa los tres colores | A 16 px las dos franjas del casco casi se juntan |
| C | `c-careta-perfil.svg` | Careta de lado, con orejera roja | Distinta a las demás | La orejera puede leerse como un blanco de tiro |
| D | `d-careta-cuerdas.svg` | Careta hecha de franjas, como las cuerdas | Junta la careta y el ring | A 16 px las franjas se empastan |
| E | `e-ring-frente.svg` | Dos postes y tres cuerdas | Se lee en cualquier tamaño | También puede parecer una escalera |
| F | `f-ring-perspectiva.svg` | Lona y postes desde una esquina | Tiene profundidad | La que menos dice «box» sin el nombre al lado |

**Recomendación: B.** Es la que mejor se reconoce como careta y conserva el marino de SIGEBOX. A es la alternativa si importa más el tamaño chico.

## Elección

Pendiente: la hace cris. Al elegir se escribe aquí la opción, la fecha y los cambios pedidos, y el dibujo final queda en `elegido.svg`.

## Notas

- Dibujos propios, hechos para esta tarea. No se partió de ningún logo ajeno, pero **no se hizo una búsqueda de marcas registradas**.
- Colores de la marca (`../README.md`). Sobre oscuro van los tonos claros de `v7.md` §2.1 (`#FF7A8A` y `#8DB4F0`), porque los de la marca tienen poco contraste sobre marino.
- Las opciones D, E y F usan recortes o trazos. `elegido.svg` se entrega solo con `<path>` relleno, como pide `../README.md`, para copiarlo a Android, JavaFX y PDF.
- La página no tiene nada de internet: usa Montserrat si está instalada y, si no, la letra del sistema.
