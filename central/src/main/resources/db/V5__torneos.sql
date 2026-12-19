-- V5 (spec 011, plan 011 §Data and migrations, ADR 0007): solo agrega las tablas del torneo; no toca V1–V4.
-- Revertir: la central anterior no lee estas tablas y las deja intactas (los eventos de cartelera plana no las usan).
-- El avance de la llave no se guarda: se recalcula en core con el acomodo y los resultados vigentes.

-- Filas del concentrado tal como se leyeron (fila = renglón del .xlsx), con su revisión.
CREATE TABLE concentrado_fila (
    funcion_id    TEXT    NOT NULL REFERENCES funcion (id),
    fila          INTEGER NOT NULL CHECK (fila >= 1),
    nombre        TEXT,
    club          TEXT,
    rama          TEXT,
    categoria     TEXT,
    peso          TEXT,
    estado        TEXT    NOT NULL CHECK (estado IN ('OK', 'APARTADA', 'DESCARTADA')),
    observaciones TEXT,
    PRIMARY KEY (funcion_id, fila)
);

-- Un inscrito del evento; su división sale de (rama, categoria, peso). Darse de baja marca, no borra.
CREATE TABLE peleador (
    id         INTEGER PRIMARY KEY,
    funcion_id TEXT    NOT NULL REFERENCES funcion (id),
    nombre     TEXT    NOT NULL,
    club       TEXT,
    rama       TEXT    NOT NULL,
    categoria  TEXT    NOT NULL,
    peso       TEXT    NOT NULL,
    baja       INTEGER NOT NULL DEFAULT 0 CHECK (baja IN (0, 1))
);

CREATE INDEX idx_peleador_funcion ON peleador (funcion_id);

CREATE TABLE division (
    id         INTEGER PRIMARY KEY,
    funcion_id TEXT    NOT NULL REFERENCES funcion (id),
    rama       TEXT    NOT NULL,
    categoria  TEXT    NOT NULL,
    peso       TEXT    NOT NULL,
    nombre     TEXT    NOT NULL,
    orden      INTEGER NOT NULL CHECK (orden >= 1)
);

CREATE INDEX idx_division_funcion ON division (funcion_id);

-- Una llave por división. semilla nula = todavía sin sorteo.
CREATE TABLE llave (
    division_id    INTEGER PRIMARY KEY REFERENCES division (id),
    tamano         INTEGER NOT NULL CHECK (tamano >= 1),
    semilla        INTEGER,
    numero_sorteo  INTEGER NOT NULL DEFAULT 0 CHECK (numero_sorteo >= 0),
    bloqueada      INTEGER NOT NULL DEFAULT 0 CHECK (bloqueada IN (0, 1)),
    bloqueada_ms   INTEGER,
    motivo_bloqueo TEXT,
    CHECK (bloqueada = 0 OR bloqueada_ms IS NOT NULL)
);

-- El acomodo vigente: qué inscrito ocupa cada lugar. Los lugares sin fila son descansos.
CREATE TABLE llave_lugar (
    division_id INTEGER NOT NULL REFERENCES llave (division_id),
    lugar       INTEGER NOT NULL CHECK (lugar >= 1),
    peleador_id INTEGER NOT NULL REFERENCES peleador (id),
    PRIMARY KEY (division_id, lugar),
    UNIQUE (division_id, peleador_id)
);

-- Cada sorteo con su número y su semilla, para reproducirlo y revisarlo.
CREATE TABLE sorteo_log (
    division_id INTEGER NOT NULL REFERENCES llave (division_id),
    numero      INTEGER NOT NULL CHECK (numero >= 1),
    semilla     INTEGER NOT NULL,
    time_ms     INTEGER NOT NULL,
    PRIMARY KEY (division_id, numero)
);

-- Un cruce de la llave (ronda 1 = primera ronda). fight_id: la pelea en vivo, a lo más un combate por pelea.
CREATE TABLE combate (
    id            INTEGER PRIMARY KEY,
    division_id   INTEGER NOT NULL REFERENCES division (id),
    ronda         INTEGER NOT NULL CHECK (ronda >= 1),
    posicion      INTEGER NOT NULL CHECK (posicion >= 1),
    sesion        INTEGER CHECK (sesion IS NULL OR sesion >= 1),
    orden         INTEGER CHECK (orden IS NULL OR orden >= 1),
    numero        INTEGER CHECK (numero IS NULL OR numero >= 1),
    fight_id      TEXT    UNIQUE REFERENCES fight (id),
    fijado_a_mano INTEGER NOT NULL DEFAULT 0 CHECK (fijado_a_mano IN (0, 1)),
    UNIQUE (division_id, ronda, posicion)
);

CREATE INDEX idx_combate_sesion ON combate (sesion);

-- Un resultado capturado desde papel (ADR 0007): se guarda tal como se escribió. Corregir = anular con motivo
-- y capturar otro; nunca se borra. Con DWO no gana nadie; cualquier otro método tiene ganador.
CREATE TABLE resultado_papel (
    id               INTEGER PRIMARY KEY,
    combate_id       INTEGER NOT NULL REFERENCES combate (id),
    ganador          TEXT    NOT NULL CHECK (ganador IN ('ROJA', 'AZUL', 'NINGUNO')),
    metodo           TEXT    NOT NULL CHECK (metodo IN ('WP', 'RSC', 'KO', 'WO', 'DWO', 'DSQ', 'ABD')),
    round            INTEGER CHECK (round IS NULL OR round BETWEEN 1 AND 12),
    votos            TEXT,
    totales_json     TEXT,
    arbitros_json    TEXT,
    capturado_ms     INTEGER NOT NULL,
    anulado          INTEGER NOT NULL DEFAULT 0 CHECK (anulado IN (0, 1)),
    motivo_anulacion TEXT,
    anulado_ms       INTEGER,
    CHECK ((metodo = 'DWO') = (ganador = 'NINGUNO')),
    CHECK (anulado = 0 OR (motivo_anulacion IS NOT NULL AND length(trim(motivo_anulacion)) > 0
        AND anulado_ms IS NOT NULL))
);

-- A lo más un resultado vigente por combate.
CREATE UNIQUE INDEX idx_resultado_papel_vigente ON resultado_papel (combate_id) WHERE anulado = 0;
