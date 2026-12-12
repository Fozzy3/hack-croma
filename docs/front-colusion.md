# Colusión entre cotizaciones: guía para el front

Para quien construye la pantalla. Las respuestas de este documento salieron del motor, no son inventadas.

## Qué está listo y qué no

| Parte | Estado |
|---|---|
| Comparar cotizaciones (`POST /analisis/colusion`) | Funciona. No necesita el warehouse ni llaves. |
| Pantalla para ingresar las cotizaciones y ver el resultado | **Falta: es la tarea del front.** |
| Que un resultado en rojo mande el contrato a revisión | **No existe y está por decidir.** Hoy el resultado solo informa. |

El motor no guarda la comparación ni la deja en la auditoría. Si la persona recarga la página, se pierde.

## Qué necesita la pantalla

1. Un formulario con 2 a 20 cotizaciones de una misma compra.
2. Un botón para comparar.
3. El resultado: el nivel y, por cada señal, las dos empresas y la evidencia.

## Petición

`Api.post` de `core/api.ts` ya sirve: `api.post<Colusion>('/analisis/colusion', cotizaciones)`. El cuerpo es la lista directa, sin envolverla en un objeto.

```ts
interface Cotizacion {
  nit: string;
  razonSocial: string;
  direccion: string;
  propuesta: string;               // texto de la oferta, puede ir vacío
  precios: Record<string, number>; // ítem -> precio unitario en pesos enteros
}

interface Colusion {
  nivel: 'verde' | 'amarillo' | 'rojo';
  senales: {
    tipo: 'misma_direccion' | 'texto_copiado' | 'precios_calcados';
    proveedores: string[];         // razón social de las dos empresas
    evidencia: string;             // frase lista para mostrar
  }[];
}
```

| Campo | Regla |
|---|---|
| `nit` | De empresa: nueve dígitos que empiezan por 8 o 9. No se repite entre cotizaciones. |
| `razonSocial`, `direccion` | Obligatorios, máximo 500 caracteres, sin saltos de línea. |
| `propuesta` | Opcional, máximo 20.000 caracteres. Con menos de 20 palabras no se compara el texto. |
| `precios` | Al menos un ítem. Enteros mayores que cero, sin decimales. Ítems sin repetir. |

Los precios solo se comparan si las dos empresas comparten **tres ítems o más**. El nombre del ítem debe coincidir; no importan mayúsculas, tildes ni signos. Lo más seguro es que los ítems se escriban una sola vez, como filas de una tabla, y cada empresa llene su columna.

## Ejemplo en rojo

Empresas ficticias. La segunda cobra 5 % más en todo, copia el texto y comparte dirección:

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

Respuesta:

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

## Cómo mostrar el nivel

| Nivel | Cuándo sale | Texto sugerido |
|---|---|---|
| `verde` | Ninguna señal | Sin señales de acuerdo entre las empresas |
| `amarillo` | Ningún par junta más de una señal | Hay una señal por revisar |
| `rojo` | Un mismo par de empresas junta dos señales o más | Varias señales entre las mismas empresas |

En amarillo puede venir más de una señal, si son de pares distintos: en ese caso el texto va en plural.

- El nivel se escribe, no solo se pinta: el color solo no le sirve a quien no lo distingue.
- `evidencia` se muestra tal como llega. No hay que armar la frase en el front.
- Son señales de riesgo, no pruebas. Evitar «colusión comprobada», «fraude» o «culpables». La decisión es de una persona.
- Verde tampoco garantiza que no haya acuerdo: solo que estas tres pruebas no encontraron nada.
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

El mensaje no dice cuál cotización falló, así que conviene validar cada campo en el formulario antes de enviar.

## Por decidir

Propuesta: que un resultado en rojo mande el contrato a revisión, como las demás alertas. Si se aprueba, cambia el motor y se actualiza esta guía. Mientras tanto, la pantalla **no debe decir** que el contrato quedó retenido.

Las reglas y umbrales están en [requerimientos.md](requerimientos.md).
