# Cambios

Las versiones siguen [SemVer](https://semver.org/lang/es/). Cada una publica sus imágenes firmadas: ver [despliegue](despliegue/README.md).

## 0.4.9 · 2026-12-13

- «Probar la demo» vuelve a los datos de ejemplo, sin cuenta: se puede registrar una factura, llamar a la familia y seguir el tour. Los datos reales quedan para quien entra con Google.

## 0.4.8 · 2026-12-13

- «Probar la demo» muestra los datos reales, sin cuenta y en solo lectura. Los datos de ejemplo y el tour quedan para el entorno local y el bot de Telegram.
- «Sigue un contrato» se busca por objeto, municipio o proveedor, y cada opción muestra el valor.
- El asistente conoce los contratos: dice quién ganó cuál y cuáles quedaron bloqueados. Antes rechazaba la pregunta o decía que no había bloqueados.
- La voz del asistente ya no se cierra al abrir cuando le configuran el agente de las llamadas: usa la del navegador.
- La barra de la portada ya no repite «Ingresar».
- Portada más limpia: el azul sale de «Para quién es» y del recorrido del pago. Queda blanco y gris, con rojo solo donde algo se frena.
- «Todo lo que hace KUPO» reemplaza a «Ponlo a prueba»: 13 funciones en el orden del gasto, cada una con su pantalla real.
- Nueva sección con *El hombre de Vitruvio*: extensión de Chrome, Telegram y agentes de IA por MCP. WhatsApp sale como «En camino».
- «Cómo está hecho» empieza con las tres entradas, Google Cloud y las dos fuentes, ClickHouse y Croma; al abrir Google Cloud se ve la infraestructura.
- Nueva sección «Aliados del hackathon», con sus logos.
- El diagrama de «Cómo está hecho» lleva el logo de cada tecnología.
- El estilo visual está detrás del humo, sobre *La escuela de Atenas*: se revela poco a poco al pasar por encima, o con un clic.
- El cierre y el pie de la portada van centrados y con más espacio.

## 0.4.7 · 2026-12-13

- «Probar KUPO» lleva al ingreso, donde se escoge entre Google (datos reales) y la demo.
- Abrir el ingreso cierra la demo. Antes, quien la había probado seguía en ella 8 horas aunque entrara con Google.

## 0.4.6 · 2026-12-13

- Cada sección de la portada tiene su propio fondo, de borde a borde, y se distingue de la siguiente.

## 0.4.5 · 2026-12-13

- Una sola portada: abre con La Gioconda de Juan Felipe y sigue con el recorrido del pago. Termina la prueba A/B y se retira la cookie `kupo_ab` ([decisión](docs/decision-landing.md#prueba-ab-y-portada-final)).
- «Ponlo a prueba» reemplaza a «Qué puedes hacer»: cinco fraudes, una empresa, un pago alterado, el presupuesto, el mapa y las rutas para reclamar, todos con respuesta.
- En una pantalla horizontal cada sección de la portada cabe completa. El diagrama de arquitectura se recorre pieza por pieza, primero con datos reales y luego con la demo, y se puede pausar.
- La documentación abre en [kupo.lumak.co/docs](https://kupo.lumak.co/docs/) y la guía visual en [/sistema](https://kupo.lumak.co/sistema/); la portada las reúne en «Todo está documentado».
- Sin tarjeta gráfica, el humo de la portada y de `/ingresar` se detiene y queda la pintura quieta.

## 0.4.4 · 2026-12-13

- Con datos reales ya se puede completar el pago, entre tres personas con cargos distintos. Suena una sola llamada en vivo, sin respuestas simuladas.
- Si la DIAN no responde, el supervisor puede aprobar la factura con un motivo escrito; la auditoría del pago lo dice. Un endoso, un reclamo o una anulación siguen frenando el pago.
- Con datos reales, cada paso dice a qué cargo le toca en vez de ofrecer cambiar de cargo.

## 0.4.3 · 2026-12-13

- El humo de la portada A y de `/ingresar` vuelve a la versión de su autor; la mejora para equipos sin tarjeta gráfica queda como propuesta.

## 0.4.2 · 2026-12-13

- Las rutas ciudadanas preguntan si les pasó a otras familias; si es así, recomiendan la veeduría.
- En equipos sin tarjeta gráfica, el humo de la portada A y de `/ingresar` se detiene y queda la pintura quieta: la página ya no se traba.

## 0.4.1 · 2026-12-13

- `GET /ocds`: contratos y pagos en OCDS 1.1, el estándar de contratación abierta ([viabilidad](docs/viabilidad.md)).
- En el celular, la entrada abierta del menú queda a la vista y las tablas de proveedores y facturas se apilan.
- Las reglas del contador de alertas salen con su nombre.
- Prueba A/B entre dos portadas, con la cookie `kupo_ab` ([detalle](docs/decision-landing.md#prueba-ab-y-portada-final)).

## 0.4.0 · 2026-12-13

- Portada pública nueva: cuenta un pago de la demo que se frena, deja probar las reglas y muestra la arquitectura. Baja de 1.583 a 125 KB en el celular ([decisión](docs/decision-landing.md)).
- La portada muestra las tres rutas para reclamar cuando la ayuda no llegó.

## 0.3.0 · 2026-12-13

### Agregado
- Cupo por rubro y actor: ningún contrato se acepta si supera el tope.
- Inscripción de proveedores, facturas XML, recibido, pago y alertas con revisión.
- Colusión entre cotizaciones (`POST /analisis/colusion`).
- Auditoría encadenada que detecta cambios hechos directo en la base.
- Reintentos sin duplicar con `Idempotency-Key`, códigos de error estables, límites por IP y salud por servicio ([detalle](docs/api-operacion.md)).
- Proveedores: lo declarado se compara con SECOP, y con el RUES si hay fecha de matrícula; si nadie responde, queda en revisión.
- Facturas: verificación DIAN simulada y aviso si el CUFE ya se cobró en un contrato de SECOP.
- Aviso cuando otro actor ya compró lo mismo para el mismo municipio.
- Quién hace qué dónde (3W, `GET /geo/3w`, tabla y capa en el geovisor). La alerta `compra_duplicada_actores` nombra a los dos actores y su ventana se configura ([detalle](docs/tres-w.md)).
- Denuncia asistida (`GET /llamadas/{id}/denuncia`): si la familia no recibió o recibió menos, se le dice a qué entidad acudir y se arma un borrador sin sus datos personales, que nunca se envía solo ([detalle](docs/llamada.md#denuncia-asistida)).
- El precio de referencia se encuentra aunque el ítem esté escrito de otra manera.
- Geovisor de contratos y consulta de precios de referencia.
- Rendición de cuentas en audio por municipio (`GET /rendicion/{municipio}`, botón en el geovisor y `/resumen` en Telegram): cada cifra del guion se comprueba contra los datos y la huella queda sellada ([detalle](docs/rendicion.md)).
- Agente atacante en `/ataca`: cada noche cientos de fraudes generados con una semilla corren en simulacros que se revierten; lo que pasa va a una cola con la regla propuesta para el supervisor ([detalle](docs/red-team.md)).
- Cobertura de pruebas, análisis de seguridad e imágenes firmadas.

- Portada con las etapas del gasto: comprar, entregar, pagar y rendir cuentas. Se elige un contrato y cada etapa dice en qué va.
- «Ayuda» explica la pantalla abierta, quién hace cada paso y las dudas comunes. La introducción se rehízo.
- Una página por contrato: factura, recibido, llamada, pago y auditoría en un solo recorrido, con el paso que sigue abierto y el cargo que lo hace. La lista de contratos muestra el avance de cada uno.
- Cuatro cargos: coordinador, ordenador del gasto, supervisor y tesorero.
- Avisos en vivo por WebSocket (`/vivo`): cada pantalla se actualiza sola cuando cambia lo que muestra. Con datos reales, el servicio `real` trae lo nuevo de la bodega cada `SYNC_MINUTOS`.
- Con datos reales solo escribe quien esté en `CARGOS_REALES`, con un cargo por correo; los demás miran.
- Política de datos personales y normas en `/privacidad`, enlazada desde la portada, el ingreso, el menú, la llamada, el asistente, el QR y el bot de Telegram. El marco legal suma el Decreto 1377 de 2013, la Ley 1712 de 2014 y la Ley 527 de 1999.
- Una factura endosada o con reclamo en RADIAN responde con su propio código: `factura_endosada` (F8) y `factura_con_reclamo` (F9).
- Rutas de acción ciudadana: si la familia no recibió o recibió menos, la llamada explica la petición, la veeduría y la tutela, y abre un caso con número y borrador en PDF. La persona lo autoriza y lo presenta; KUPO no lo hace por ella ([detalle](docs/ciudadania.md)).
- `/ciudadania`: cada persona ve sus ayudas, reporta novedades y sigue sus casos. El servidor decide quién es; el caso de otra responde 404.
- Documentación en `docs/` con MkDocs Material (`make docs-serve`) y diagramas de arquitectura, recorrido del dinero, llamada, modelo de datos y despliegue.
- Documentación del back: [guía](apps/api/README.md), [endpoints](docs/api.md), [reglas](docs/reglas.md) y [modelo de datos](docs/modelo-datos.md).

### Cambiado
- Con datos reales, una factura que no se pudo consultar en la DIAN queda sin verificar. Antes respondía la simulación.
- El sello de tiempo de la cadena lo da la TSA pública de DigiCert: freetsa.org dejó de responder.
- Pantallas más cortas, con pestañas y páginas, y sin textos de relleno.
- El menú pasa de 13 pantallas a 7 entradas. La auditoría se puede ver por contrato.
- El celular del beneficiario está dentro del contrato y **Llamar** conecta de una vez con el asistente. Ya no hay aviso flotante ni espera.
- El geovisor ocupa toda la pantalla, la barra de capas sirve de leyenda y cada contrato de SECOP enlaza a su ficha.
- Los pesos protegidos cuentan una sola vez la misma compra o factura.

### Seguridad
- La auditoría pública ya no muestra el correo ni el id de Telegram de quien hizo el movimiento.
- Cada operación la hace un solo rol: quien pide el gasto no lo paga ni confirma que llegó.
- Cabeceras de seguridad que faltaban, lista blanca en los nombres que se pegan a SQL y filtro más estricto del SVG del QR ([detalle](docs/seguridad-web.md)).
- Spring Boot 4.1.3 y Angular 22.3.3 corrigen las vulnerabilidades altas y críticas conocidas.
