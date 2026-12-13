-- La urgencia que se vence (Ley 1523 de 2012, art. 66; Decreto 1420 de 2026 y C-394): la contratación
-- directa vale hasta 12 meses después de la declaratoria, y las reglas se endurecen por fase.
-- Las fases y sus umbrales se configuran en `app.fases` (application.yml); aquí solo la fecha.
ALTER TABLE emergencia ADD COLUMN fecha_declaratoria DATE NOT NULL DEFAULT '2026-08-10';

-- En qué fase y día se pidió cada asignación, y su justificación. Nulos en las anteriores a esta migración.
ALTER TABLE asignacion
    ADD COLUMN fase           SMALLINT CHECK (fase BETWEEN 0 AND 3),
    ADD COLUMN dia_emergencia INT,
    ADD COLUMN justificacion  TEXT;
