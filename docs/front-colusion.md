# Colusión entre cotizaciones: guía para el front

Las respuestas de este documento salieron del motor, no son inventadas.

## Qué está listo

| Parte | Estado |
|---|---|
| Comparar cotizaciones (`POST /analisis/colusion`) | Funciona. No necesita el warehouse ni llaves. |
| Pantalla `/colusion` (menú «Cotizaciones») | **Hecha.** Formulario de 2 a 20 cotizaciones, botón Comparar, semáforo y evidencia por par. |
| Guardar la comparación y dejarla en la auditoría | **Hecho.** Con `X-Rol` se guarda y se sella en la cadena; la pantalla lista las guardadas. |
| Que un resultado en rojo mande el contrato a revisión | **Hecho.** Al asignar con cotizaciones en `/cupo`, rojo retiene la asignación; amarillo solo alerta. |
| Cuarta señal: mismo representante legal | **Hecha.** Campo opcional; solo se compara la huella SHA-256 del documento. |
| Quinta señal: vinculadas en el registro | **Hecha.** Sale de la red de proveedores, no del formulario. Ver «Red de proveedores». |
| Pestaña «Red» en `/colusion` y enlace desde `/proveedores` | **Hecha.** Grafo SVG a mano, sin librerías, y la misma información en texto. |

Código: `apps/web/src/app/features/colusion/` (página, editor de cotizaciones y resultado). El editor se usa también dentro de «Nueva asignación» en `/cupo`, en un bloque plegable «Cotizaciones que compitieron (opcional)».

## Peticiones

| Petición | Qué hace |
|---|---|
| `POST /analisis/colusion` sin `X-Rol` | Solo analiza y responde `{nivel, senales}`. No guarda nada. |
| `POST /analisis/colusion` con `X-Rol` | Analiza, guarda y sella. Responde además `id`, `asignacionId` (null), `proveedores`, `huella` y `creadaEn`. `Api.post` ya manda el rol. |
| `GET /analisis/colusion` | Las últimas 100 comparaciones guardadas, la más nueva primero. |
| `GET /analisis/colusion/asignacion/{id}` | La comparación guardada con esa asignación; 404 si no trajo cotizaciones. |
| `POST /asignaciones` con `cotizaciones` | Igual que antes, más la lista opcional `cotizaciones` (mismo formato). Ver «La compuerta». |

El cuerpo de `/analisis/colusion` es la lista directa, sin envolverla en un objeto.

```ts
interface Cotizacion {
  nit: string;
  razonSocial: string;
  direccion: string;
  propuesta: string;               // texto de la oferta, puede ir vacío
  precios: Record<string, number>; // ítem -> precio unitario en pesos enteros
  representante?: string;          // opcional: huella SHA-256 (64 hex) o documento del representante legal
}

interface Comparacion {
  nivel: 'verde' | 'amarillo' | 'rojo';
  senales: {
    tipo: 'misma_direccion' | 'texto_copiado' | 'precios_calcados' | 'mismo_representante' | 'red_vinculada';
    proveedores: string[];         // razón social de las dos empresas
    evidencia: string;             // frase lista para mostrar
  }[];
  // Solo si se guardó:
  id?: number;
  asignacionId?: number | null;
  proveedores?: { nit: string; razonSocial: string }[];
  huella?: string;                 // SHA-256 de la evidencia, la misma que va en la cadena
  creadaEn?: string;
}
```

| Campo | Regla |
|---|---|
| `nit` | De empresa: nueve dígitos que empiezan por 8 o 9. No se repite entre cotizaciones. |
| `razonSocial`, `direccion` | Obligatorios, máximo 500 caracteres, sin saltos de línea. |
| `propuesta` | Opcional, máximo 20.000 caracteres. Con menos de 20 palabras no se compara el texto. |
| `precios` | Al menos un ítem. Enteros mayores que cero, sin decimales. Ítems sin repetir. |
| `representante` | Opcional. Vacío no se compara. |

Los precios solo se comparan si las dos empresas comparten **tres ítems o más**. El nombre del ítem debe coincidir; no importan mayúsculas, tildes ni signos. Por eso el formulario escribe los ítems una sola vez y cada empresa pone su precio.

## Mismo representante legal

Sin cédulas (docs/legal.md). El documento se normaliza (sin puntos, guiones ni espacios, en mayúsculas) y se compara su SHA-256:

- La pantalla calcula la huella en el navegador (`crypto.subtle`) y manda solo los 64 caracteres. Sin `crypto.subtle` (http fuera de localhost) manda el documento normalizado y la huella la calcula el back.
- Si ya llega una huella (64 hex, como la puede mandar el RUES por Croma), se usa tal cual.
- La evidencia dice «Las dos empresas tienen el mismo representante legal (se comparó la huella del documento, no el número).» No muestra ni el número ni la huella.
- No se guarda ni el documento ni su huella: la huella de un número de diez dígitos se puede revertir probando todos.

## Red de proveedores

`GET /analisis/red?nit=900123456&unspsc=24` (`unspsc` opcional: lo que se compra ahora, segmento de 2 dígitos o código de 8). Solo lectura, no guarda nada, no necesita `X-Rol`. Responde lo que haya aunque no estén ni el warehouse ni Croma.

```ts
interface Red {
  raiz: string;                    // el NIT consultado, normalizado
  nodos: { nit: string; razonSocial: string | null; nivel: 0 | 1 | 2; matricula: string | null; ciiu: string | null;
           actividad: string | null; fuente: string;
           banderas: { tipo: 'creada_despues_sismo' | 'objeto_incoherente'; evidencia: string }[] }[];
  aristas: { origen: string; destino: string;
             vinculos: { tipo: 'mismo_representante' | 'socio_comun' | 'mismo_telefono' | 'misma_direccion' | 'cotizan_juntas';
                         evidencia: string }[] }[];
  fuentes: string[];               // «Registro simulado», «RUES (Croma)», «Datos abiertos (SECOP, RUES)»…
  recortada: boolean;              // más de 40 empresas: se muestran las primeras
}
```

| Vínculo | De dónde sale |
|---|---|
| `mismo_representante`, `socio_comun`, `mismo_telefono` | RUES por Croma (con clave; en vivo para la raíz y 5 vecinas como máximo, el resto desde la caché de 24 h) o el registro simulado. Solo huellas SHA-256: ni el documento, ni el número, ni la huella salen en la respuesta. Un representante de una que es socio de otra cuenta como socio común. |
| `misma_direccion` | RUES por Croma, `mart.v_direccion_repetida` del warehouse (2 a 20 empresas), lo declarado al inscribirse o el registro simulado. Se normaliza como en la comparación. |
| `cotizan_juntas` | Comparaciones guardadas en `comparacion_colusion`. Solo con la empresa consultada. Es normal entre competidores: la línea va punteada y no cuenta para la quinta señal. |

Las ficticias (999…) solo se ligan con ficticias; las reales, con reales. La red llega hasta dos saltos desde la consultada.

**Banderas** (por empresa):

- `creada_despues_sismo`: matrícula el 10 de agosto de 2026 o después. Fuente: RUES por Croma, `core.dim_proveedor.fecha_matricula` o, si no hay más, la fecha de creación declarada al inscribirse.
- `objeto_incoherente`: la actividad CIIU no corresponde a lo que vende (segmentos UNSPSC de sus últimos 50 contratos en SECOP, o `unspsc` para la consultada). Tabla en `colusion/domain/ObjetoSocial.java`, **conservadora**: solo evalúa servicios especializados (software 62-63, edición y medios 58-60, finanzas 64-66, inmobiliarias 68, jurídicas y consultoría 69-70, publicidad 73, veterinarias 75, viajes 79, educación 85, salud 86, arte, juegos y deporte 90-93) contra bienes físicos, obras y servicios operativos (UNSPSC 10-31, 40-42, 46-53, 56, 70-78). El comercio (45-47), la industria, la construcción y las ONG nunca se marcan; tecnología, oficina y servicios profesionales (43-45, 55, 60, 80-95) tampoco. Ejemplo: CIIU 6201 (software) vendiendo UNSPSC 24 (tanques).

**Quinta señal en la comparación**: si dos cotizantes están ligados en el registro (representante, socio, teléfono o dirección registrada), sale `red_vinculada` con la evidencia «Según el registro, las dos empresas tienen el mismo representante legal y comparten un socio.» No repite lo que ya dijo otra señal del par (si ya salió `misma_direccion` por el formulario, no la vuelve a contar) y cuenta como una señal más para el nivel. Solo mira vínculos directos, no los de dos saltos. Aplica también en la compuerta al asignar.

**Demo**: el registro simulado trae un anillo de cuatro ficticias. `999000001` Acueductos y `999000002` Filtros comparten representante y dirección; Filtros y `999000007` Software, un socio y el teléfono; Software y `999000008` Tanques, dirección y un socio; Tanques y Acueductos, el teléfono. Software se matriculó en septiembre de 2026 y vende tanques con CIIU 6201. El botón «Cargar ejemplo» de la comparación (Acueductos y Filtros) ya sale con la quinta señal.

## La compuerta al asignar

Si `POST /asignaciones` trae `cotizaciones`, se comparan antes de tomar el candado (datos malos: 400 y no se guarda nada):

| Nivel | Qué pasa con la asignación | Alerta |
|---|---|---|
| `verde` | Pasa como siempre | Ninguna |
| `amarillo` | Pasa y usa el cupo | `colusion_amarillo`. Liberarla solo cierra la alerta; rechazarla rechaza el contrato y libera el cupo. |
| `rojo` | `estado: "revision"`: no usa cupo | `colusion_rojo`. El supervisor la libera (pasa al cupo si alcanza) o la rechaza, como las demás. |

En los tres casos la comparación se guarda con su `asignacionId` y se sella en la cadena:

```
colusión #7 rojo | asignación #12 | 2 cotizaciones | 3 señales | evidencia sha256 9f2c… | rol ordenador | estado …
```

Si otra regla bloquea la asignación (C1, C2, P1, P2), la comparación también se guarda y se sella, pero no abre alerta: el contrato ya está bloqueado.

La evidencia de la alerta resume el nivel y, por cada par, sus señales: «Cotizaciones en rojo (comparación #7). Acueductos Ejemplo S.A.S. y Filtros Ejemplo S.A.S.: misma dirección, texto copiado, precios calcados.»

## Ejemplo en rojo

Empresas ficticias (botón «Cargar ejemplo» en `/colusion`). La segunda cobra 5 % más en todo, copia el texto y comparte dirección:

```json
[
  {
    "nit": "999000001",
    "razonSocial": "Acueductos Ejemplo S.A.S.",
    "direccion": "Calle 10 # 5-20",
    "propuesta": "Ofrecemos el suministro de tanques de agua potable para las familias afectadas por el sismo con entrega en diez días y garantía de un año en todos los municipios",
    "precios": { "Tanque 2.000 L": 1100000, "Filtro": 120000, "Manguera": 45000 }
  },
  {
    "nit": "999000002",
    "razonSocial": "Filtros Ejemplo S.A.S.",
    "direccion": "Cll 10 No. 5-20",
    "propuesta": "Ofrecemos el suministro de tanques de agua potable para las familias afectadas por el sismo con entrega en diez días y garantía de un año en todos los municipios",
    "precios": { "Tanque 2.000 L": 1155000, "Filtro": 126000, "Manguera": 47250 }
  }
]
```

Respuesta sin `X-Rol`:

```json
{
  "nivel": "rojo",
  "senales": [
    {
      "tipo": "misma_direccion",
      "proveedores": ["Acueductos Ejemplo S.A.S.", "Filtros Ejemplo S.A.S."],
      "evidencia": "Las dos empresas registran la misma dirección."
    },
    {
      "tipo": "texto_copiado",
      "proveedores": ["Acueductos Ejemplo S.A.S.", "Filtros Ejemplo S.A.S."],
      "evidencia": "Las propuestas coinciden en el 100 % de sus frases de tres palabras."
    },
    {
      "tipo": "precios_calcados",
      "proveedores": ["Acueductos Ejemplo S.A.S.", "Filtros Ejemplo S.A.S."],
      "evidencia": "Filtros Ejemplo S.A.S. cobra 5,0 % más que Acueductos Ejemplo S.A.S. en cada uno de los 3 ítems que comparten."
    }
  ]
}
```

Sin señales responde `{"nivel":"verde","senales":[]}`.

## Cómo se muestra el nivel

| Nivel | Cuándo sale | Texto en pantalla |
|---|---|---|
| `verde` | Ninguna señal | Verde: sin señales de acuerdo entre las empresas |
| `amarillo` | Ningún par junta más de una señal | Amarillo: hay señales por revisar |
| `rojo` | Un mismo par de empresas junta dos señales o más | Rojo: varias señales entre las mismas empresas |

- El nivel se escribe, no solo se pinta: el color solo no le sirve a quien no lo distingue.
- Las señales se agrupan por par, primero el que junta más. `evidencia` se muestra tal como llega.
- Son señales de riesgo, no pruebas. Evitar «colusión comprobada», «fraude» o «culpables». La decisión es de una persona.
- Verde tampoco garantiza que no haya acuerdo: solo que estas cinco pruebas no encontraron nada.
- La comparación suelta en `/colusion` no retiene ningún contrato; la pantalla lo dice y manda a `/cupo`.
- Para la demo, solo empresas ficticias.

## Errores

Los datos inválidos responden 400 con `{"error": "..."}`. El mensaje ya viene en español y se puede mostrar:

| Caso | Mensaje |
|---|---|
| Una sola cotización | se comparan entre 2 y 20 cotizaciones |
| NIT repetido | cada cotización debe ser de un proveedor distinto |
| NIT que no es de empresa | el NIT debe ser de una empresa: nueve dígitos que empiezan por 8 o 9 |
| Sin precios | faltan los precios de una cotización |
| Precio en cero | cada precio debe ser mayor que cero |
| Precio con decimales | faltan datos o tienen un formato inválido |

El mensaje del back no dice cuál cotización falló; por eso el formulario valida antes de enviar y sí lo dice (`armar` en `features/colusion/colusion.ts`, con pruebas en `colusion.test.mjs`).

Las reglas y umbrales están en [requerimientos.md](requerimientos.md).
