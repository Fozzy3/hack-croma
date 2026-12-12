-- Llamadas a beneficiarios antes de pagar. Sin nombres ni teléfonos: esa lista es de la entidad.
CREATE TABLE llamada (
    id            BIGINT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    factura_id    BIGINT  NOT NULL REFERENCES factura,
    simulada      BOOLEAN NOT NULL,
    respuesta     TEXT CHECK (respuesta IN ('si', 'no', 'incompleto', 'no_sabe')),
    rol           TEXT    NOT NULL,   -- quién lanzó la ronda
    creada_en     TIMESTAMPTZ NOT NULL DEFAULT now(),
    respondida_en TIMESTAMPTZ,
    CHECK ((respuesta IS NULL) = (respondida_en IS NULL))
);
CREATE INDEX llamada_factura_idx ON llamada (factura_id);
