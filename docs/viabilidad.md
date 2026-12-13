# Viabilidad: cómo arranca, con qué se conecta y cuánto cuesta

Lo técnico está en el resto de la documentación. Esta página responde lo que pregunta quien tendría que ponerlo a andar: ¿cómo empieza?, ¿con qué sistemas del Estado se habla?, ¿cuánto cuesta sostenerlo? y ¿qué falta para producción?

**En una frase:** arranca con un piloto en un municipio, corre en una sola máquina por menos de 50 USD al mes, es software libre (GPL) sin dependencia de un proveedor, publica en el estándar de contratación abierta (OCDS) y se conecta con SIIF y SIGOB por la plataforma de interoperabilidad del Estado.

## 1. Piloto: un municipio, una emergencia, tres meses

| | |
|---|---|
| **Dónde** | Un municipio con una emergencia declarada (calamidad pública o urgencia manifiesta) y gasto de varios actores: alcaldía, gobernación, cooperantes y ONG. |
| **Quién lo opera** | El Consejo Municipal de Gestión del Riesgo de Desastres (Ley 1523 de 2012). Coordina: la oficina de gestión del riesgo o la secretaría de gobierno. El ordenador del gasto y los supervisores de cada contrato usan KUPO para registrar y pagar. La UNGRD y el PNUD acompañan y miden. |
| **Qué se carga** | Los compromisos de cada actor (CDP, convenios, donaciones), los rubros con su porcentaje y los proveedores inscritos. Los contratos de SECOP II del municipio se leen solos de datos abiertos. |
| **Qué no cambia** | El contrato se sigue publicando en SECOP II y el pago sale por SIIF o la tesorería. KUPO valida antes; no reemplaza a ninguno. |

### Calendario

| Semana | Qué pasa |
|---|---|
| 0 | Acuerdo con la entidad: umbrales de alertas, rubros, quién tiene cada cargo. Despliegue en una VM de la entidad o del PNUD (un día, [cómo](despliegue.md)). |
| 1–2 | Capacitación de dos horas por cargo y carga de compromisos y proveedores. Se corre en paralelo con el proceso actual. |
| 3–10 | Operación: todo contrato y factura de la emergencia pasa por KUPO antes de pagarse. Llamadas a beneficiarios en cada entrega. |
| 11–12 | Evaluación con la métrica del reto y decisión de seguir, ampliar o ajustar. |

### Cómo se mide

La métrica del reto ya está en la portada de la aplicación (`GET /metricas/reto`): **porcentaje del gasto facturado que tiene proveedor validado, rubro, factura y recibido completo**, calculado al instante.

| Indicador | Meta del piloto | De dónde sale |
|---|---|---|
| Gasto con soportes completos | ≥ 90 % | `/metricas/reto` |
| Tiempo para saber cuánto se ha ejecutado | Inmediato (hoy: semanas, con el informe de cierre) | `/cuadre` |
| Pagos frenados por una regla o una alerta, con su motivo | Todos registrados | Auditoría y alertas |
| Entregas confirmadas por la familia | ≥ 70 % de las llamadas contestadas | Llamadas y radar ciudadano |
| Hallazgos de la contraloría sobre el gasto del piloto | Menos que en la emergencia anterior comparable | Informe de la contraloría territorial |

## 2. Interoperabilidad con el Estado

KUPO ya lee SECOP II, el RUES y el geovisor de datos abiertos. En producción se conecta con el resto por la **Plataforma de Interoperabilidad de los Servicios Ciudadanos Digitales** (MinTIC y la Agencia Nacional Digital), construida sobre X-Road. Así cada intercambio queda firmado, registrado y bajo el Marco de Interoperabilidad, sin convenios punto a punto.

```mermaid
flowchart LR
  subgraph Estado["Plataforma de Interoperabilidad (X-Road)"]
    SIIF["SIIF Nación<br/>CDP, RP, obligaciones, pagos"]
    DIAN["DIAN<br/>factura electrónica (CUFE)"]
    RUES["RUES<br/>proveedores"]
  end
  SECOP["SECOP II<br/>datos abiertos"] --> KUPO
  SIIF -- "compromisos y pagos" --> KUPO
  KUPO -- "pago autorizado o frenado, con motivo" --> SIIF
  DIAN -- "estado de la factura" --> KUPO
  RUES -- "existencia y antigüedad" --> KUPO
  KUPO -- "alertas y decisiones para seguimiento" --> SIGOB["SIGOB (PNUD)<br/>gestión de metas y documentos"]
  KUPO -- "OCDS" --> Publico["Ciudadanía, veedurías,<br/>organismos de control"]
```

| Sistema | Qué recibe KUPO | Qué entrega KUPO | Hoy |
|---|---|---|---|
| **SIIF Nación** (MinHacienda) | CDP y registros presupuestales de cada actor público: son los compromisos que mueven los topes | Por cada obligación, si el pago quedó autorizado o frenado y la regla o alerta que lo frenó | No conectado. Los compromisos se cargan a mano con su soporte |
| **SIGOB** (PNUD) | — | Alertas abiertas y decisiones del supervisor, como tareas de seguimiento en la gestión de metas; el acto administrativo de cada contrato como referencia documental | No conectado. La API ya expone alertas y auditoría en JSON |
| **DIAN** | Estado de la factura electrónica por CUFE (vigente, anulada, con nota crédito) | — | Simulada. La consulta pública por CUFE existe; el servicio en línea requiere acuerdo de intercambio |
| **RUES** | Existencia, fecha de matrícula y actividad del proveedor | — | Por Croma, programado |
| **SECOP II** | Contratos del municipio y la emergencia | — | Conectado, por datos abiertos |
| **Ciudadanía** | — | Contratos y pagos en **OCDS 1.1** (`GET /ocds`), el formato que usan los portales de contratación abierta | Conectado |

### OCDS

`GET /ocds` devuelve un paquete de entregas OCDS 1.1: un proceso por contrato aceptado, con la entidad, el proveedor (por NIT), la adjudicación, el contrato y cada factura pagada como transacción. No salen beneficiarios, recibidos, llamadas ni alertas. Los intentos bloqueados tampoco, porque no son contratos. El prefijo `ocds-kupo00` es de prueba: en producción lo asigna Open Contracting Partnership a la entidad publicadora.

## 3. Costo de operación

La cifra real: KUPO completo corre hoy en `kupo.lumak.co` dentro de una VM **e2-standard-2** de Google Cloud (2 vCPU, 8 GB, 40 GB de disco), que además comparte con otro proyecto. Los contenedores de KUPO usan en reposo unos **830 MB de RAM** (dos API, base de datos, proxy, web y bot).

| Concepto | Al mes (USD, precios de lista; confirmar antes de presupuestar) |
|---|---|
| VM e2-standard-2 en `us-central1`, sin descuentos | ≈ 49 |
| Disco de 40 GB | ≈ 2–4 |
| Una VM más chica (e2-medium, 4 GB) alcanza para un municipio | ≈ 25 |
| IA para el asistente y la transcripción (Llama 3.3 y Whisper, pago por uso) | Menos de 5 con uso de un piloto |
| Voz de las llamadas (ElevenLabs, por minuto) | Depende de cuántas llamadas; opcional, hay respaldo sin voz |
| Licencias | 0: todo es software libre |

**Total de un piloto: entre 30 y 60 USD al mes.** Con descuento por uso comprometido o en la nube del Estado (o en un servidor propio) baja más.

### Cuando crece

- **Varios municipios:** una instancia por emergencia es lo más simple y aísla los datos. Cada una cuesta lo mismo que el piloto.
- **Un departamento o la nación:** la base de datos pasa a un Postgres administrado con réplica, la API se duplica detrás de un balanceador y el análisis de contratos se queda en el warehouse (ClickHouse).
- **Lo que no crece con el uso:** las reglas se revisan en el momento de registrar cada contrato o factura, sin procesos por lotes.

### Sin dependencia de un proveedor

Código GPL-2.0-or-later, imágenes firmadas y desplegables en cualquier máquina con Docker, base Postgres estándar. La IA es reemplazable (cualquier modelo compatible con la API de OpenAI) y la llamada sigue con la voz del celular si ElevenLabs no conecta. La entidad puede operarlo sola o con cualquier contratista.

## 4. Hoja de ruta: de prototipo a producción

| Pieza | Hoy | Para producción |
|---|---|---|
| Reglas de cupo, proveedor, factura y pago | Funcionan y tienen pruebas | Acordar umbrales con la entidad |
| Validación de la factura en la DIAN | Simulada | Acuerdo de intercambio con la DIAN o consulta por la plataforma de interoperabilidad |
| Proveedores en el RUES | Por Croma, programado | Probar con datos reales y acuerdo con Confecámaras |
| SIIF Nación | Carga manual de compromisos | Servicio por X-Road: leer CDP y RP, devolver el estado del pago |
| SIGOB | Alertas y auditoría expuestas en la API | Conector a la gestión de metas, a acordar con PNUD · SIGOB |
| Llamadas a beneficiarios | En el navegador, con voz sintética | Red telefónica (troncal SIP) y consentimiento informado |
| Identidad | Google y correo por cargo | Autenticación del Estado (Servicios Ciudadanos Digitales) y roles por acto de designación |
| Contratación abierta | `GET /ocds` | Prefijo OCDS registrado y publicación en el portal de la entidad |
| Operación | Una VM, despliegue por GitHub Actions con imágenes firmadas | Copias de respaldo probadas, monitoreo y un acuerdo de soporte |

Lo simulado está listado, sin esconderlo, en [Qué es simulado](simulado.md).
