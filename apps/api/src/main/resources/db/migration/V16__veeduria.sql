-- Veeduría ciudadana: reportes que llegan por el bot («en mi vereda no llegó nada») y la alerta que abren
-- sobre los contratos del municipio. Tablas propias: `alerta` exige un proveedor, una asignación o una
-- factura, y un reporte ciudadano es sobre un municipio. Tampoco entran en la huella de la cadena
-- (Movimientos.huella): son reportes sin verificar, no movimientos del dinero.
--
-- Privacidad (docs/legal.md): ni el ID de Telegram ni el teléfono. `reportante` es un HMAC-SHA256 del canal
-- y el chat, solo para el límite por persona. La ubicación se guarda redondeada a 0,01° (~1 km).

-- Una alerta por municipio y tipo cada 24 horas; los reportes siguientes suman al contador.
CREATE TABLE veeduria_alerta (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    municipio    TEXT   NOT NULL,
    departamento TEXT   NOT NULL DEFAULT '',
    tipo         TEXT   NOT NULL CHECK (tipo IN ('no_llego', 'incompleto', 'mala_calidad', 'cobro_indebido', 'otro')),
    reportes     INT    NOT NULL DEFAULT 1 CHECK (reportes > 0),
    contratos    INT    NOT NULL DEFAULT 0,                -- asignaciones de la plataforma en el municipio
    valor        BIGINT NOT NULL DEFAULT 0,
    principales  JSONB  NOT NULL DEFAULT '[]',              -- [{fuente, id, objeto, proveedor, valor}]
    lat          NUMERIC(5, 2),                              -- centro del municipio, para el mapa
    lon          NUMERIC(5, 2),
    estado       TEXT   NOT NULL DEFAULT 'abierta' CHECK (estado IN ('abierta', 'cerrada')),
    abierta_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    ultimo_en    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX veeduria_alerta_dedupe_idx ON veeduria_alerta (municipio, departamento, tipo, abierta_en DESC);

CREATE TABLE veeduria_reporte (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    alerta_id    BIGINT NOT NULL REFERENCES veeduria_alerta,
    tipo         TEXT   NOT NULL,
    texto        TEXT   NOT NULL CHECK (length(texto) <= 500),  -- ya saneado: sin teléfonos, correos ni documentos
    canal        TEXT   NOT NULL CHECK (canal IN ('telegram', 'whatsapp', 'web', 'otro')),
    resolucion   TEXT   NOT NULL CHECK (resolucion IN ('poligono', 'centroide', 'declarado')),
    lat          NUMERIC(5, 2),
    lon          NUMERIC(5, 2),
    reportante   TEXT   NOT NULL CHECK (reportante ~ '^[0-9a-f]{64}$'),
    huella       TEXT   NOT NULL CHECK (huella ~ '^[0-9a-f]{64}$'),  -- SHA-256 del reporte, sellado en la cadena
    creado_en    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX veeduria_reporte_alerta_idx ON veeduria_reporte (alerta_id);
CREATE INDEX veeduria_reporte_reportante_idx ON veeduria_reporte (reportante, creado_en DESC);
