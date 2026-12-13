# Llamada al beneficiario antes de pagar

Con el recibido completo y sin alertas, **Llamar**, en la página del contrato, lanza una ronda de cinco familias: cuatro respuestas simuladas y una en vivo, que suena en el celular de esa misma página y conecta de una vez con el asistente. El asistente pregunta y anota; una regla decide y, si algo no cuadra, lo mira el supervisor.

## La llamada verifica, no pregunta

«¿Recibió la ayuda?» se contesta con un sí aunque no haya llegado nada. Por eso la llamada pide un **hecho que se compara con la factura**:

- **Cuántos llegaron:** «¿Cuántas unidades de «Agua en bloque» llegaron a su hogar?».
- **Un atributo que se ve**, solo si la línea de la factura lo trae: marca, color, tamaño o presentación («¿Y de qué marca eran?»). Sale de `{"atributoTipo": "marca", "atributo": "Cristal"}` al lanzar la ronda (`POST /facturas/{id}/llamadas`, cuerpo opcional) o de la unidad de la factura si dice cómo se ve («bolsa de 6 litros»). Con unidad genérica («unidad», «contrato») se pregunta solo la cantidad.

Lo esperado **nunca** se le dice a quien contesta: `/llamadas/entrante` y las variables del agente llevan la pregunta, la unidad y el *tipo* de atributo, no la cantidad ni el valor. `GET /llamadas` muestra lo esperado solo de las llamadas ya contestadas. Después se compara (`Cotejo`):

| Reporta | Veredicto | Qué pasa con el pago |
|---|---|---|
| Lo esperado, o menos dentro de la tolerancia (`LLAMADAS_TOLERANCIA`, 10 %) | `confirmado` | Se puede pagar |
| Menos, fuera de la tolerancia | `entrega_incompleta` | Alerta con la diferencia («reporta 6 de 10: faltan 4») y pago frenado |
| 0 | `no_recibio` | Alerta `beneficiario_no_recibio` y pago frenado |
| La cantidad bien, otro atributo | `atributo_distinto` | Alerta con lo dicho y lo facturado |
| No sabe | — | Queda anotado; no lo frena |
| No contesta | — | Queda pendiente. Con **No contestan** se cierra la ronda y decide el supervisor |

Si no dice el atributo se compara solo la cantidad. De más no frena. Las respuestas de antes (`{"respuesta": "si"}` sin cantidad) siguen valiendo, con la regla de antes.

En la demo la factura se reparte por igual entre las cinco familias de la ronda (10 unidades → 2 por familia). **Las cuatro simuladas cuadran, salvo** cuando la entrega suma dos o más puntos de riesgo sin contar el monto (ver el peso en el sorteo; p. ej. dos alertas abiertas del proveedor, o cotizaciones en rojo): entonces una familia simulada reporta la mitad, otra (si hay atributo) dice «otra», y tres comparten un teléfono ficticio. Es para mostrar las alertas; no es un dato.

En Facturas, la pestaña **Respuestas de las familias** muestra por ronda la pregunta, esperado contra reportado, el veredicto y los teléfonos compartidos.

## Mismo teléfono, varias familias

Si el mismo teléfono es el contacto de `LLAMADAS_UMBRAL_FAMILIAS` (3) familias o más, se abre la alerta `telefono_compartido` en la factura: puede haber beneficiarios repetidos o inexistentes. El número **no se guarda**: se compara el HMAC-SHA256 del número normalizado (solo dígitos, con 57 si es un celular de 10 dígitos) con la llave `LLAMADAS_SAL_TELEFONO`, que no está en la base. La evidencia lleva los primeros 12 caracteres de la huella. En la demo las huellas salen de los teléfonos ficticios de las familias simuladas. La llave de desarrollo es pública: en despliegue, `openssl rand -hex 32`. Cambiarla hace que las huellas viejas no se comparen con las nuevas.

## Los dos modos

| Modo | `LLAMADAS_ELEVENLABS` | Quién habla |
|---|---|---|
| **Demo** (por defecto) | `false` | La voz del propio celular, gratis y con guion fijo |
| **Prod** | `true` | ElevenLabs, con conversación libre. Gasta los minutos del plan |

[![Recorrido de la llamada al beneficiario, tal como está programada hoy. Cuando la factura tiene el recibido completo y ninguna alerta abierta, el supervisor lanza una ronda de cinco familias: cuatro respuestas simuladas y una en vivo. Con datos reales suena una sola llamada en vivo, sin simuladas. Habla la voz del celular o, si está configurado, ElevenLabs. Se pregunta cuántas unidades llegaron y, si la factura lo trae, la marca o la presentación; nunca se dice lo esperado. Una regla compara la respuesta con la factura, con 10 % de tolerancia. Si cuadra, el veredicto es confirmado y el pago puede seguir. Si no cuadra, se abre una alerta, por beneficiario_no_recibio, entrega_incompleta, atributo_distinto, telefono_compartido o sin_respuesta, y el pago se frena. El supervisor la libera, y el pago puede seguir, o la confirma, y la factura queda rechazada. Si la familia dice que no recibió o recibió menos, se puede preparar un borrador de denuncia con los datos del caso y sin datos de la familia. KUPO nunca lo envía: la persona lo lleva a la Personería, la Contraloría, la Procuraduría o la Fiscalía.](diagramas/llamada-rutas.svg)](diagramas/llamada-rutas.svg)

Fuente editable: [`diagramas/llamada-rutas.json`](diagramas/llamada-rutas.json).

En prod, si ElevenLabs no conecta en 8 segundos, falla o corta apenas empieza, **sigue la voz del celular**. Si tampoco se entiende la respuesta, quedan los botones en pantalla. La bandera cambia la voz, no los datos: las cuatro respuestas simuladas siguen en ambos modos.

## Usarla desde un celular

1. Android con Chrome, conectado por USB y con la depuración USB activa.
2. En el Chrome del computador: `chrome://inspect/#devices` → **Port forwarding** → `4200` a `localhost:4200` y `8080` a `localhost:8080`.
3. En el celular: `http://localhost:4200/contratos` → abrir el contrato → **Llamar** → permitir el micrófono. Quien llama contesta ahí mismo.

El micrófono solo funciona en `localhost` o con `https`. Si la API tiene `API_TOKEN`, el celular también lo necesita (ver `core/api.ts`).

## Configurar ElevenLabs

1. Crear un agente en español, elegir la voz y dejarlo **público** (sin autenticación). En su lista de dominios permitidos, poner solo los nuestros.
2. Primer mensaje: `Buenas, ¿hablo con {{nombre}}? Le habla Lucía, asistente virtual de verificación de ayudas. ¿Tiene un minuto?`
3. Crear una herramienta de tipo **Client** llamada `registrar_respuesta`, con tres parámetros opcionales: `cantidad` (número: cuántas dijo que llegaron), `atributo` (texto: lo que dijo del atributo) y `respuesta` (texto: solo `no_sabe` si no sabe cuántas). Marcar **Wait for response**.
4. Activar la herramienta para terminar la llamada y limitar su duración a dos minutos, si el panel lo permite.
5. En el `.env`: `LLAMADAS_ELEVENLABS=true` y `ELEVENLABS_AGENT_ID=<id del agente>`. Reiniciar la API.

Instrucciones del agente:

```text
Eres Lucía, asistente virtual de verificación de ayudas de emergencia en Colombia. Hablas con
{{nombre}}, con calidez, respeto y frases cortas, de usted. Si te preguntan, dices que eres un
asistente virtual, no una persona.

Tu única tarea es saber cuántas {{unidad}} de {{item}} llegaron al hogar de {{nombre}}, en
{{municipio}}. No sabes cuántas debían llegar: nunca sugieras una cifra ni preguntes «¿le llegaron X?».

1. Si puede hablar, di que estamos verificando una entrega de ayudas y pregunta cuántas {{unidad}}
   de {{item}} llegaron a su hogar. Pide el número.
2. Si {{atributo}} no es «ninguno», pregunta de qué {{atributo}} eran. No des opciones.
3. Si la respuesta no es clara, pregunta de otra forma una sola vez.
4. Repite lo que entendiste (la cantidad y, si lo dijo, el {{atributo}}) y pide que lo confirme.
5. Solo cuando lo confirme, usa registrar_respuesta con cantidad (0 si no llegó nada) y atributo.
   Si no sabe cuántas, usa registrar_respuesta con respuesta no_sabe.
6. Agradece, di que queda registrado, despídete y termina la llamada. No digas si cuadra o no.

Si no puede hablar o no es la persona, discúlpate y termina sin registrar nada.
Nunca pidas cédula, claves, dirección ni datos bancarios. Nunca prometas ayudas, pagos ni
fechas, ni acuses a nadie. Si cuenta un problema o una emergencia, lamenta la situación y di
que debe comunicarse con su alcaldía. No hables de otros temas.
```

## Si no llegó: qué puede hacer la persona

Con `no_recibio` o `entrega_incompleta`, la llamada sigue: explica el derecho de petición, la veeduría y la tutela, deja elegir y abre un caso con borrador. Está en [Ciudadanía](ciudadania.md).

## A quién se llama: sorteo verificable

El sorteo dice, a la vista de todos, a quién le toca la llamada. **Hoy es una recomendación verificable: no lanza ni impide llamadas.** Con cualquier factura, la llamada sigue siendo obligatoria para pagar.

Según la regla, se llama a **toda entrega desde `LLAMADAS_MONTO_SIEMPRE` pesos** (50 millones por defecto) **y, del resto, a cada una con probabilidad `LLAMADAS_PORCENTAJE` % × su peso de riesgo** (10 % × peso, hasta 100 %), por sorteo con compromiso previo.

**Peso de riesgo** (`PesoRiesgo`), con los datos del momento de comprometer:

| Señal | Suma |
|---|---|
| Alertas abiertas del proveedor | 1 por alerta, hasta 2 |
| Empresa con menos de seis meses | 1 |
| Última comparación de cotizaciones del contrato en amarillo / rojo | 1 / 2 |
| Precio unitario sobre la referencia / más de 30 % sobre ella | 1 / 2 |
| Total desde la mitad de `LLAMADAS_MONTO_SIEMPRE` | 1 |

Peso = 1 + señales, hasta 6. Sin señales, peso 1. Una señal no es un fraude; solo sube la probabilidad de verificar.

1. **Comprometer** (`POST /llamadas/sorteos`, coordinador): fija la lista de entregas que cubre (facturas sin bloqueo) con su peso, y sella en la cadena el SHA-256 de una semilla al azar de 32 bytes, la huella de la lista y la **huella de los pesos**. Los pesos quedan congelados: abrir o cerrar alertas después no cambia a quién le toca. La semilla no sale por la API.
2. **Revelar** (`POST /llamadas/sorteos/{id}/revelar`, supervisor): sella la semilla y la huella de la selección.
3. **Ver** (`GET /llamadas/sorteos`): regla, hash, semilla, entregas con su peso y sus señales, selección con puntaje y umbral, y `verificado` (la semilla da el hash, los pesos dan su huella y el compromiso está en la cadena antes que la revelación).

Solo hay un sorteo pendiente a la vez y cada compromiso queda en la cadena: repetir hasta que salga lo conveniente se nota. Las entregas que llegan después del compromiso esperan al siguiente sorteo.

Cualquiera lo recalcula sin nuestro código:

```bash
S=<semilla revelada>
printf %s "$S" | sha256sum                      # debe dar el hash comprometido
h=$(printf %s 17 | openssl dgst -sha256 -hmac "$S" | awk '{print $NF}')
echo $(( 16#${h:0:8} % 10000 ))                 # la factura #17 sale si da menos de min(10000, porcentaje × 100 × peso)
```

Huella de la lista: SHA-256 de una línea `id:total` por entrega, en orden. Huella de los pesos: SHA-256 de una línea `id:peso` por entrega, en orden (`printf '17:3\n18:1\n' | sha256sum`). Huella de la selección: SHA-256 de los ids separados por coma. Los sorteos anteriores a los pesos no tienen huella de pesos: todas pesaban 1.

ponytail: la semilla la pone el servidor, que la guarda hasta revelarla. Para no confiar ni en él, mezclarla con un faro público de azar (drand) publicado después del compromiso.

## Denuncia asistida

Si la familia dice que no recibió (`no_recibio`) o que recibió menos (`entrega_incompleta`), la página del contrato y la pestaña «Respuestas de las familias» ofrecen **Preparar denuncia**. `GET /llamadas/{id}/denuncia` devuelve:

- **A quién acudir**, con nombres oficiales y sitios raíz, sin rutas internas que cambien:
  - Personería de <municipio>: primero. Recibe quejas ciudadanas y orienta la veeduría. No inventamos su dirección ni su URL.
  - Contraloría General de la República (www.contraloria.gov.co): posible daño fiscal. Se marca como recomendada cuando la factura ya está pagada.
  - Procuraduría General de la Nación (www.procuraduria.gov.co): conducta de servidores públicos.
  - Fiscalía General de la Nación (www.fiscalia.gov.co): si hubo un delito.
- **Un borrador en Markdown** con los datos del caso: municipio, entidad que contrató, proveedor, ítem, asignación, número y CUFE de la factura, cantidad facturada, lo que le correspondía a la familia y lo que reportó, alerta abierta, bloque de la cadena y su huella SHA-256.

Sin datos de la familia: ni nombre, ni teléfono, ni su código en la lista de la entidad. Los campos de quien presenta quedan entre corchetes para que los llene ella, si quiere. El borrador se edita, se copia o se descarga en el navegador. **La plataforma nunca lo envía.** Con `aplica: false` (por ejemplo, `confirmado`) no hay borrador.

En Telegram, el recibo de `/reportar` para «no llegó», «incompleto» o «cobro indebido» agrega la misma orientación.

## Límites

- **La ronda de la demo es una simulación.** Las cuatro respuestas simuladas siguen; llamar de verdad necesita la lista de beneficiarios de la entidad, con permiso para llamarlos, y con lo que le tocaba a cada familia (aquí se reparte la factura por igual).
- La familia es un código por ronda (`F12-3`). Con la lista real, el código de la entidad: así una misma familia en dos facturas cuenta una vez para el teléfono compartido.
- Lo reportado y el veredicto no entran a la huella de estado de la auditoría: van en el texto sellado de cada respuesta («reportó 6 de 10 | entrega_incompleta»). Cambiarlos en la base no rompe la cadena, pero ya no coincide con lo sellado.
- El repositorio es público: no poner nombres ni teléfonos reales. El nombre ficticio no se guarda ni va a la auditoría, pero en modo prod sí viaja a ElevenLabs.
- En la llamada del navegador la respuesta la envía el propio navegador y alguien podría falsificarla.
- Chrome puede mandar el audio a Google para transcribirlo.
- Sin llamada no se paga. Si nadie contesta, el supervisor decide con una justificación.
