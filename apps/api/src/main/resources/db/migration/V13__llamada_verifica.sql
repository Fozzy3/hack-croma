-- La llamada que verifica, no que pregunta (docs/llamada.md).
-- Las columnas nuevas no entran a la huella de Movimientos: lo reportado y el veredicto van en el texto sellado.

-- Lo que se esperaba (de la factura) y lo que dijo la familia. Lo esperado no sale por /llamadas/entrante.
ALTER TABLE llamada
    ADD COLUMN familia            TEXT,   -- código de la familia en la lista de la entidad, nunca el nombre
    ADD COLUMN cantidad_esperada  BIGINT CHECK (cantidad_esperada > 0),
    ADD COLUMN atributo_tipo      TEXT,   -- marca, color, tamaño, presentación…; nulo = solo cantidad
    ADD COLUMN atributo_esperado  TEXT,
    ADD COLUMN cantidad_reportada BIGINT CHECK (cantidad_reportada >= 0),
    ADD COLUMN atributo_reportado TEXT,
    ADD COLUMN veredicto          TEXT CHECK (veredicto IN ('confirmado', 'entrega_incompleta', 'atributo_distinto', 'no_recibio')),
    -- HMAC-SHA256 del teléfono normalizado, con llave fuera de la base. El número no se guarda.
    ADD COLUMN telefono_hmac      TEXT CHECK (telefono_hmac ~ '^[0-9a-f]{64}$'),
    ADD CHECK ((atributo_tipo IS NULL) = (atributo_esperado IS NULL));
CREATE INDEX llamada_telefono_hmac_idx ON llamada (telefono_hmac) WHERE telefono_hmac IS NOT NULL;

-- Lo que recogió el agente en la llamada telefónica real, además de `respuesta`.
ALTER TABLE llamada_real
    ADD COLUMN cantidad_reportada BIGINT CHECK (cantidad_reportada >= 0),
    ADD COLUMN atributo_reportado TEXT;

-- Peso de riesgo de cada entrega al comprometer, alineado con `elegibles`. Nulo en los sorteos anteriores
-- (peso 1). La huella de `id:peso` va en el compromiso sellado; `riesgos` es solo para mostrar.
ALTER TABLE sorteo
    ADD COLUMN pesos   INT[],
    ADD COLUMN riesgos JSONB,
    ADD CHECK (pesos IS NULL OR cardinality(pesos) = cardinality(elegibles));
