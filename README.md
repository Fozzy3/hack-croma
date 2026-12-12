# hack-croma

Gasto de la emergencia con control previo: valida proveedores, topes por rubro y facturas **antes** de asignar y de pagar.

Reto del PNUD · SIGOB en el GovTech Hackathon 2026. Qué construimos y con qué reglas: [docs/requerimientos.md](docs/requerimientos.md).

## Correr en local

Requiere Docker y Node 24. Maven es opcional en Linux.

```bash
make dev    # Postgres, ClickHouse y API en http://localhost:8080
make web    # front en http://localhost:4200 (otra terminal)
make test   # pruebas del back
```

Swagger: http://localhost:8080/swagger-ui.html
