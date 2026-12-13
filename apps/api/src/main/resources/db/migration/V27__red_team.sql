-- Agente atacante (red team autónomo, docs/red-team.md).
--
-- Cada corrida genera muchos intentos de fraude con una semilla y los corre contra los servicios de verdad dentro de
-- simulacros que se revierten. Aquí solo queda lo que se escribe DESPUÉS de cada rollback, en una transacción normal:
-- el resumen de la corrida y, por cada intento que pasó, sus parámetros y la regla que se propone para cerrarlo.
--
-- No entra en la huella de Movimientos: no mueve dinero ni cupo. Tampoco se copia a los simulacros (ver Simulacro).

CREATE TABLE redteam_corrida (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    semilla      BIGINT  NOT NULL,
    n            INT     NOT NULL CHECK (n > 0),
    origen       TEXT    NOT NULL CHECK (origen IN ('programada', 'manual')),
    rol          TEXT,                                  -- quien la lanzó; nulo en la programada
    estado       TEXT    NOT NULL DEFAULT 'corriendo' CHECK (estado IN ('corriendo', 'terminada', 'fallida')),
    procesados   INT     NOT NULL DEFAULT 0,
    frenados     INT     NOT NULL DEFAULT 0,
    retenidos    INT     NOT NULL DEFAULT 0,
    pasaron      INT     NOT NULL DEFAULT 0,
    errores      INT     NOT NULL DEFAULT 0,            -- fallas del agente, no del sistema
    -- {"F1": 12, "sobreprecio": 30, ...}: la regla que frenó o la alerta que retuvo
    por_regla    JSONB   NOT NULL DEFAULT '{}',
    -- {"colusion": {"frenados": 1, "retenidos": 20, "pasaron": 3}, ...}
    por_tipo     JSONB   NOT NULL DEFAULT '{}',
    pesos_en_juego   BIGINT NOT NULL DEFAULT 0,
    pesos_que_pasaron BIGINT NOT NULL DEFAULT 0,
    milisegundos BIGINT  NOT NULL DEFAULT 0,
    error        TEXT,
    iniciada_en  TIMESTAMPTZ NOT NULL DEFAULT now(),
    terminada_en TIMESTAMPTZ,
    CHECK (frenados + retenidos + pasaron + errores = procesados AND procesados <= n)
);
CREATE INDEX redteam_corrida_reciente_idx ON redteam_corrida (id DESC);

-- La cola de revisión humana: cada intento que pasó, con lo necesario para repetirlo.
CREATE TABLE redteam_propuesta (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    corrida_id      BIGINT NOT NULL REFERENCES redteam_corrida ON DELETE CASCADE,
    numero          INT    NOT NULL,                    -- el intento dentro de la corrida (semilla + número lo repiten)
    tipo            TEXT   NOT NULL,
    variante        TEXT   NOT NULL,
    descripcion     TEXT   NOT NULL,
    parametros      JSONB  NOT NULL,
    pesos           BIGINT NOT NULL DEFAULT 0,          -- lo que habría salido
    regla_propuesta TEXT   NOT NULL,
    estado          TEXT   NOT NULL DEFAULT 'pendiente' CHECK (estado IN ('pendiente', 'aceptada', 'descartada')),
    revisor         TEXT,
    motivo          TEXT,
    creada_en       TIMESTAMPTZ NOT NULL DEFAULT now(),
    resuelta_en     TIMESTAMPTZ,
    UNIQUE (corrida_id, numero),
    CHECK ((estado = 'pendiente') = (resuelta_en IS NULL))
);
CREATE INDEX redteam_propuesta_estado_idx ON redteam_propuesta (estado, id DESC);
