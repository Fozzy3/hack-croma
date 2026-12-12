package com.hackcroma.analisis.infrastructure.persistence;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.shared.web.Sonda;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
@AnalisisModule
class AnalisisHealthIndicator extends Sonda {

    private final AnalisisDb db;

    AnalisisHealthIndicator(AnalisisDb db) {
        super("DEGRADADO");
        this.db = db;
    }

    @Override
    protected boolean configurado() {
        return db.configurada();
    }

    @Override
    protected void probar() {
        db.one("SELECT 1 AS uno", Map.of());
    }
}
