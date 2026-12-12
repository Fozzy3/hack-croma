-- Proveedores, facturas, recibidos y alertas: lo que se revisa antes de asignar y de pagar.

-- Política para quien se inscribe tarde. La fija quien coordina y queda en la auditoría.
ALTER TABLE emergencia
    ADD COLUMN fecha_corte   DATE   NOT NULL DEFAULT '2026-12-31',
    ADD COLUMN maximo_tardio BIGINT NOT NULL DEFAULT 100000000 CHECK (maximo_tardio > 0);

-- Divisiones CIIU que corresponden al rubro ("36,42"). Vacío = no se compara.
ALTER TABLE rubro ADD COLUMN ciiu TEXT NOT NULL DEFAULT '';

-- Solo empresas: sin nombres, cédulas, teléfonos ni cuentas (docs/legal.md).
CREATE TABLE proveedor (
    id                BIGINT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nit               TEXT    NOT NULL UNIQUE CHECK (nit ~ '^[89][0-9]{8}$'),
    razon_social      TEXT    NOT NULL,
    fecha_creacion    DATE    NOT NULL,
    ciiu              TEXT    NOT NULL CHECK (ciiu ~ '^[0-9]{4}$'),
    direccion         TEXT    NOT NULL,
    contratos_previos INT     NOT NULL CHECK (contratos_previos >= 0),
    beneficiarios     BOOLEAN NOT NULL,
    antecedentes      BOOLEAN NOT NULL,
    inscrito_en       DATE    NOT NULL,
    monto_maximo      BIGINT,
    estado            TEXT    NOT NULL CHECK (estado IN ('aprobado', 'revision', 'rechazado'))
);

-- `proveedor` conserva la razón social con la que se firmó.
ALTER TABLE asignacion
    ADD COLUMN proveedor_id      BIGINT REFERENCES proveedor,
    ADD COLUMN unidad            TEXT NOT NULL DEFAULT 'unidad',
    ADD COLUMN precio_referencia BIGINT,
    ADD COLUMN rol               TEXT NOT NULL DEFAULT 'coordinador',
    ADD COLUMN estado            TEXT NOT NULL DEFAULT 'aceptada'
        CHECK (estado IN ('aceptada', 'bloqueada', 'revision', 'rechazada'));
UPDATE asignacion SET estado = 'bloqueada' WHERE regla IS NOT NULL;
ALTER TABLE asignacion
    DROP CONSTRAINT asignacion_check1,
    ADD CHECK ((regla IS NOT NULL) = (estado = 'bloqueada'));
DROP INDEX asignacion_activa_idx;
CREATE INDEX asignacion_aceptada_idx ON asignacion (rubro_id) WHERE estado = 'aceptada';

CREATE TABLE factura (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asignacion_id   BIGINT NOT NULL REFERENCES asignacion,
    numero          TEXT   NOT NULL,
    cufe            TEXT   NOT NULL CHECK (cufe ~ '^[0-9a-f]{96}$'),
    fecha           DATE   NOT NULL,
    cantidad        BIGINT NOT NULL CHECK (cantidad > 0),
    precio_unitario BIGINT NOT NULL CHECK (precio_unitario > 0),
    total           BIGINT NOT NULL CHECK (total = cantidad * precio_unitario),
    maquinas        INT CHECK (maquinas > 0),
    dias            INT CHECK (dias > 0),
    estado          TEXT   NOT NULL CHECK (estado IN ('registrada', 'bloqueada', 'rechazada', 'pagada')),
    regla           TEXT,
    faltante        BIGINT NOT NULL DEFAULT 0,
    creada_en       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((regla IS NOT NULL) = (estado = 'bloqueada'))
);
-- Los intentos bloqueados se guardan; entre los demás, un CUFE entra una sola vez.
CREATE UNIQUE INDEX factura_cufe_idx ON factura (cufe) WHERE regla IS NULL;
CREATE INDEX factura_asignacion_idx ON factura (asignacion_id);

CREATE TABLE recibido (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    factura_id BIGINT NOT NULL REFERENCES factura,
    recibe     TEXT   NOT NULL,
    fecha      DATE   NOT NULL,
    cantidad   BIGINT NOT NULL CHECK (cantidad > 0),
    soporte    TEXT   NOT NULL,
    rol        TEXT   NOT NULL
);
CREATE INDEX recibido_factura_idx ON recibido (factura_id);

CREATE TABLE alerta (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo          TEXT   NOT NULL,
    proveedor_id  BIGINT REFERENCES proveedor,
    asignacion_id BIGINT REFERENCES asignacion,
    factura_id    BIGINT REFERENCES factura,
    evidencia     TEXT   NOT NULL,
    estado        TEXT   NOT NULL DEFAULT 'abierta' CHECK (estado IN ('abierta', 'liberada', 'confirmada')),
    justificacion TEXT,
    creada_en     TIMESTAMPTZ NOT NULL DEFAULT now(),
    resuelta_en   TIMESTAMPTZ,
    CHECK (num_nonnulls(proveedor_id, asignacion_id, factura_id) = 1),
    CHECK ((estado = 'abierta') = (justificacion IS NULL))
);
