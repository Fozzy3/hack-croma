-- Calibración humana de las alertas: por qué el revisor confirmó o descartó cada una.
-- Con esto se mide la precisión de cada regla: confirmadas / (confirmadas + descartadas).
-- Solo lleva motivo la alerta que la persona decidió: las que se cierran en cascada al confirmar otra
-- y los rechazos automáticos quedan con motivo NULL y no cuentan en la precisión.
-- No entra en la huella de la cadena (Movimientos.huella lista columnas explícitas): el motivo sí queda
-- escrito en el bloque que sella la decisión.
ALTER TABLE alerta
    ADD COLUMN motivo TEXT CHECK (motivo IN (
        'riesgo_confirmado', 'sin_soporte',               -- al confirmar
        'falso_positivo', 'justificado', 'dato_erroneo',  -- al descartar (liberar)
        'otro'));                                         -- en los dos
