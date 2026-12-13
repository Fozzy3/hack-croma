# hack-croma

Control previo del gasto de una emergencia: revisa proveedores, topes y facturas **antes** de asignar y de pagar.

En una emergencia se contrata rápido y sin concurso, y los problemas aparecen cuando la plata ya salió. Del sismo de agosto de 2026 hay **1.215 contratos en SECOP II por $297.663 millones, y el 89 % del valor fue por contratación directa** ([consulta del 12 de diciembre de 2026](docs/requerimientos.md#6-datos-reales)). Un tablero lo muestra después; hack-croma lo frena antes.

![Cupo por rubro: un contrato de $55 millones quedó bloqueado porque a Agua le faltaban $35 millones](docs/img/cupo.png)

## Qué hace

1. **Proveedor.** Revisa su historial y abre una alerta si algo es atípico.
2. **Cupo.** Cada rubro tiene un tope que sale del dinero comprometido. Si no alcanza, el contrato se bloquea; si entra más dinero, el tope sube.
3. **Factura.** Bloquea la repetida, la que supera el contrato y la que trae otro NIT.
4. **Recibido y llamada.** Antes de pagar, un asistente de voz le pregunta al beneficiario si recibió. Si dice que no, el pago se frena.
5. **Auditoría.** Cada movimiento queda encadenado: si alguien altera un registro, se nota.
6. **Entregas cruzadas.** Alcaldía, ONG y cooperantes registran a quién entregaron, con la cédula convertida en seudónimo en el navegador. Si un hogar recibe la misma ayuda de dos actores, salta una alerta, y el mapa muestra las veredas con ayuda de más y de menos ([cómo](docs/beneficiarios.md)).

No reemplaza a SECOP: lo complementa con lo que pasa entre la firma y el pago, y reúne a entidades públicas, ONG y cooperantes.

## Dónde hay IA

- Lee la factura en PDF y llena el formulario; una persona confirma cada dato.
- Explica cada alerta en lenguaje claro.
- Conversa con el beneficiario en la llamada, si se activa ElevenLabs.

**La IA nunca decide un pago.** Bloquean las reglas y las alertas las resuelve una persona, con su justificación.

## Qué es simulado

- Los actores, proveedores, contratos y facturas de la demo son ficticios.
- La verificación ante la DIAN es simulada, y también la de las empresas ficticias (NIT 999…).
- En cada ronda de llamadas hay cuatro respuestas simuladas y una en vivo.
- El rol se elige en pantalla y no autentica. En producción saldría del inicio de sesión de la entidad; qué puede hacer cada rol ya lo controla la API.

Más detalle: [reglas y alcance](docs/requerimientos.md) · [cómo se paga hoy](docs/como-se-paga.md) · [la llamada](docs/llamada.md) · [marco legal](docs/legal.md) · [datos](docs/datos.md).

## Correr en local

Requiere Docker y Node 24. Maven es opcional en Linux.

```bash
make dev    # Postgres, ClickHouse y API en http://localhost:8080
make web    # front en http://localhost:4200 (otra terminal)
make demo   # carga datos ficticios (con la API arriba y la base vacía)
make test   # pruebas del back
```

Swagger: http://localhost:8080/swagger-ui.html

Para la lectura de PDF y las explicaciones hace falta `DEEPINFRA_API_KEY` en el `.env` (ver `env.example`). Lo demás funciona sin ella.

## Para agentes

Las lecturas públicas (solo GET) se describen en [`/llms.txt`](apps/web/public/llms.txt) y en [`/openapi-publico.json`](apps/web/public/openapi-publico.json); Caddy los sirve sin sesión en el dominio de la API. Para Claude Desktop o Claude Code hay un servidor MCP de solo lectura en [apps/mcp](apps/mcp/README.md).
