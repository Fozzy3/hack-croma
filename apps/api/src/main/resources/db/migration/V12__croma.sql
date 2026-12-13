-- Croma en vivo: DIAN (con eventos RADIAN), RUES y Procuraduría.

-- Respuestas de Croma por NIT de empresa y fuente, vigentes 24 horas: cada consulta en vivo cuesta créditos.
CREATE TABLE croma_consulta (
    nit           TEXT        NOT NULL CHECK (nit ~ '^[89][0-9]{8}$'),
    fuente        TEXT        NOT NULL CHECK (fuente IN ('rues', 'procuraduria')),
    respuesta     JSONB       NOT NULL,
    consultada_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (nit, fuente)
);

-- La DIAN puede no responder, y la factura puede estar endosada (037) o reclamada (031) en RADIAN.
ALTER TABLE verificacion_factura
    DROP CONSTRAINT verificacion_factura_dian_check,
    ADD CONSTRAINT verificacion_factura_dian_check
        CHECK (dian IN ('valida', 'no_existe', 'anulada', 'sin_respuesta')),
    ADD COLUMN radian TEXT;   -- códigos de eventos separados por coma; nulo si no se consultaron

-- Registros con antecedentes en la Procuraduría; nulo si no se consultó.
ALTER TABLE verificacion_proveedor ADD COLUMN sanciones INT;
