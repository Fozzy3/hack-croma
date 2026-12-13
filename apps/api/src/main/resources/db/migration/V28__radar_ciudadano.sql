-- Radar ciudadano contra entregas fantasma (docs/radar-ciudadano.md).
--
-- 1. entrega_qr: un código opaco por asignación aceptada, para imprimirlo en la orden de entrega. El token es
--    HMAC-SHA256(secreto, semilla) truncado a 128 bits: la base guarda la semilla y el SHA-256 del token, nunca el
--    token. Sin el secreto (VEEDURIA_SECRETO) no se puede rehacer el token con lo que hay en la base. Rotar el QR es
--    cambiar la semilla: el viejo deja de servir.
-- 2. entrega_confirmacion: la comunidad responde «llegó», «no llegó» o «llegó incompleto». Quien responde queda como
--    HMAC (el mismo de la veeduría para Telegram, así la misma persona no cuenta dos veces); por la web, HMAC de la IP.
--    Una respuesta por persona y entrega. La cadena guarda solo la huella SHA-256 de cada respuesta.
-- 3. entrega_foto: una foto opcional por respuesta, ya re-codificada (sin EXIF, GPS ni metadatos). El original
--    nunca se guarda.
--
-- No entran en la huella de Movimientos: son reportes sin verificar, no movimientos del dinero. La alerta
-- `entrega_fantasma` sí: vive en `alerta`, sobre la factura, y retiene los pagos del proveedor (regla F10).

CREATE TABLE entrega_qr (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asignacion_id BIGINT      NOT NULL UNIQUE REFERENCES asignacion,
    semilla       CHAR(32)    NOT NULL CHECK (semilla ~ '^[0-9a-f]{32}$'),      -- 128 bits al azar
    token_sha256  CHAR(64)    NOT NULL UNIQUE CHECK (token_sha256 ~ '^[0-9a-f]{64}$'),
    emitido_en    TIMESTAMPTZ NOT NULL DEFAULT now(),
    rotado_en     TIMESTAMPTZ
);

CREATE TABLE entrega_foto (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo       TEXT        NOT NULL CHECK (tipo IN ('image/jpeg', 'image/png')),
    ancho      INT         NOT NULL CHECK (ancho > 0),
    alto       INT         NOT NULL CHECK (alto > 0),
    bytes      BYTEA       NOT NULL,                                          -- ya re-codificada
    sha256     CHAR(64)    NOT NULL CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    creada_en  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE entrega_confirmacion (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asignacion_id BIGINT      NOT NULL REFERENCES asignacion,
    qr_id         BIGINT      NOT NULL REFERENCES entrega_qr ON DELETE CASCADE,
    respuesta     TEXT        NOT NULL CHECK (respuesta IN ('llego', 'no_llego', 'incompleto')),
    canal         TEXT        NOT NULL CHECK (canal IN ('telegram', 'web')),
    respondente   CHAR(64)    NOT NULL CHECK (respondente ~ '^[0-9a-f]{64}$'),  -- HMAC, nunca el chat ni la IP
    foto_id       BIGINT      REFERENCES entrega_foto,
    huella        CHAR(64)    NOT NULL CHECK (huella ~ '^[0-9a-f]{64}$'),       -- SHA-256 sellado en la cadena
    creada_en     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (asignacion_id, respondente)
);
CREATE INDEX entrega_confirmacion_no_llego_idx ON entrega_confirmacion (asignacion_id) WHERE respuesta = 'no_llego';
CREATE INDEX entrega_confirmacion_respondente_idx ON entrega_confirmacion (respondente, creada_en DESC);

-- Para la regla F10: ¿hay una entrega fantasma abierta sobre alguna factura del proveedor?
CREATE INDEX alerta_entrega_fantasma_idx ON alerta (factura_id) WHERE tipo = 'entrega_fantasma' AND estado = 'abierta';
-- Para cruzar con la veeduría: reportes «no llegó».
CREATE INDEX veeduria_reporte_no_llego_idx ON veeduria_reporte (creado_en) WHERE tipo = 'no_llego';
