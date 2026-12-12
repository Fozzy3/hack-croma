-- Respuesta de cada escritura que llegó con Idempotency-Key. `estado` nulo = en curso.
CREATE TABLE idempotencia (
    llave     TEXT        PRIMARY KEY,
    huella    TEXT        NOT NULL,
    estado    INT,
    cuerpo    TEXT,
    creada_en TIMESTAMPTZ NOT NULL DEFAULT now()
);
