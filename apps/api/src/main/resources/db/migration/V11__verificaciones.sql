-- Lo que respondieron las fuentes externas al inscribir un proveedor y al registrar una factura.
-- Tablas aparte: así la huella de los datos ya sellados no cambia.
CREATE TABLE verificacion_proveedor (
    proveedor_id    BIGINT  PRIMARY KEY REFERENCES proveedor,
    fuente          TEXT    NOT NULL,
    contratos       INT     NOT NULL,
    matricula       DATE,            -- nulo: el RUES no la tiene
    multas          INT     NOT NULL,
    misma_direccion INT     NOT NULL,
    corte           DATE             -- de cuándo son los datos de la fuente
);

CREATE TABLE verificacion_factura (
    factura_id BIGINT PRIMARY KEY REFERENCES factura,
    dian       TEXT   NOT NULL CHECK (dian IN ('valida', 'no_existe', 'anulada')),
    secop      TEXT   NOT NULL CHECK (secop IN ('sin_cobros', 'cobrada', 'sin_consultar'))
);
