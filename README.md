# KUPO

**Ningún peso de la emergencia avanza si no cumple las reglas.** KUPO reúne el gasto de entidades, ONG y cooperantes, y revisa proveedores, topes y facturas **antes** de asignar y **antes** de pagar.

> [!NOTE]
> **La demo en línea se apagó el 14 de diciembre de 2026**, al terminar el GovTech Hackathon. Los enlaces a `kupo.lumak.co` de este README ya no abren. Para probar KUPO, córrelo en tu equipo: [Correr en local](#correr-en-local) toma unos minutos y no pide claves.

[Correr en local](#correr-en-local) · [Rutas](#rutas) · [Arquitectura](#arquitectura) · [Diseño](#diseño) · [Publicación](#publicación) · [El reto](https://hack.usecroma.com/retos/gasto-de-la-emergencia) · [Reglas completas](docs/requerimientos.md) · [Marco legal](docs/legal.md) · [Datos personales](https://kupo.lumak.co/privacidad)

## Recorrido del jurado en 2 minutos

Entra a [la demo](https://kupo.lumak.co/demo?rd=%2Finicio): no pide cuenta, los datos son ficticios y el **Tour de la demo** (en el menú) recorre todo en 15 pasos. El rol se cambia arriba, en «Actúas como».

| Criterio (peso) | Qué comprobar | Dónde hacer clic |
|---|---|---|
| **Impacto público** (30 %) | Que un sobrecosto, un proveedor atípico o una factura duplicada se frenan antes de girar, y que el cuadre se ve al instante | **Inicio**: la métrica del reto arriba (% del gasto con proveedor validado, rubro, factura y recibido) · **Presupuesto**: cuadre por rubro · **Facturas**: carga dos veces `factura-tanques.xml` (la segunda se bloquea por CUFE repetido) · **Proveedores**: los dos en revisión, con el dato que los frenó |
| **Solución técnica** (25 %) | El cupo es un porcentaje de un total que cambia: se recalcula con cada compromiso y un rubro que queda por encima de su tope bloquea lo nuevo | **Presupuesto**: retira el compromiso del cooperante y mira el rubro excedido, luego mueve puntos de la reserva · **Facturas**: sube un PDF y la IA lo lee · **Poner a prueba → Máquina del tiempo**: las reglas sobre 1.320 contratos reales de SECOP II |
| **Innovación** (20 %) | Valida antes, no después, y llega a la última milla que un formulario de «recibido» no ve | **Contratos**: abre la factura IN-412 (recibido en regla) y llama a los beneficiarios · contesta «no me llegó» y el pago se frena · **Entregas de ayuda**: el QR con que la comunidad confirma |
| **Viabilidad** (15 %) | Complementa a SECOP, cumple la Ley 1581, deja cada cambio auditable y se puede operar | **Auditoría**: verifica la cadena · [Datos personales](https://kupo.lumak.co/privacidad) y [términos](https://kupo.lumak.co/terminos) · con Google se ven los datos reales, y solo escribe quien tiene un cargo asignado · [despliegue por GitHub Actions](despliegue/README.md) |
| **Pitch** (10 %) | El ciclo completo con datos: proveedor validado, rubro con tope, asignación, factura, recibido y la alerta cuando algo no cuadra | El video y [la publicación](https://es.linkedin.com/posts/carlos-mora027_govtech-gesti%C3%B3ndelriesgo-softwarelibre-activity-7537919602111082496-oV0o) · o el **Tour de la demo** |

![Un contrato de botiquines con factura y recibido en regla, pero con el pago frenado: una familia dijo que no le llegó nada](docs/img/pago-frenado.png)

*Contrato, factura y recibido en regla. La familia dice que no le llegó nada y el pago se frena.*

## El problema, con datos

- Del sismo de agosto de 2026 hay **1.215 contratos en SECOP II por $297.663 millones, y el 89 % del valor fue por contratación directa** ([consulta del 12 de diciembre](docs/requerimientos.md#6-datos-reales)).
- Pasamos por nuestras reglas los contratos de SECOP II que carga KUPO, que son 1.320 porque su filtro es más amplio. **121 habrían quedado retenidos para revisión**, por $253.614 millones. De esos ya se habían pagado **$17.579 millones**.

«Retenido para revisión» no significa fraude: 100 de los 121 son contratos que valen más de 10 veces la mediana de su categoría, y eso lo tiene que mirar una persona. Se puede repetir en la app, en *Máquina del tiempo*.

## Cómo funciona

```mermaid
flowchart LR
  A["Presupuesto<br/>verificado"] --> B["Contrato<br/>cupo, proveedor, precio"]
  B --> C["Factura<br/>CUFE, NIT, valor"]
  C --> D["Recibido"]
  D --> E["Llamada<br/>a las familias"]
  E --> F["Pago"]
  F --> G["Auditoría"]
  B -. no cumple .-> X["Bloqueado,<br/>con el motivo"]
  C -. no cumple .-> X
  E -. no cuadra .-> Y["Pago frenado:<br/>decide el supervisor"]
```

Cada paso lo hace un cargo distinto: **coordinador, ordenador del gasto, supervisor y tesorero**. Quien contrata no confirma la entrega ni paga.

## Lo difícil: un cupo que se mueve

El tope de cada rubro es un porcentaje de un total que cambia con cada compromiso. Este es el recorrido de Agua con los datos de la demo:

| Qué pasa | Total | Tope de Agua | Asignado | Resultado |
|---|---|---|---|---|
| Punto de partida (30 %) | $1.000 M | $300 M | $280 M | Quedan $20 M |
| Piden un contrato de $60 M | $1.000 M | $300 M | $280 M | **Bloqueado:** faltan $40 M |
| Un cooperante retira $300 M | $700 M | $210 M | $280 M | **Rubro excedido por $70 M:** no admite contratos nuevos |
| El coordinador pasa a Agua los 10 puntos de reserva y 2 de Vías | $700 M | $294 M | $280 M | Vuelve a tener cupo: $14 M |

- **Lo ya asignado se respeta.** Un rubro excedido no anula contratos: frena los nuevos y muestra el excedente.
- **Nadie retira plata que ya contrató.** Solo su saldo libre.
- **Dos contratos simultáneos no gastan el mismo saldo.** El cupo se decide en una transacción que bloquea la emergencia.
- **Todo cambio de tope lleva motivo** y queda en la auditoría.

![Presupuesto por rubro: tope, asignado, facturado, pagado y disponible](docs/img/cupo.png)

## Qué frena

| Intento | Qué hace KUPO |
|---|---|
| Factura repetida | La bloquea por su CUFE, aunque cambie el número |
| Factura que supera el contrato, o con otro NIT | La bloquea y dice qué regla falló |
| Empresa recién creada, sin historial o con la dirección de otra | La deja en revisión: no recibe contratos |
| Precio más de 30 % por encima de la referencia | Retiene el contrato. Compara con la Tienda Virtual del Estado y ajusta por la distancia del municipio |
| Cotizaciones calcadas entre empresas vinculadas | Retiene el contrato si dos empresas juntan dos señales o más |
| Dos actores compran lo mismo para el mismo municipio | Retiene el segundo contrato |
| Ayuda que se cobró y no llegó | Frena el pago cuando las familias dicen que no recibieron |

En la app, *Poner a prueba* corre cinco fraudes contra las reglas reales y deshace todo al terminar.

## Para el jurado

| Criterio | Dónde verlo |
|---|---|
| **Impacto público** (30 %) | *Contratos*: cada compra de principio a fin, con lo que la frena. *Presupuesto*: el cuadre por rubro, al instante |
| **Solución técnica** (25 %) | El cupo de arriba, y [las pruebas](#qué-tan-probado-está) |
| **Innovación** (20 %) | [Se le pregunta a la familia antes de pagar](docs/llamada.md), con una cantidad que se compara con la factura. Si no le llegó, [la misma llamada le explica la petición, la veeduría y la tutela y le deja un borrador](docs/ciudadania.md). También: [fases que endurecen las reglas](docs/requerimientos.md#fases-de-la-urgencia-la-urgencia-que-se-vence) a medida que la urgencia pasa |
| **Viabilidad** (15 %) | Complementa a SECOP, no lo reemplaza. El marco legal dice [de qué norma sale cada regla](docs/legal.md#de-la-norma-a-la-regla) y qué es lectura nuestra |
| **Pitch** (10 %) | La [demo](https://kupo.lumak.co/demo) trae un recorrido guiado por todo el ciclo. [La publicación](https://es.linkedin.com/posts/carlos-mora027_govtech-gesti%C3%B3ndelriesgo-softwarelibre-activity-7537919602111082496-oV0o) busca un municipio para el piloto |

## Publicación

[Ver en LinkedIn](https://es.linkedin.com/posts/carlos-mora027_govtech-gesti%C3%B3ndelriesgo-softwarelibre-activity-7537919602111082496-oV0o), 13 de diciembre de 2026:

> Buscamos un municipio para poner a prueba KUPO.
>
> ¿Qué pasaría si una alcaldía pudiera verificar el gasto de una emergencia antes de pagarlo?
>
> Eso es lo que hace KUPO: ayuda a controlar el presupuesto disponible, verificar proveedores y facturas, y comprobar que las ayudas realmente lleguen a sus destinatarios.
>
> Desarrollamos KUPO durante el GovTech Hackathon 2026 y ahora queremos llevarlo a un escenario real: un piloto de tres meses con un municipio.
>
> ¿Por qué probarlo?
>
> Bajo costo: funciona en una sola máquina por menos de 60 USD al mes.
>
> Software libre: licencia GPL, sin dependencia tecnológica obligatoria del equipo desarrollador.
>
> Transparencia: consulta información de SECOP II y publica los contratos en el estándar abierto OCDS.
>
> Pero no queremos venderlo como una solución terminada. El piloto también permitirá conectar los registros de beneficiarios, validar consultas a la DIAN con facturas reales y ajustar las reglas de control junto con la entidad.
>
> Buscamos una alcaldía dispuesta a probar, validar y construir con nosotros una herramienta que ayude a gestionar mejor los recursos durante una emergencia.
>
> Si trabajas en una alcaldía, en gestión del riesgo o en cooperación, nos gustaría conversar contigo. Y si conoces a alguien que pueda estar interesado, ¡compártele esta publicación!
>
> 🔗 https://kupo.lumak.co
>
> Con Croma y Colombia Tech.
>
> #GovTech #GestiónDelRiesgo #SoftwareLibre #Transparencia #InnovaciónPública

## Rutas

Cada enlace entra a la demo y abre esa pantalla, sin registro.

| Etapa | Ruta | Qué se ve |
|---|---|---|
| **Portada** | [`/inicio`](https://kupo.lumak.co/demo?rd=/inicio) | El proceso por etapas y en qué va cada contrato |
| **Comprar** | [`/cupo`](https://kupo.lumak.co/demo?rd=/cupo) | Presupuesto por rubro: frena el contrato que se pase |
| | [`/proveedores`](https://kupo.lumak.co/demo?rd=/proveedores) | Cada empresa, revisada antes de contratarla |
| | [`/colusion`](https://kupo.lumak.co/demo?rd=/colusion) | Cotizaciones con señales de acuerdo entre empresas |
| **Entregar** | [`/entregas`](https://kupo.lumak.co/demo?rd=/entregas) | Quién entregó qué y qué hogar recibió dos veces |
| **Pagar** | [`/contratos`](https://kupo.lumak.co/demo?rd=/contratos) | Cada gasto paso a paso; al abrir uno, `/contrato/:id` |
| | [`/facturas`](https://kupo.lumak.co/demo?rd=/facturas) | Las facturas y lo que contestaron las familias |
| | [`/alertas`](https://kupo.lumak.co/demo?rd=/alertas) | Lo que no cuadra, para que decida una persona |
| **Rendir cuentas** | [`/geo`](https://kupo.lumak.co/demo?rd=/geo) | Dónde está la plata y dónde falta ayuda |
| | [`/cadena`](https://kupo.lumak.co/demo?rd=/cadena) | Cada movimiento, y si alguien lo cambió |
| **Poner a prueba** | [`/ataca`](https://kupo.lumak.co/demo?rd=/ataca) | Cinco fraudes contra las reglas reales |
| | [`/contrafactual`](https://kupo.lumak.co/demo?rd=/contrafactual) | Qué contratos del sismo habrían quedado en revisión |
| | [`/observacion`](https://kupo.lumak.co/demo?rd=/observacion) | Señales de riesgo en contratos de todo el país |

Sin sesión: la [página de presentación](https://kupo.lumak.co), el [ingreso](https://kupo.lumak.co/ingresar) y `/confirmar/:token`, que abre el vecino con el QR de su entrega. La API está en `https://api.kupo.lumak.co`: [estado](https://api.kupo.lumak.co/health), [guía para agentes](https://api.kupo.lumak.co/llms.txt) y [OpenAPI público](https://api.kupo.lumak.co/openapi-publico.json).

## Dónde hay IA

- Lee la factura en PDF y llena el formulario. Una persona confirma cada dato.
- Explica cada alerta en lenguaje claro.
- Conversa con la familia en la llamada, si se activa ElevenLabs. Si no, habla la voz del celular con un guion fijo.

**La IA nunca decide un pago.** Bloquean las reglas, y las alertas las resuelve una persona con su justificación.

## Arquitectura

```mermaid
flowchart TB
  W["Web<br/>Angular 22"] --> API
  T["Bot de Telegram"] --> API
  X["Extensión de Chrome<br/>sobre SECOP II"] --> API
  M["Servidor MCP<br/>solo lectura"] --> API
  API["API · Spring Boot 4 · Java 25<br/>reglas, alertas y permisos"] --> PG[("Postgres + PostGIS<br/>dinero, estados y auditoría")]
  API -. solo lectura .-> DW[("Datos abiertos<br/>SECOP I y II, RUES, SIIF,<br/>Tienda Virtual, UNGRD, APC")]
  API -.-> C["Croma<br/>DIAN, RUES, Procuraduría"]
  API -.-> IA["DeepInfra · ElevenLabs"]
```

- **Un solo motor.** Todas las entradas usan las mismas reglas de la API.
- **Un módulo por tema.** Cupo, proveedores, facturas, llamadas, alertas y los demás separan `domain` (reglas puras, sin Spring ni SQL), `application` y `infrastructure`. Las reglas se prueban solas y lo externo se cambia sin tocarlas ([guía](apps/api/README.md#cómo-está-organizado)).
- **Los movimientos de dinero van de a uno.** Cada uno bloquea la emergencia, aplica la regla y se sella en la misma transacción. Si algo falla, no queda nada a medias.
- **Sin respuesta no se aprueba a ciegas.** Sin precio de referencia o sin respuesta de la DIAN, queda en revisión. La excepción es la Procuraduría, que hoy no detiene la aprobación.
- **Auditoría encadenada.** Cada movimiento se guarda con el hash del anterior y una huella de los datos del gasto. Cambiar un contrato directo en la base rompe la verificación. Es una cadena de hashes en nuestra base, no una red distribuida.

## Diseño

La interfaz es un *monolito renacentista*: blanco y negro, esquinas rectas y bordes de un píxel. Sale de [Fiorino](apps/design-system/README.md), nuestro sistema de diseño, que lleva el nombre de la moneda de oro de Florencia.

- **El color siempre significa algo.** Ultramar es el dinero asignado; bermellón, bloqueado; ocre, en revisión; cardenillo, aprobado. El estado también va con texto o ícono.
- **Un contrato, una página.** De la factura a la auditoría sin cambiar de pantalla, con el paso que sigue a la vista.
- **El menú sigue el gasto.** La portada ordena las pantallas como se mueve la plata: comprar, entregar, pagar y rendir cuentas.
- **Movimiento corto.** Entre 140 y 280 milisegundos, y respeta a quien pide menos animación.

## Qué tan probado está

- Más de 500 pruebas en la API y 300 en la web. Incluyen contratos simultáneos sobre el mismo rubro.
- 10.000 operaciones al azar sin que se rompiera ninguna regla de dinero ([cómo](docs/blindaje.md)).
- Un [agente atacante](docs/red-team.md) lanzó 500 intentos de fraude: 231 bloqueados, 172 retenidos y **97 pasaron**. Esos huecos, como partir una compra o copiar una justificación, quedan en una cola con una regla propuesta para cerrarlos.

## Qué es simulado y qué falta

Cómo arranca un piloto, con qué sistemas del Estado se conecta (SIIF, SIGOB, DIAN por la plataforma de interoperabilidad), cuánto cuesta al mes y qué falta para producción: [docs/viabilidad.md](docs/viabilidad.md). Los contratos y pagos también salen en OCDS 1.1, el estándar de contratación abierta: `GET /ocds`.


- **La demo es ficticia:** actores, proveedores (NIT 999…), contratos y facturas. Los contratos de SECOP del mapa y de la máquina del tiempo sí son reales.
- **DIAN:** en la demo es simulada. La consulta en vivo por Croma está programada, pero no la hemos probado con una factura real.
- **Llamada:** suena en el celular de la demo, no por la red telefónica. En cada ronda, cuatro familias son simuladas y una responde en vivo.
- **Telegram y ElevenLabs** están programados, pero falta probarlos en condiciones reales.
- **El cargo se elige en pantalla solo en la demo.** Con datos reales sale del correo con el que se entra: cada correo tiene un solo cargo, y quien no tiene ninguno solo lee.
- **La auditoría no cubre todo:** las entregas a hogares y las cantidades que reportan las familias quedan por fuera de la huella general.
- **Propuestas nuestras, por acordar con la entidad:** los umbrales de las alertas, las fases y el ajuste de precio por distancia.
- **Datos personales:** en los contratos del sismo, las personas naturales salen como «Persona natural», sin documento. En las entregas de ayuda, la cédula se convierte en un seudónimo en el navegador y no llega al servidor ([cómo](docs/beneficiarios.md)).

## Marco legal

KUPO ayuda a comprobar estas normas antes de asignar y de pagar. No es un concepto jurídico: [el detalle](docs/legal.md) dice de qué artículo sale cada regla y qué es lectura nuestra.

| Norma | En KUPO |
|---|---|
| Ley 1523 de 2012 y Decreto 1420 de 2026 (Sentencia C-394 de 2026) | Cada contrato directo pide el acto que lo justifica, y la urgencia tiene fases con límite |
| Decreto 1379 de 2026 (Fondo Milagro) | Trazabilidad y requisitos antes de pedir un pago |
| Ley 80 de 1993 | Expediente de cada alerta para el control fiscal |
| Decreto 111 de 1996 y Decreto 1068 de 2015 | Sin respaldo no hay compromiso; sin recibido no hay pago |
| Ley 1474 de 2011 | El supervisor confirma la entrega; quien contrata no paga |
| Ley 1581 de 2012 y Decreto 1377 de 2013 | [Política de datos](https://kupo.lumak.co/privacidad), aviso antes de recogerlos y huellas en lugar de correos y cédulas |
| Ley 1712 de 2014 | El gasto y la auditoría se consultan; lo que toca a personas sale agregado o tapado |
| Ley 527 de 1999 | Auditoría encadenada, para comprobar que nada cambió después |

Responsable de los datos: equipo KUPO, lumak.colombia@lumak.co.

## Correr en local

Requiere Docker, Node 24 o 26, `curl` y `jq`. En Linux no hace falta Maven.

```bash
git clone https://github.com/Fozzy3/hack-govtech-2026-kupo.git && cd hack-govtech-2026-kupo
make dev    # base de datos y API en http://localhost:8080
make web    # web en http://localhost:4200 (otra terminal)
make demo   # carga los datos ficticios (con la API arriba y la base vacía)
make test   # pruebas de la API
```

Cuando `curl -s localhost:8080/health` trae `"status":"UP"`, abre <http://localhost:4200>: entra en modo demo, con el **Tour de la demo** en el menú.

Si el puerto 5432 ya está ocupado, mira antes [cómo cambiar los puertos](docs/empezar.md#correrlo-en-local).

El ciclo completo de la demo funciona sin claves. Para lo demás se crea un `.env` en la raíz solo con las variables que hagan falta ([`env.example`](env.example) trae valores de producción: no lo copies completo):

| Para | Variable |
|---|---|
| Leer facturas en PDF y explicar alertas | `DEEPINFRA_API_KEY` |
| Datos abiertos: mapa, precios de referencia, máquina del tiempo | `ANALISIS_DB_URL`, `ANALISIS_DB_USER` y `ANALISIS_DB_PASSWORD` |
| DIAN, RUES y Procuraduría en vivo | `CROMA_API_KEY` |

La API se documenta sola en http://localhost:8080/swagger-ui.html. Para trabajar en el back: [guía](apps/api/README.md) · [endpoints](docs/api.md) · [reglas y alertas](docs/reglas.md) · [modelo de datos](docs/modelo-datos.md).

## Documentación

Está en `docs/` y se compila con MkDocs Material (necesita Docker):

```bash
make docs-serve   # http://127.0.0.1:8000, recarga al guardar
make docs-build   # genera site/ y falla con cualquier enlace roto
```

La imagen web la compila y la publica en https://kupo.lumak.co/docs/. La guía visual está en https://kupo.lumak.co/sistema/.

## Más

[La llamada](docs/llamada.md) · [Ciudadanía](docs/ciudadania.md) · [Cómo se paga hoy](docs/como-se-paga.md) · [Datos](docs/datos.md) · [Extensión sobre SECOP](apps/extension/README.md) · [Bot de Telegram](apps/telegram/README.md) · [Radar ciudadano](docs/radar-ciudadano.md) · [Quién hace qué y dónde](docs/tres-w.md) · [MCP para agentes](apps/mcp/README.md) · [Despliegue](despliegue/README.md)

## Equipo

| Quién | Dónde |
|---|---|
| Juan Felipe Rodríguez Galindo | [juferoga.pro](https://juferoga.pro) · [GitHub](https://github.com/Juferoga) · [LinkedIn](https://www.linkedin.com/in/juferoga) |
| Carlos Mora | [carlosmora.page](https://carlosmora.page) · [GitHub](https://github.com/Fozzy3) |

## Seguridad y licencia

Para reportar una vulnerabilidad, mira [SECURITY.md](SECURITY.md). Las conexiones con la plataforma usan TLS 1.3 con intercambio de llaves poscuántico (ML-KEM-768 híbrido con X25519).

KUPO es software libre: puedes usarlo, estudiarlo, compartirlo y modificarlo bajo los términos de la [GNU General Public License, versión 2 o posterior](LICENSE) (`GPL-2.0-or-later`). Se distribuye sin ninguna garantía.
