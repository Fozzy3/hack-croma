-- Comparaciones de cotizaciones (señales de colusión). Se guardan para que sobrevivan a una recarga
-- y queden en la auditoría: cada fila se sella en la cadena con `huella`, el SHA-256 de su evidencia.
-- Solo empresas: NIT y razón social. Ni el documento del representante legal ni su huella (docs/legal.md).
-- Tabla aparte: la huella de los datos ya sellados no cambia.
CREATE TABLE comparacion_colusion (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asignacion_id BIGINT REFERENCES asignacion,      -- nulo: comparación hecha desde /colusion, sin contrato
    nivel         TEXT   NOT NULL CHECK (nivel IN ('verde', 'amarillo', 'rojo')),
    proveedores   JSONB  NOT NULL,                    -- [{nit, razonSocial}]
    senales       JSONB  NOT NULL,                    -- [{tipo, proveedores, evidencia}]
    huella        TEXT   NOT NULL CHECK (huella ~ '^[0-9a-f]{64}$'),
    rol           TEXT   NOT NULL,
    creada_en     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX comparacion_colusion_asignacion_idx ON comparacion_colusion (asignacion_id);
