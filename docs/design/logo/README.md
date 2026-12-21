# Logo SIGEBOX (DSN-011, spec 013)

Un ring visto desde arriba, con la esquina roja arriba a la izquierda y la azul abajo a la derecha. Redibujado sobre la propuesta de `docs/specs/013-rediseno-v7/referencias/marca.pdf`.

| Archivo | Uso |
|---|---|
| `sigebox.svg` | Logo completo sobre fondo claro (Blanco o Niebla) |
| `sigebox-sobre-marino.svg` | Logo completo sobre Marino |
| `box-juez-icono.svg` | Ícono de Box Juez: ring blanco sobre Rojo esquina |
| `box-central-icono.svg` | Ícono de Box Central: ring marino sobre Blanco |

`guantes-colgando.svg` es el logo anterior (ver `docs/design/CREDITOS.md`).

## Colores

| Nombre | Hex | En el logo |
|---|---|---|
| Rojo esquina | `#B22234` | esquina roja, «BOX», fondo del ícono de Box Juez |
| Azul esquina | `#1F4FA8` | esquina azul |
| Marino | `#0A1F44` | «SIGE» y cuerdas sobre claro, fondo oscuro |
| Blanco | `#FFFFFF` | «SIGE» y cuerdas sobre Marino, fondo del ícono de Box Central |
| Niebla | `#F3F5F9` | fondo claro admitido (no va dentro del dibujo) |

No se usan otros colores, degradados ni transparencias.

**Diferencias con la maqueta.** Sobre Marino, la maqueta aclara el rojo y el azul y deja gris la cuerda interior. Aquí van los hex de la marca y la cuerda interior es sólida y más delgada. Con eso el contraste sobre Marino es bajo: «BOX» y la esquina roja **2.45:1**, la esquina azul **2.12:1** (el punto marino del ícono de Box Juez sobre rojo, 2.45:1). Un logotipo no está obligado a cumplir WCAG, pero no uses ese rojo sobre Marino para texto de la app.

## Tamaño mínimo y espacio

- Logo completo: 120 px de ancho en pantalla; 30 mm impreso (sin probar en papel).
- Debajo de eso usa solo el ring (grupo `ring`, caja `0 0 53 53`): mínimo 24 px.
- Ícono: mínimo 24 px.
- Deja libre alrededor, por lo menos, el diámetro de una esquina de color (13 unidades de 240 × 53).
- No lo estires, gires ni recolorees, y no intercambies las esquinas.

## Para convertirlo

- Solo `<path>` con comandos absolutos `M L C Z` y relleno plano: sin `<text>`, fuentes, trazos (`stroke`) ni `transform`. Cada `d` se puede copiar tal cual a un VectorDrawable, a un `SVGPath` de JavaFX o a un PDF.
- Los huecos van en sentido contrario al contorno: se ven bien con la regla `nonZero` (la de fábrica) o `evenOdd`.
- Las letras se trazaron a mano sobre la maqueta (que usa Montserrat); no se incrusta ninguna fuente.
- **Ícono adaptable de Android** (lienzo 108 × 108): `fondo` es la capa de fondo y `frente` la del símbolo, que cabe dentro del círculo seguro de 66. No redondees las esquinas: la máscara la pone el teléfono.
- **Ícono de escritorio** (ventana de la central): recorta a `viewBox="18 18 72 72"` para que el ring no se vea chico.
