# Cruce de beneficiarios entre actores

Actualizado el 12 de diciembre de 2026. Es investigación para el prototipo, no un concepto jurídico. Lo marcado **(lectura nuestra)** hay que validarlo con un abogado o mentor.

## El problema

En una emergencia la Alcaldía, una ONG y un cooperante entregan cada uno por su lado. Un hogar recibe tres mercados y la vereda de al lado ninguno. Nadie lo ve porque cada actor solo conoce su propia lista, y juntar las listas con cédulas en claro es justo lo que la Ley 1581 pide no hacer.

## Qué hace

1. **Cada actor registra sus entregas** en `/entregas`: tipo de ayuda (mercado, kit, agua, techo, subsidio, albergue, otro), municipio con su código DIVIPOLA, vereda o zona opcional, fecha y el hogar **como seudónimo**.
2. **Cruce.** Si el mismo seudónimo recibe la misma ayuda de dos o más actores a 30 días o menos (`BENEFICIARIOS_VENTANA_DIAS`), se abre la alerta `ayuda_duplicada`. La alerta dice cuántos hogares, qué ayuda, qué actores y en qué municipio. No lleva seudónimos.
3. **Cobertura por zona.** Entregas frente a hogares afectados de cada vereda: índice = entregas / hogares. Por debajo de 0,8 falta ayuda; por encima de 1,2 sobra; sin entregas, «sin ayuda». Se ve como capa del geovisor, con su tabla.
4. **Auditoría.** Cada lote se sella en la cadena con el SHA-256 de sus entregas. `/beneficiarios/lotes` recalcula ese SHA-256 y avisa si alguien cambió una entrega después de sellar.

Los hogares afectados por zona los registra quien coordina (`POST /beneficiarios/zonas`, con su fuente). El warehouse trae afectados de la UNGRD por municipio (`fact_emergencia`), pero no por vereda y no está conectado a este módulo.

## Cómo se seudonimiza

```
beneficiario = HMAC-SHA256(sal compartida, cédula normalizada)   → 64 caracteres hex
cédula normalizada = solo dígitos, sin ceros a la izquierda       («CC 1.020.304.050» → 1020304050)
```

- **Se calcula en el navegador** de quien entrega (`crypto.subtle`, `apps/web/src/app/core/seudonimo.ts`). La cédula se borra del formulario antes de enviar y **nunca llega a la API**.
- **La sal la comparten los actores** de la emergencia por un canal aparte. La escribe la persona que opera cada vez; no está en el código de la página, no se guarda en el navegador y la API no la conoce.
- **La API rechaza** cualquier `beneficiario` que no sean 64 caracteres hex, y cualquier campo de más (por ejemplo `cedula`). El mensaje de error no repite el valor recibido.
- Un actor con sistema propio puede mandar los seudónimos ya calculados a `POST /beneficiarios/entregas` (ver Swagger).

## Qué protege y qué no

**Es seudonimización, no anonimización.** El seudónimo sigue siendo un dato personal bajo la Ley 1581 **(lectura nuestra)**:

- Las cédulas posibles son pocas (unos 10⁹). Quien tenga la sal recorre todas en minutos y vuelve del seudónimo a la cédula. **Si la sal se filtra, todos los seudónimos quedan expuestos.**
- Un actor que conozca la sal y una cédula puede saber si ese hogar está en la base.
- Con pocas entregas por vereda, los conteos de una zona pequeña podrían señalar a un hogar. Lo público aplica k-anonimato: un conteo de 1 a 4 sale como «<5» (`KAnonimato`). Reduce el riesgo, no lo elimina.

**Qué sí se mitiga:**

- Una copia de la base, un respaldo o un log de la API no traen cédulas. Sin la sal, el seudónimo no se revierte.
- El servidor nunca tiene juntos la sal y los seudónimos: un atacante que solo entre a la API no puede revertirlos.
- Nada personal va a la cadena: el bloque lleva el SHA-256 del lote, no los seudónimos, porque lo sellado no se puede borrar y la ley da derecho a suprimir.
- Las respuestas de la API (entregas, lotes, alertas, cobertura) no devuelven seudónimos.
- Cambiar la sal entre emergencias impide cruzar listas de una emergencia con otra.

**Lo que haría falta en producción:**

- Autorización de los hogares para el tratamiento o la base legal que la sustituya (arts. 9 y 10), y aviso de privacidad.
- Repartir la sal por un canal seguro y cambiarla si sale de los actores autorizados. Un servicio de seudonimización con la llave en un HSM sería más fuerte que una sal compartida.
- Un plazo para borrar las entregas cuando termine la atención de la emergencia.
- En la demo el rol se declara, no se autentica. Con datos reales lo limita `CARGOS_REALES`, pero quien puede registrar entregas lo hace a nombre de cualquier actor.

## Demo

`make demo` (o el botón «Cargar demo sintética» en `/entregas`, como coordinador) carga datos **sintéticos**: tres actores en Pereira (66001), Dosquebradas (66170) y Santa Rosa de Cabal (66682). Los códigos DIVIPOLA son reales; las veredas, los hogares, sus coordenadas y las cédulas son inventados.

| Zona | Hogares | Qué pasa |
|---|---|---|
| Pereira, La Florida | 30 | Alcaldía, ONG y cooperante dan mercado a los mismos: 48 mercados, índice 1,6, dos alertas |
| Pereira, Altagracia | 30 | Solo 18 mercados: ayuda de menos |
| Dosquebradas, El Estanquillo | 25 | 25 mercados de la ONG; el kit del cooperante es otra ayuda y no se cruza |
| Dosquebradas, La Fría | 20 | Nadie entregó: sin ayuda |
| Santa Rosa de Cabal, Termales | 30 | El cooperante y, 45 días después, la ONG a 4 de los mismos hogares: fuera de la ventana |

Sal de la demo: `demo-sismo-2026-sintetica` (pública a propósito). Las cédulas sintéticas son 900000001 a 900000030 en La Florida: si se registra `900000001` como mercado de otro actor con esa sal, salta la alerta.
