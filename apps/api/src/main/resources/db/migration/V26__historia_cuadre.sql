-- Cuadre a cualquier fecha (GET /cupo/cuadre?fecha=): historia de solo agregar de lo que mueve el cupo.
--
-- compromiso (valor, vigente, verificado), rubro (porcentaje_pb), asignacion (estado) y factura (estado) se
-- actualizan en su lugar, y solo asignacion y factura guardan cuándo se crearon. Por eso cada INSERT o UPDATE de
-- esas tablas, y de actor, deja aquí una foto completa de la fila (to_jsonb), con la hora de la transacción. El
-- cuadre de un instante es la última foto de cada fila hasta ese instante. Lo escriben disparadores: no depende de
-- que cada servicio se acuerde, y si la transacción se deshace (simulador de fases), la foto también.
--
-- Respaldo: lo que ya existía al aplicar esta migración entra con su estado de HOY, fechado con creada_en si la tabla
-- lo tiene y con -infinity si no (actor, compromiso, rubro). Antes de la migración el cuadre es aproximado: no hay
-- forma de saber cuándo se verificó un compromiso o se movieron puntos (solo el texto de los bloques de la cadena).
-- `respaldo` marca esas filas y la API avisa cuando la fecha pedida es anterior a `registrada_en` del respaldo.

CREATE TABLE historia_cuadre (
    id            BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tabla         TEXT        NOT NULL CHECK (tabla IN ('actor', 'compromiso', 'rubro', 'asignacion', 'factura')),
    fila_id       BIGINT      NOT NULL,
    en            TIMESTAMPTZ NOT NULL,              -- desde cuándo vale esta foto (hora de la transacción)
    datos         JSONB       NOT NULL,
    respaldo      BOOLEAN     NOT NULL DEFAULT false,
    registrada_en TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX historia_cuadre_fila_idx ON historia_cuadre (tabla, fila_id, en, id);

-- Solo agregar: ni UPDATE ni DELETE. El TRUNCATE de una tabla vigilada (pruebas) sí limpia su parte.
CREATE FUNCTION historia_cuadre_inmutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    -- Desde otro disparador (el de TRUNCATE, abajo) sí se borra.
    IF pg_trigger_depth() > 1 THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'historia_cuadre es de solo agregar';
END $$;
CREATE TRIGGER historia_cuadre_inmutable BEFORE UPDATE OR DELETE ON historia_cuadre
    FOR EACH ROW EXECUTE FUNCTION historia_cuadre_inmutable();

CREATE FUNCTION historia_cuadre_foto() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO historia_cuadre (tabla, fila_id, en, datos) VALUES (TG_TABLE_NAME, NEW.id, now(), to_jsonb(NEW));
    RETURN NULL;
END $$;

-- TRUNCATE no pasa por los disparadores de fila: sin esto, una tabla vaciada con RESTART IDENTITY dejaría fotos
-- viejas con los mismos ids.
CREATE FUNCTION historia_cuadre_vaciar() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    DELETE FROM historia_cuadre WHERE tabla = TG_TABLE_NAME;
    RETURN NULL;
END $$;

DO $$
DECLARE t TEXT;
BEGIN
    FOREACH t IN ARRAY ARRAY['actor', 'compromiso', 'rubro', 'asignacion', 'factura'] LOOP
        EXECUTE format('CREATE TRIGGER historia_cuadre AFTER INSERT OR UPDATE ON %I FOR EACH ROW EXECUTE FUNCTION historia_cuadre_foto()', t);
        EXECUTE format('CREATE TRIGGER historia_cuadre_vaciar AFTER TRUNCATE ON %I FOR EACH STATEMENT EXECUTE FUNCTION historia_cuadre_vaciar()', t);
    END LOOP;
END $$;

-- Respaldo desde el estado actual.
INSERT INTO historia_cuadre (tabla, fila_id, en, datos, respaldo)
SELECT 'actor', id, TIMESTAMPTZ '-infinity', to_jsonb(a), true FROM actor a
UNION ALL SELECT 'compromiso', id, TIMESTAMPTZ '-infinity', to_jsonb(c), true FROM compromiso c
UNION ALL SELECT 'rubro', id, TIMESTAMPTZ '-infinity', to_jsonb(r), true FROM rubro r
UNION ALL SELECT 'asignacion', id, creada_en, to_jsonb(s), true FROM asignacion s
UNION ALL SELECT 'factura', id, creada_en, to_jsonb(f), true FROM factura f;
