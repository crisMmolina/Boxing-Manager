-- V4 (spec 010, ADR 0006): solo agrega. Desempate por elección de los jueces cuando la suma total empata.
-- Revertir: la central anterior no lee estas tablas y las deja intactas (ADR 0006: "la tabla se queda"). Para
-- quitarlas a mano: DROP TABLE desempate y DROP TABLE desempate_pedido, y borrar la fila 4 de schema_version.

-- Una fila por pelea en la que la central pidió el desempate; esquina_central solo si las elecciones quedaron
-- divididas a la mitad y decidió el supervisor.
CREATE TABLE desempate_pedido (
    fight_id        TEXT    PRIMARY KEY REFERENCES fight (id),
    pedido_ms       INTEGER NOT NULL,
    esquina_central TEXT    CHECK (esquina_central IN ('ROJA', 'AZUL')),
    decidido_ms     INTEGER
);

-- La elección de cada juez: una sola por juez. ENVIADA llega firmada del teléfono (SUBMIT_TIEBREAK, firma sobre
-- DeviceProof.tiebreakText); CAPTURADA la anotó el supervisor porque el juez no pudo contestar.
CREATE TABLE desempate (
    fight_id  TEXT    NOT NULL REFERENCES fight (id),
    judge     INTEGER NOT NULL CHECK (judge BETWEEN 1 AND 5),
    esquina   TEXT    NOT NULL CHECK (esquina IN ('ROJA', 'AZUL')),
    estado    TEXT    NOT NULL CHECK (estado IN ('ENVIADA', 'CAPTURADA')),
    signature TEXT,
    time_ms   INTEGER NOT NULL,
    PRIMARY KEY (fight_id, judge)
);
