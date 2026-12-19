package com.sigebox.core.torneo;

/** Lo que la revisión del concentrado marca en una fila (spec 011 §A). Una fila puede tener varias. */
public enum Observacion {
    /** Falta el nombre, la rama, la categoría o el peso. La fila queda apartada: no entra en ninguna división. */
    INCOMPLETA,
    /** El mismo nombre aparece en otra fila del evento. Se marca en todas sus filas; siguen en su división. */
    REPETIDA,
    /** La rama no es Femenil ni Varonil, o el peso no es un número ni «+N». Sigue en su división hasta corregirse. */
    NO_RECONOCIDA
}
