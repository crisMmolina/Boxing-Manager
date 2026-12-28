# Logo SIGEBOX (DSN-012, spec 014)

Una careta de box vista de frente: casco marino, pómulo rojo a la izquierda y azul a la derecha, como las esquinas de la pelea. La eligió cris entre las opciones de `opciones/` (opción B). El dibujo original es `opciones/elegido.svg`; los demás archivos lo copian tal cual y le suman la palabra o el fondo.

| Archivo | Uso |
|---|---|
| `sigebox.svg` | Logo completo sobre fondo claro (Blanco o Niebla) |
| `sigebox-sobre-marino.svg` | Logo completo sobre fondo oscuro |
| `box-juez-icono.svg` | Ícono de Box Juez: careta blanca con el pómulo derecho marino, sobre Rojo esquina |
| `box-central-icono.svg` | Ícono de Box Central: la careta sobre Blanco |

`guantes-colgando.svg` es el primer logo (ver `docs/design/CREDITOS.md`); ya no se usa. El ring de DSN-011 está en el historial de Git.

## Colores

| Nombre | Hex | Sobre oscuro | En el logo |
|---|---|---|---|
| Marino | `#0A1F44` | `#FFFFFF` | casco, frente y «SIGE» |
| Rojo esquina | `#B22234` | `#FF7A8A` | pómulo rojo, «BOX», fondo del ícono de Box Juez |
| Azul esquina | `#1F4FA8` | `#8DB4F0` | pómulo azul |
| Niebla | `#F3F5F9` | | fondo claro admitido (no va dentro del dibujo) |

No se usan otros colores, degradados ni transparencias.

## Tamaño mínimo y espacio

- Logo completo: 120 px de ancho en pantalla; 30 mm impreso (sin probar en papel).
- Debajo de eso usa solo la careta (grupo `careta`, caja `0 0 64 64`): mínimo 16 px.
- Ícono: mínimo 16 px.
- Deja libre alrededor, por lo menos, el ancho de un pómulo (21 unidades de 250 × 64).
- No lo estires, gires ni recolorees, y no intercambies los pómulos.

## Para convertirlo

- Solo `<path>` con comandos absolutos `M L C Z` y relleno plano: sin `<text>`, fuentes, trazos (`stroke`) ni `transform`. Cada `d` se puede copiar tal cual a un VectorDrawable, a un `SVGPath` de JavaFX o a un PDF.
- La careta no lleva huecos. Los de las letras van en sentido contrario al contorno: se ven bien con la regla `nonZero` (la de fábrica) o `evenOdd`.
- Las letras se trazaron a mano sobre la maqueta (que usa Montserrat); no se incrusta ninguna fuente.
- **Ícono adaptable de Android** (lienzo 108 × 108): `fondo` es la capa de fondo y `frente-icono` la del símbolo, que cabe dentro del círculo seguro de 66. No redondees las esquinas: la máscara la pone el teléfono.
- **Ícono de escritorio** (ventana e instalador de la central): `Logo.icono` pone la careta al 76 % sobre un cuadrado blanco redondeado. `central/packaging/box-central.ico` se rehace con `SIGEBOX_ICONO=1 central/gradlew -p central test --tests 'com.sigebox.central.MarcaNuevaTest'`.
