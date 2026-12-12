# Cambios

Las versiones siguen [SemVer](https://semver.org/lang/es/). Cada una publica sus imágenes firmadas: ver [despliegue](despliegue/README.md).

## Sin publicar

### Agregado
- Cupo por rubro y actor: ningún contrato se acepta si supera el tope.
- Inscripción de proveedores, facturas XML, recibido, pago y alertas con revisión.
- Colusión entre cotizaciones (`POST /analisis/colusion`).
- Auditoría encadenada que detecta cambios hechos directo en la base.
- Reintentos sin duplicar con `Idempotency-Key`, códigos de error estables, límites por IP y salud por servicio ([detalle](docs/api-operacion.md)).
- Geovisor de contratos y consulta de precios de referencia.
- Cobertura de pruebas, análisis de seguridad e imágenes firmadas.

### Seguridad
- Spring Boot 4.1.3 y Angular 22.3.3 corrigen las vulnerabilidades altas y críticas conocidas.
