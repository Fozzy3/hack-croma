# Entregar

<p class="kupo-eyebrow">La ayuda llega a los hogares</p>

Entregar es registrar quién entregó qué y a qué hogar, y avisar si un hogar recibió lo mismo de dos actores.

## Entregas de ayuda

Ruta [`/entregas`](https://kupo.lumak.co/demo?rd=/entregas).

[![Entregas de ayuda: formulario para registrar un lote de entregas](../assets/capturas/demo-entregas.png)](../assets/capturas/demo-entregas.png)

| Pestaña | Qué hace |
| --- | --- |
| **Registrar un lote** | El actor que entregó, el tipo de ayuda, la fecha, la zona y las cédulas de quienes recibieron, una por línea |
| **Últimas entregas** | Lo registrado, sin datos de las personas |
| **Ayuda duplicada** | Hogares que recibieron lo mismo de dos actores en la ventana de días configurada (30 por defecto) |
| **Lotes sellados** | Cada lote queda sellado en la cadena, y se ve si sigue íntegro |

Tipos de ayuda: mercado, kit, agua, techo, subsidio, albergue y otro. Un lote admite hasta 5.000 entregas.

!!! info "La cédula no sale del navegador"
    La página calcula en el navegador un seudónimo de cada cédula con HMAC-SHA256 y una sal compartida que escribe quien opera. A la API solo llega el seudónimo. Un campo de más, como `cedula`, rechaza el lote entero. Es seudonimización, no anonimización: qué protege y qué no está en [Entregas y datos personales](../beneficiarios.md).

La cobertura por zona (ayuda de más, de menos o equilibrada) se ve en el [Mapa](rendir-cuentas.md#mapa). Los conteos de 1 a 4 personas salen como «<5».

## Lo que sigue

Cuando la ayuda se entregó, el contrato sigue su camino: factura, recibido y llamada. Ver [Pagar](pagar.md). Además, cada contrato puede imprimir un **QR para la comunidad**, con el que el vecino confirma si llegó: [Radar ciudadano](../radar-ciudadano.md).
