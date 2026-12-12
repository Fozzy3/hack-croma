-- Solo mueve los topes el presupuesto que alguien verificó. Lo que ya existía se da por verificado.
ALTER TABLE compromiso ADD COLUMN verificado BOOLEAN NOT NULL DEFAULT true;
ALTER TABLE compromiso ALTER COLUMN verificado SET DEFAULT false;

-- Un contrato anulado devuelve su cupo.
ALTER TABLE asignacion
    DROP CONSTRAINT asignacion_estado_check,
    ADD CONSTRAINT asignacion_estado_check
        CHECK (estado IN ('aceptada', 'bloqueada', 'revision', 'rechazada', 'anulada'));

-- Una factura anterior a la emergencia retiene el pago.
ALTER TABLE emergencia ADD COLUMN fecha_inicio DATE NOT NULL DEFAULT '2026-08-10';

ALTER TABLE llamada
    DROP CONSTRAINT llamada_respuesta_check,
    ADD CONSTRAINT llamada_respuesta_check
        CHECK (respuesta IN ('si', 'no', 'incompleto', 'no_sabe', 'no_contesta'));
