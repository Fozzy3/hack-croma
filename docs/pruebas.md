# Pruebas

<p class="kupo-eyebrow">Qué se probó, cómo y qué no</p>

Esta página dice qué cubren las pruebas y qué queda sin cubrir. Los conteos salen de contar las pruebas en el código; no se volvieron a correr las suites para escribirla.

## Qué corre en cada cambio

El workflow `ci` corre en cada push a `main` y en cada pull request. Tiene seis trabajos:

| Trabajo | Qué hace |
| --- | --- |
| `secretos` | Busca secretos con gitleaks |
| `back` | Levanta Postgres, compila la API y corre sus pruebas. Publica un resumen de cobertura con JaCoCo |
| `front` | `npm test` y `npm run build` |
| `bot` | Pruebas del bot de Telegram, con `unittest` |
| `mcp` | Pruebas del servidor MCP, con `unittest` |
| `extension` | Valida el manifiesto y la sintaxis de los archivos |

El workflow `seguridad` corre en cada push, en los pull requests y los lunes: revisa los workflows con actionlint y zizmor, y las dependencias y la imagen de la API con Trivy.

## Qué se probó

| Capa | Pruebas | Qué cubren |
| --- | --- | --- |
| API | 87 clases de prueba y unos 418 métodos (412 `@Test` y 6 parametrizados) | Reglas de cada módulo, controladores, cadena de auditoría y sello de tiempo, k-anonimato, filtros de límites y token, cargos, modo de datos, IA y asistente |
| Web | 23 archivos de pantallas y 22 de lógica, unas 260 pruebas | Pantallas de cupo, contrato, facturas, alertas, llamada, radar y veeduría; utilidades, sesión y seudónimo |
| Bot de Telegram | 42 pruebas | El canal del asistente y de los reportes |
| MCP | 22 pruebas | Arranque, consultas y limpieza de datos |
| Extensión | Ninguna | Solo se valida el manifiesto y que los `.js` tengan sintaxis correcta |

El README reporta 502 pruebas en la API y 276 en la web en su última corrida. El conteo de arriba no expande los casos de las pruebas parametrizadas, y por eso queda por debajo.

## Lo que más importa: el dinero

El cupo es lo que no puede fallar, y tiene tres pruebas propias:

| Prueba | Qué comprueba | Resultado documentado |
| --- | --- | --- |
| Propiedades, `FuzzCuadreTest` | Miles de operaciones al azar contra los servicios y la base reales. Tras cada una revisa siete invariantes: saldo nunca negativo, ningún rubro sobre su tope, cero pesos fugados y cadena íntegra | 10.000 operaciones el 12 de diciembre de 2026, cero invariantes rotas. La suite normal corre 1.000. Detalle en [Blindaje](blindaje.md#1-prueba-de-propiedades-del-cuadre-fuzzing) |
| Carga, `make carga` | 500 asignaciones, 50 a la vez, contra un rubro donde caben 100 | Debe entrar exactamente 100 y el tope no se pasa. No se corre sobre la base de la demo porque deja datos |
| Agente atacante | Cientos de intentos de fraude generados al azar, dentro de simulacros que se revierten | Primera corrida: 500 intentos, 231 frenados, 172 retenidos y **97 pasaron**. Ver [Agente atacante](red-team.md) |

Esos 97 son huecos reales de las reglas: partir una compra bajo el tope, justificaciones de relleno, cotizaciones con ruido y facturas con el número alterado, entre otros. Quedan en una cola con una regla propuesta y los resuelve el supervisor. No se verificó para esta página cuáles ya se cerraron.

## Qué no se probó

- **Con familias reales.** La llamada usa cuatro respuestas simuladas y una en vivo. Con datos reales no hay ronda, y por eso hoy no se puede pagar ([Qué es simulado](simulado.md)).
- **Integraciones en condiciones reales.** La consulta en vivo de la DIAN por Croma está programada, pero no se probó con una factura real. Telegram y ElevenLabs también están programados y falta probarlos. La prueba contra la autoridad de sellado real, `TsaRealTest`, solo corre a mano con `SELLO_TSA_REAL=1`.
- **El navegador de punta a punta.** No hay pruebas con un navegador real que recorran la web contra la API en CI. Las pantallas se prueban con el runner de Angular.
- **La extensión de Chrome.** Solo se comprueba el manifiesto y la sintaxis.
- **Los umbrales.** Las fases de la urgencia, el 30 % de sobreprecio, el ajuste por distancia y los demás umbrales son propuestas del equipo, sin calibrar con datos reales ([Reglas y alertas](reglas.md#umbrales)).
- **Una cobertura mínima.** El `ci` publica la cobertura de líneas de la API por módulo, pero no falla por debajo de un umbral.

## Correrlas

```bash
make test                                           # la API; necesita Docker
cd apps/api && mvn test -Dtest=FasesUrgenciaTest    # una sola clase
mvn test -Dtest=FuzzCuadreTest -Dfuzz.n=10000       # más operaciones al azar
cd apps/web && npm test                             # el web
```

Las de `domain` no necesitan base. Las de módulo usan la base `hack_test` y cargan $1.000 millones con Agua al 30 %. Si el fuzz falla, imprime la semilla: con `-Dfuzz.seed` se repite igual. Más en la [Guía del back](desarrollo-api.md#pruebas).
