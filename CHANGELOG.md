# Cambios

Las versiones siguen [SemVer](https://semver.org/lang/es/). Cada una publica sus imágenes firmadas: ver [despliegue](despliegue/README.md).

## Sin publicar

### Agregado
- Cupo por rubro y actor: ningún contrato se acepta si supera el tope.
- Inscripción de proveedores, facturas XML, recibido, pago y alertas con revisión.
- Colusión entre cotizaciones (`POST /analisis/colusion`).
- Auditoría encadenada que detecta cambios hechos directo en la base.
- Reintentos sin duplicar con `Idempotency-Key`, códigos de error estables, límites por IP y salud por servicio ([detalle](docs/api-operacion.md)).
- Proveedores: lo declarado se compara con SECOP, y con el RUES si hay fecha de matrícula; si nadie responde, queda en revisión.
- Facturas: verificación DIAN simulada y aviso si el CUFE ya se cobró en un contrato de SECOP.
- Aviso cuando otro actor ya compró lo mismo para el mismo municipio.
- El precio de referencia se encuentra aunque el ítem esté escrito de otra manera.
- Geovisor de contratos y consulta de precios de referencia.
- Rendición de cuentas en audio por municipio (`GET /rendicion/{municipio}`, botón en el geovisor y `/resumen` en Telegram): cada cifra del guion se comprueba contra los datos y la huella queda sellada ([detalle](docs/rendicion.md)).
- Cobertura de pruebas, análisis de seguridad e imágenes firmadas.

### Seguridad
- Cada operación la hace un solo rol: quien pide el gasto no lo paga ni confirma que llegó.
- Spring Boot 4.1.3 y Angular 22.3.3 corrigen las vulnerabilidades altas y críticas conocidas.
