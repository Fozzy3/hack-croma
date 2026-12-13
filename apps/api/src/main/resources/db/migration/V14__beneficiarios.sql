-- Cruce de beneficiarios entre actores: quién entregó qué ayuda, dónde y a qué hogar, sin saber quién es.
-- El hogar llega como seudónimo: HMAC-SHA256(sal compartida, cédula normalizada) en hex. La cédula nunca
-- llega a la API, ni se guarda ni se registra (ver docs/beneficiarios.md). Tablas aparte: la huella de los
-- datos ya sellados (Movimientos.huella) no cambia; cada lote guarda su propio SHA-256, sellado en la cadena.

-- Hogares afectados por municipio y zona (vereda). Es el denominador del índice de cobertura.
-- `zona` vacía = el municipio entero. `sintetica` marca lo que cargó la demo.
CREATE TABLE zona_ayuda (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    divipola  TEXT    NOT NULL CHECK (divipola ~ '^[0-9]{5}$'),
    municipio TEXT    NOT NULL,
    zona      TEXT    NOT NULL DEFAULT '',
    lat       DOUBLE PRECISION CHECK (lat BETWEEN -90 AND 90),
    lon       DOUBLE PRECISION CHECK (lon BETWEEN -180 AND 180),
    hogares   INT     NOT NULL CHECK (hogares >= 0),
    fuente    TEXT    NOT NULL,
    sintetica BOOLEAN NOT NULL DEFAULT false,
    UNIQUE (divipola, zona)
);

-- Un lote = lo que un actor reporta de una vez. `huella` es el SHA-256 de sus entregas en orden.
CREATE TABLE lote_entregas (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_id  BIGINT  NOT NULL REFERENCES actor ON DELETE CASCADE,
    cantidad  INT     NOT NULL CHECK (cantidad > 0),
    huella    TEXT    NOT NULL CHECK (huella ~ '^[0-9a-f]{64}$'),
    sintetico BOOLEAN NOT NULL DEFAULT false,
    rol       TEXT    NOT NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Sin nombres, cédulas, teléfonos ni direcciones. El CHECK rechaza una cédula en claro: solo 64 hex.
CREATE TABLE entrega (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lote_id      BIGINT NOT NULL REFERENCES lote_entregas ON DELETE CASCADE,
    actor_id     BIGINT NOT NULL REFERENCES actor ON DELETE CASCADE,
    tipo         TEXT   NOT NULL CHECK (tipo IN ('mercado', 'kit', 'agua', 'techo', 'subsidio', 'albergue', 'otro')),
    divipola     TEXT   NOT NULL CHECK (divipola ~ '^[0-9]{5}$'),
    municipio    TEXT   NOT NULL,
    zona         TEXT   NOT NULL DEFAULT '',
    fecha        DATE   NOT NULL,
    beneficiario TEXT   NOT NULL CHECK (beneficiario ~ '^[0-9a-f]{64}$')
);
CREATE INDEX entrega_cruce_idx ON entrega (beneficiario, tipo, fecha);
CREATE INDEX entrega_lote_idx ON entrega (lote_id);
CREATE INDEX entrega_zona_idx ON entrega (divipola, zona);

-- La alerta no lleva seudónimos: solo cuántos, qué ayuda, qué actores y en qué municipio.
CREATE TABLE alerta_ayuda (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo           TEXT   NOT NULL DEFAULT 'ayuda_duplicada' CHECK (tipo = 'ayuda_duplicada'),
    lote_id        BIGINT NOT NULL REFERENCES lote_entregas ON DELETE CASCADE,
    divipola       TEXT   NOT NULL,
    municipio      TEXT   NOT NULL,
    tipo_ayuda     TEXT   NOT NULL,
    actores        TEXT[] NOT NULL,
    beneficiarios  INT    NOT NULL CHECK (beneficiarios > 0),
    entregas       INT    NOT NULL CHECK (entregas > 0),
    ventana_dias   INT    NOT NULL CHECK (ventana_dias > 0),
    estado         TEXT   NOT NULL DEFAULT 'abierta' CHECK (estado IN ('abierta', 'cerrada')),
    creada_en      TIMESTAMPTZ NOT NULL DEFAULT now()
);
