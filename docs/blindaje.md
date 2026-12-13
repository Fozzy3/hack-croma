# Blindaje técnico

Tres cosas que muestran que el cuadre no se rompe, que a la IA no le llegan datos personales y que las alertas se calibran con criterio humano.

## 1. Prueba de propiedades del cuadre (fuzzing)

`apps/api/src/test/java/com/hackcroma/FuzzCuadreTest.java` lanza miles de operaciones al azar contra los servicios y la base reales (sin mocks del dinero): comprometer, verificar y retirar compromisos, mover puntos entre rubros, asignar (con proveedores aprobados, en revisión y con monto máximo), anular, resolver alertas, registrar facturas (duplicadas, de otro NIT, que no existen en la DIAN, sobrefacturadas), recibidos parciales, llamadas y pagos. También intenta lo prohibido: el rol que no puede, el mismo rol que pidió el gasto confirmando el recibido, pagar sin requisitos.

Después de **cada** operación revisa:

| # | Invariante |
|---|---|
| I1 | Ningún actor asigna más de lo que comprometió y le verificaron: saldo nunca negativo. |
| I2 | Ningún rubro pasa su tope por una asignación nueva. Solo un retiro de compromisos lo puede dejar excedido (C5, lo ya asignado se respeta) y mientras esté excedido su asignado no crece. |
| I3 | Puntos repartidos entre 0 y 10.000; ningún rubro negativo. |
| I4 | Por contrato, facturado ≤ valor; por rubro, pagado ≤ facturado ≤ asignado. |
| I5 | Solo se paga una factura de un contrato aceptado, con recibido completo, llamada hecha y sin alertas sin liberar. Proveedor tardío nunca por encima de su monto máximo. |
| I6 | Cero pesos fugados: comprometido y pagado coinciden con un modelo llevado aparte en la prueba, y lo asignado suma igual por actor, por rubro y por contrato. |
| I7 | Una operación rechazada no deja bloque en la cadena, y la cadena verifica (hash y huella del estado) cada 250 operaciones y al final. |

Si algo falla, el error trae la semilla, el paso y las últimas 15 operaciones.

### Cómo correrla

```bash
cd apps/api
# En la suite normal: 1.000 operaciones (15 a 30 s).
mvn test -Dtest=FuzzCuadreTest
# La corrida larga: 10.000 operaciones.
mvn test -Dtest=FuzzCuadreTest -Dfuzz.n=10000
# Repetir exactamente una corrida (la semilla se imprime al empezar):
mvn test -Dtest=FuzzCuadreTest -Dfuzz.n=10000 -Dfuzz.seed=<semilla>
```

Usa la base de pruebas (`TEST_DATABASE_URL`) y la vacía al empezar, como las demás pruebas.

### Resultado de la corrida larga

12 de diciembre de 2026, semilla `45303848218717`: **10.000 operaciones, cero invariantes rotas**, 659 s (unos 11 minutos; el costo crece con el tamaño de la cadena porque cada sello recalcula la huella de todas las tablas y la verificación recorre toda la cadena). Quedaron 10.186 bloques y la cadena verificó.

| Operación | Hechas | Rechazadas por una regla |
|---|---|---|
| asignar | 2.076 | 135 |
| facturar | 1.576 | 0 (las bloqueadas por F1/F2/F3/F6 también quedan como evidencia) |
| recibir | 908 | 336 |
| resolver alerta | 674 | 146 |
| comprometer | 580 | 0 |
| llamar | 512 | 281 |
| pagar | 494 | 436 |
| retirar | 392 | 1 |
| verificar | 189 | 196 |
| mover puntos | 150 | 425 |
| anular | 125 | 257 |
| crear rubro | 29 | 82 |

1.000 operaciones toman entre 15 y 30 s según la máquina.

## 2. Datos personales tapados antes de la IA

`RedactorPii` (`apps/api/src/main/java/com/hackcroma/ai/domain/RedactorPii.java`) se aplica justo antes de cada llamada HTTP a DeepInfra: chat (`DeepInfraChatModel`, con y sin stream), embeddings (`DeepInfraEmbeddingModel`) y el juez del asistente (`JuezDeepInfra`). Así lo cubren el lector de facturas, el asistente, el explicador de alertas y el RAG sin tocar cada uno.

Es determinista (expresiones regulares, sin modelo):

| Dato | Se reemplaza por | Cuándo |
|---|---|---|
| Correo | `[EMAIL]` | Siempre |
| Cédula | `[CEDULA]` | Solo detrás de una palabra que la anuncie: «cédula», «C.C.», «CC», «C.E.», «T.I.», «documento de identidad», «identificación», «pasaporte» |
| Teléfono | `[TEL]` | Con +57 o 0057; celular con separadores (300 123 4567); celular de 10 dígitos pegados (30x–35x) salvo que cerca diga $, valor, total, monto, precio, pesos, COP o NIT; cualquier número de 7 a 10 dígitos detrás de «tel», «cel», «teléfono», «móvil», «fijo», «WhatsApp» o «contacto» |

Se queda igual a propósito: NIT (`900.123.456-7`), valores con puntos (`35.000.000`), CUFE (96 hexadecimales, aunque empiece por `300…`), números de factura y contratos de SECOP. Las pruebas de estos casos están en `RedactorPiiTest`.

El costo de no tocar números sueltos: una cédula escrita sin la palabra que la anuncia pasa. Lo preferimos a dañar el NIT o el valor que la IA sí necesita leer.

## 3. Calibración humana de las alertas

Al resolver una alerta (`POST /alertas/{id}/liberar` o `/confirmar`) el revisor ahora manda un **motivo** además de la justificación (texto libre):

| Al confirmar | Al liberar (descartar) | En los dos |
|---|---|---|
| `riesgo_confirmado`, `sin_soporte` | `falso_positivo`, `justificado`, `dato_erroneo` | `otro` |

Sin motivo, o con uno que no corresponde a la decisión: `400 datos_invalidos`. El motivo queda en la columna `alerta.motivo` (migración `V20__calibracion_alertas.sql`) y en el bloque de la cadena que sella la decisión.

`GET /alertas/precision` devuelve, por tipo de alerta (regla): confirmadas, descartadas, abiertas, `precision = confirmadas / (confirmadas + descartadas)` (null si nadie ha decidido una) y el conteo por motivo. Solo cuentan las alertas que decidió una persona: las cerradas en cascada al confirmar otra del mismo proveedor, contrato o factura, y los rechazos automáticos, no tienen motivo y no entran. La tabla se ve en la pantalla `/alertas`.
