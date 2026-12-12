# Guion del video (90 segundos)

Sigue el orden de la rúbrica. Grabar con la base recién cargada: `make reset`, `make dev`, `make web` y `make demo`.

| Tiempo | En pantalla | Voz |
|---|---|---|
| 0–12 s | Cifra grande sobre fondo liso | «Después del sismo, el Estado firmó 1.215 contratos por casi trescientos mil millones de pesos. El 89 % del valor, sin concurso. Los problemas se descubren cuando la plata ya salió.» |
| 12–20 s | Proveedores: Obras Nuevas Ejemplo, en revisión | «hack-croma revisa antes. Esta empresa no cumple tres meses y tiene la misma dirección de otra: queda en revisión.» |
| 20–38 s | Cupo: 50 tanques a $1.100.000 para Agua → bloqueado. Entra un compromiso de $150 millones, se verifica y el contrato pasa. Sin el warehouse de precios queda en revisión: el revisor libera la alerta «Sin precio de referencia» | «El rubro de agua no tiene cupo: el contrato se bloquea. Llega una donación, sube el tope y ahora sí pasa.» |
| 38–50 s | Facturas: cargar `docs/demo/factura-tanques.xml` dos veces → la segunda queda bloqueada | «La misma factura, dos veces. La segunda no entra.» |
| 50–75 s | Recibido completo → **Llamar a beneficiarios**. Suena el celular, en la misma toma que la pantalla. «No, no me ha llegado nada» → el pago pasa a rojo | «Los papeles dicen que todo llegó. Pero antes de pagar, le preguntamos a la gente.» *(se oye la llamada)* «El pago se frena solo.» |
| 75–90 s | Auditoría: cadena íntegra. Cierre con el logo | «Todo queda encadenado y una persona decide, no la IA. No reemplaza a SECOP: lo completa. hack-croma: valida antes, no después.» |

## Antes de grabar

- [ ] Ensayar el recorrido completo dos veces, sin pasos manuales por fuera de la pantalla.
- [ ] Probar la voz en el celular real y con el micrófono permitido.
- [ ] Cambiar «Actúas como» en cada paso. **Actor:** compromete, asigna y factura. **Coordinador:** verifica el compromiso, confirma el recibido, llama y paga. **Revisor:** resuelve alertas.
- [ ] Ventana a 1280 × 720, sin marcadores ni notificaciones.
- [ ] Que se lea en pantalla que los datos de la demo son ficticios.

## Si el jurado pregunta

- **¿La IA decide?** No. Copia datos, explica alertas y conversa. Las reglas bloquean y una persona resuelve.
- **¿Está conectado a la DIAN?** No: la verificación es simulada y la pantalla lo dice.
- **¿Cualquiera puede cambiar de rol?** En la demo sí. En producción el rol sale del inicio de sesión de la entidad.
- **¿De dónde salen los teléfonos?** De la lista de beneficiarios de la entidad, con autorización; nunca del proveedor. La demo usa un teléfono del equipo.
- **¿Los contratos de la cifra son irregulares?** No decimos eso. La cifra muestra cuánto se contrata sin concurso en una emergencia.

No decir «somos los primeros»: la búsqueda fue corta.

## Publicación (LinkedIn o X)

> Después del sismo, el 89 % del valor contratado en SECOP II fue sin concurso. Los problemas se descubren cuando la plata ya salió.
>
> En el GovTech Hackathon 2026 hicimos hack-croma: revisa proveedor, cupo y factura antes de pagar. Y llama a la gente para preguntar si la ayuda llegó.
>
> [video] · [enlace]
>
> Gracias a @Croma y @Colombia Tech.

Antes de publicar, buscar las cuentas oficiales y etiquetarlas. Son obligatorias.
