-- Golpe 11: cupo dinámico movido por la voz de la comunidad (docs/reputacion.md).
--
-- La reputación del proveedor (0 a 100) no se guarda: sale del último evento. Cada respuesta de una llamada
-- (confirmado, entrega_incompleta, atributo_distinto, no_recibio), cada reporte ciudadano de la veeduría en un
-- municipio donde tiene contratos y cada rehabilitación del revisor es una fila, así la curva se reconstruye
-- entera. Cada cambio de puntaje se sella en la cadena con el puntaje anterior y el nuevo.
--
-- No entra en la huella de Movimientos (como la veeduría): lo que prueba la curva es el texto sellado.

CREATE TABLE reputacion_evento (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    proveedor_id BIGINT NOT NULL REFERENCES proveedor,
    origen       TEXT   NOT NULL CHECK (origen IN ('llamada', 'veeduria', 'revisor')),
    -- veredicto de la llamada, tipo del reporte ciudadano o «rehabilitacion»
    tipo         TEXT   NOT NULL,
    llamada_id   BIGINT REFERENCES llamada,
    reporte_id   BIGINT,                 -- veeduria_reporte.id; sin FK: el módulo de veeduría se puede apagar
    delta        INT    NOT NULL,        -- lo que se aplicó de verdad, ya recortado a 0..100
    puntaje      INT    NOT NULL CHECK (puntaje BETWEEN 0 AND 100),
    detalle      TEXT   NOT NULL,
    rol          TEXT,                   -- nulo en los reportes ciudadanos: no los hace un rol de la plataforma
    creado_en    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((origen = 'llamada') = (llamada_id IS NOT NULL)),
    CHECK ((origen = 'veeduria') = (reporte_id IS NOT NULL))
);
CREATE INDEX reputacion_evento_proveedor_idx ON reputacion_evento (proveedor_id, id);
-- Una llamada cuenta una sola vez; un reporte, una vez por proveedor.
CREATE UNIQUE INDEX reputacion_evento_llamada_idx ON reputacion_evento (llamada_id) WHERE llamada_id IS NOT NULL;
CREATE UNIQUE INDEX reputacion_evento_reporte_idx ON reputacion_evento (reporte_id, proveedor_id) WHERE reporte_id IS NOT NULL;
