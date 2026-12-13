# Funciones

<p class="kupo-eyebrow">Las pantallas de la demo, en el orden en que se mueve la plata</p>

El menú de KUPO sigue el gasto: comprar, entregar, pagar y rendir cuentas. Fuera del proceso está **Poner a prueba**. Cada pantalla tiene su ruta y cada enlace de abajo la abre en la demo, sin registro.

[![Portada de la demo: el proceso por etapas y en qué va cada contrato](../assets/capturas/demo-inicio.png)](../assets/capturas/demo-inicio.png)

| Etapa | Pantalla | Ruta | Qué se ve |
| --- | --- | --- | --- |
| **Portada** | Inicio | [`/inicio`](https://kupo.lumak.co/demo?rd=/inicio) | La métrica del reto arriba (qué parte del gasto facturado ya tiene proveedor validado, rubro aprobado, factura y recibido completo, con meta de 100 %), el proceso por etapas y en qué va cada contrato |
| [**Comprar**](comprar.md) | Presupuesto | [`/cupo`](https://kupo.lumak.co/demo?rd=/cupo) | Presupuesto por rubro: frena el contrato que se pase |
| | Proveedores | [`/proveedores`](https://kupo.lumak.co/demo?rd=/proveedores) | Cada empresa, revisada antes de contratarla |
| | Cotizaciones | [`/colusion`](https://kupo.lumak.co/demo?rd=/colusion) | Cotizaciones con señales de acuerdo entre empresas |
| [**Entregar**](entregar.md) | Entregas de ayuda | [`/entregas`](https://kupo.lumak.co/demo?rd=/entregas) | Quién entregó qué y qué hogar recibió dos veces |
| [**Pagar**](pagar.md) | Contratos | [`/contratos`](https://kupo.lumak.co/demo?rd=/contratos) | Cada gasto paso a paso. Al abrir uno, `/contrato/:id` |
| | Facturas | [`/facturas`](https://kupo.lumak.co/demo?rd=/facturas) | Las facturas y lo que contestaron las familias |
| | Alertas | [`/alertas`](https://kupo.lumak.co/demo?rd=/alertas) | Lo que no cuadra, para que decida una persona |
| [**Rendir cuentas**](rendir-cuentas.md) | Mapa | [`/geo`](https://kupo.lumak.co/demo?rd=/geo) | Dónde está la plata y dónde falta ayuda |
| | Auditoría | [`/cadena`](https://kupo.lumak.co/demo?rd=/cadena) | Cada movimiento, y si alguien lo cambió |
| [**Poner a prueba**](poner-a-prueba.md) | Ataca el sistema | [`/ataca`](https://kupo.lumak.co/demo?rd=/ataca) | Cinco fraudes contra las reglas reales |
| | Máquina del tiempo | [`/contrafactual`](https://kupo.lumak.co/demo?rd=/contrafactual) | Qué contratos del sismo habrían quedado en revisión |
| | Observación SECOP | [`/observacion`](https://kupo.lumak.co/demo?rd=/observacion) | Señales de riesgo en contratos de todo el país |

Sin sesión también se abren la [página de presentación](https://kupo.lumak.co), el [ingreso](https://kupo.lumak.co/ingresar) y `/confirmar/:token`, que abre el vecino con el QR de su entrega.

Las capturas de estas páginas son de la demo del 13 de diciembre de 2026. Los datos son ficticios, salvo los contratos de SECOP II del mapa y de la máquina del tiempo.

## Más funciones

| Función | Dónde está |
| --- | --- |
| La llamada a las familias antes de pagar | [La llamada](../llamada.md) |
| Cómo se paga hoy en Colombia y qué cambia KUPO | [Cómo se paga hoy](../como-se-paga.md) |
| Chat y voz sobre el gasto, en la web y en Telegram | [Asistente](../asistente.md) |
| Guion de rendición de cuentas en audio por municipio | [Rendición en audio](../rendicion.md) |
| Comparador de cotizaciones, con ejemplos de respuesta | [Colusión en el front](../front-colusion.md) |
| QR por entrega y alerta de entrega fantasma | [Radar ciudadano](../radar-ciudadano.md) |
| Reportes ciudadanos por Telegram | [Veeduría](../veeduria.md) |
| Quién hace qué dónde (3W) | [3W](../tres-w.md) |
| Su ayuda: lo que recibió, reportar una novedad y preparar una petición, veeduría o tutela | [Ciudadanía](../guias/ciudadania.md) y [Rutas y casos ciudadanos](../ciudadania.md) |
