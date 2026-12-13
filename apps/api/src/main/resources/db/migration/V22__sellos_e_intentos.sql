-- Dos tablas que miran la cadena desde afuera y no mueven dinero.
--
-- 1. sello_tiempo: sellos de tiempo RFC 3161 de una autoridad pública (por defecto freetsa.org). Se sella el
--    SHA-256 de «cabeza de la cadena + huella del estado»: solo ese hash sale del servidor. La respuesta de la TSA
--    (DER) se guarda tal cual, para verificarla aquí o con `openssl ts -verify` (scripts/sellar_cadena.sh).
--    Prueba que la cadena ya existía así en esa fecha: reescribirla entera después ya no pasa desapercibido.
--
-- 2. intento_bloqueado: cada operación que una regla bloqueó o retuvo para revisión. Se escribe en una transacción
--    propia (REQUIRES_NEW), así sobrevive aunque la operación de negocio se revierta. Alimenta el contador de
--    «pesos protegidos antes del giro». No entra en la huella de Movimientos: es una estadística, no dinero.
--
-- Sin llaves foráneas: el intento puede referirse a una fila que se revirtió.

CREATE TABLE sello_tiempo (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    bloque_id     BIGINT,                 -- último bloque al sellar; nulo con la cadena vacía
    hash_cadena   TEXT        NOT NULL,   -- hash de ese bloque, o el génesis
    huella_estado TEXT        NOT NULL,   -- Movimientos.huella() en ese momento
    hash_sellado  CHAR(64)    NOT NULL,   -- SHA-256 hex del mensaje que va a la TSA
    tsa_url       TEXT        NOT NULL,
    respuesta     BYTEA       NOT NULL,   -- TimeStampResp en DER, tal cual llegó
    serial        TEXT        NOT NULL,   -- número de serie del token, en hex
    sellado_en    TIMESTAMPTZ NOT NULL,   -- genTime que firmó la TSA
    creado_en     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX sello_tiempo_creado_idx ON sello_tiempo (id DESC);

CREATE TABLE intento_bloqueado (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    modulo        TEXT        NOT NULL CHECK (modulo IN ('cupo', 'facturas', 'colusion')),
    tipo          TEXT        NOT NULL CHECK (tipo IN ('bloqueo', 'retencion')),
    regla         TEXT        NOT NULL,   -- C1, P1, F5… o el tipo de alerta que retuvo (colusion_rojo, sobreprecio…)
    monto         BIGINT      NOT NULL DEFAULT 0 CHECK (monto >= 0),
    actor_id      BIGINT,
    proveedor_id  BIGINT,
    asignacion_id BIGINT,
    factura_id    BIGINT,
    municipio     TEXT,
    momento       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX intento_bloqueado_regla_idx ON intento_bloqueado (regla);
