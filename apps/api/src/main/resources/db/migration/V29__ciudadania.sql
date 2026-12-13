-- Rol Ciudadanía y rutas de acción ciudadana (docs/ciudadania.md).
--
-- Quién es: con datos reales, el HMAC del correo de la sesión de Google; en la demo, el SHA-256 de una clave al azar
-- de 128 bits que solo tiene esa persona. Nunca nombre, documento, teléfono ni correo.
-- Un caso es el borrador de una petición, una veeduría o una tutela: KUPO no lo radica. En la cadena solo queda la
-- huella del documento que la persona autorizó.

CREATE TABLE ciudadano (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    clave_sha256  CHAR(64) UNIQUE CHECK (clave_sha256 ~ '^[0-9a-f]{64}$'),
    correo_hmac   CHAR(64) UNIQUE CHECK (correo_hmac ~ '^[0-9a-f]{64}$'),
    creado_en     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((clave_sha256 IS NULL) <> (correo_hmac IS NULL))
);

-- Las entregas que le tocan: por la llamada que contestó o por el QR de su orden de entrega.
CREATE TABLE ciudadano_ayuda (
    ciudadano_id  BIGINT NOT NULL REFERENCES ciudadano ON DELETE CASCADE,
    asignacion_id BIGINT NOT NULL REFERENCES asignacion,
    llamada_id    BIGINT REFERENCES llamada,
    creada_en     TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (ciudadano_id, asignacion_id)
);

CREATE TABLE ciudadano_novedad (
    ciudadano_id  BIGINT NOT NULL REFERENCES ciudadano ON DELETE CASCADE,
    reporte_id    BIGINT NOT NULL REFERENCES veeduria_reporte,
    PRIMARY KEY (ciudadano_id, reporte_id)
);

CREATE TABLE caso (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    numero          TEXT        NOT NULL UNIQUE CHECK (numero ~ '^KC-[0-9]{4}-[0-9]{4}$'),
    ciudadano_id    BIGINT      NOT NULL REFERENCES ciudadano ON DELETE CASCADE,
    asignacion_id   BIGINT      REFERENCES asignacion,
    ruta            TEXT        NOT NULL CHECK (ruta IN ('peticion', 'veeduria', 'tutela')),
    urgente         BOOLEAN     NOT NULL DEFAULT false,
    entidad         TEXT        NOT NULL,
    municipio       TEXT        NOT NULL,
    hechos          TEXT        NOT NULL,
    pide            TEXT        NOT NULL,
    estado          TEXT        NOT NULL DEFAULT 'borrador'
                                CHECK (estado IN ('borrador', 'autorizado', 'presentado', 'respondido', 'cerrado')),
    consentido_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    autorizado_en   TIMESTAMPTZ,
    documento       TEXT,                    -- el texto autorizado, tal cual; antes de eso se arma al leerlo
    huella          CHAR(64)    CHECK (huella ~ '^[0-9a-f]{64}$'),
    presentado_el   DATE,
    presentado_en   TEXT,
    radicado        TEXT,
    respuesta_en    TIMESTAMPTZ,
    cerrado_en      TIMESTAMPTZ,
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Solo se presenta lo que la persona autorizó.
    CHECK (estado NOT IN ('autorizado', 'presentado', 'respondido') OR (documento IS NOT NULL AND autorizado_en IS NOT NULL AND huella IS NOT NULL)),
    CHECK (estado NOT IN ('presentado', 'respondido') OR presentado_el IS NOT NULL)
);
CREATE INDEX caso_ciudadano_idx ON caso (ciudadano_id, id DESC);

CREATE TABLE caso_evento (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    caso_id   BIGINT      NOT NULL REFERENCES caso ON DELETE CASCADE,
    que       TEXT        NOT NULL,
    cuando    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX caso_evento_caso_idx ON caso_evento (caso_id, id);

-- Quien contesta que no recibió, o que recibió menos, se lleva un pase de un solo uso para abrir su caso.
ALTER TABLE llamada
    ADD COLUMN pase_sha256      CHAR(64) UNIQUE CHECK (pase_sha256 ~ '^[0-9a-f]{64}$'),
    ADD COLUMN pidio_persona_en TIMESTAMPTZ;
