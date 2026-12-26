-- V6 (spec 014 §D, ADR 0011): solo agrega cuál evento está abierto; no toca V1–V5.
-- Una sola fila. Sin fila, el abierto es el más nuevo: así abre una base anterior.
-- Revertir: la central anterior no lee esta tabla y vuelve a trabajar con el evento más nuevo.
CREATE TABLE evento_abierto (
    id         INTEGER PRIMARY KEY CHECK (id = 1),
    funcion_id TEXT    NOT NULL REFERENCES funcion (id)
);
