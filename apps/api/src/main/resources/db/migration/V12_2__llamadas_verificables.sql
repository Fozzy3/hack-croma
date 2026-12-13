-- Golpe 3: a quién se llama lo decide un sorteo verificable y la respuesta la trae el proveedor de voz.
-- Versión con fecha para no chocar con las migraciones que se agregan en paralelo.

-- Sorteo con compromiso previo: primero se sella el hash de la semilla y la lista de entregas que
-- cubre; después se revela la semilla y cualquiera recalcula la selección (ver docs/llamada.md).
CREATE TABLE sorteo (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    semilla        TEXT     NOT NULL CHECK (semilla ~ '^[0-9a-f]{64}$'),   -- no sale por la API hasta revelarse
    semilla_sha256 TEXT     NOT NULL CHECK (semilla_sha256 ~ '^[0-9a-f]{64}$'),
    monto_siempre  BIGINT   NOT NULL CHECK (monto_siempre > 0),
    porcentaje     INT      NOT NULL CHECK (porcentaje BETWEEN 0 AND 100),
    elegibles      BIGINT[] NOT NULL,
    rol            TEXT     NOT NULL,
    creado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),
    revelado_en    TIMESTAMPTZ
);
-- Uno pendiente a la vez: volver a sortear hasta que salga lo que conviene queda a la vista en la cadena.
CREATE UNIQUE INDEX sorteo_pendiente_idx ON sorteo ((true)) WHERE revelado_en IS NULL;

-- Llamada telefónica real (ElevenLabs + Twilio). Del teléfono solo los dos últimos dígitos.
CREATE TABLE llamada_real (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    llamada_id           BIGINT REFERENCES llamada,     -- la llamada en vivo de la ronda que contesta, si hay
    conversacion         TEXT   NOT NULL UNIQUE,
    telefono_final       TEXT   NOT NULL CHECK (telefono_final ~ '^[0-9]{2}$'),
    estado               TEXT   NOT NULL DEFAULT 'en_curso' CHECK (estado IN ('en_curso', 'terminada', 'fallida')),
    respuesta            TEXT CHECK (respuesta IN ('si', 'no', 'incompleto', 'no_sabe', 'sin_confirmar')),
    origen               TEXT,   -- analisis (lo recogió el agente) o transcripcion (lo dedujimos del texto)
    transcripcion        TEXT,
    transcripcion_sha256 TEXT,
    inicio               TIMESTAMPTZ,
    duracion_seg         INT,
    rol                  TEXT   NOT NULL,
    creada_en            TIMESTAMPTZ NOT NULL DEFAULT now(),
    terminada_en         TIMESTAMPTZ,
    CHECK ((estado = 'en_curso') = (terminada_en IS NULL))
);
