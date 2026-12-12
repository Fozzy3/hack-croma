-- Cupo dinámico. Dinero en pesos enteros; porcentajes en puntos básicos (30 % = 3000).

-- Una sola fila: es el candado que serializa todo lo que mueve topes o saldos.
CREATE TABLE emergencia (
    id     INT  PRIMARY KEY CHECK (id = 1),
    nombre TEXT NOT NULL
);
INSERT INTO emergencia VALUES (1, 'Sismo del 10 de agosto de 2026');

CREATE TABLE actor (
    id     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre TEXT   NOT NULL UNIQUE,
    tipo   TEXT   NOT NULL CHECK (tipo IN ('publico', 'privado', 'ong', 'cooperante'))
);

CREATE TABLE compromiso (
    id       BIGINT  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_id BIGINT  NOT NULL REFERENCES actor,
    valor    BIGINT  NOT NULL CHECK (valor > 0),
    respaldo TEXT    NOT NULL,
    vigente  BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE rubro (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre        TEXT   NOT NULL UNIQUE,
    porcentaje_pb INT    NOT NULL CHECK (porcentaje_pb BETWEEN 0 AND 10000)
);

-- Los intentos bloqueados también se guardan: son la evidencia del control previo.
CREATE TABLE asignacion (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_id        BIGINT NOT NULL REFERENCES actor,
    rubro_id        BIGINT NOT NULL REFERENCES rubro,
    proveedor       TEXT   NOT NULL,
    municipio       TEXT   NOT NULL,
    item            TEXT   NOT NULL,
    cantidad        BIGINT NOT NULL CHECK (cantidad > 0),
    precio_unitario BIGINT NOT NULL CHECK (precio_unitario > 0),
    valor           BIGINT NOT NULL CHECK (valor = cantidad * precio_unitario),
    acto            TEXT   NOT NULL,
    regla           TEXT,
    faltante        BIGINT NOT NULL DEFAULT 0,
    creada_en       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((regla IS NULL) = (faltante = 0))
);
CREATE INDEX asignacion_activa_idx ON asignacion (rubro_id) WHERE regla IS NULL;
