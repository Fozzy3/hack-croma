<!--
Página lista, fuera de la navegación y de la compilación (mkdocs.yml, exclude_docs).
Describe solo lo que existe hoy: el QR de la entrega y el bot de Telegram.
Antes de publicarla: revisarla contra la función de ciudadanía nueva, quitar
/guias/ciudadania.md de exclude_docs y agregar "- Ciudadanía: guias/ciudadania.md"
bajo "Guía por rol", después de Tesorero.
-->
# Ciudadanía

<p class="kupo-eyebrow">Vecinos y comunidades · sin cargo, sin cuenta</p>

La comunidad es la única que sabe si la ayuda llegó. No tiene cargo en KUPO ni inicia sesión: participa por dos puertas abiertas.

## Confirmar una entrega con el QR

Cada contrato puede imprimir una hoja con un QR. La hoja dice qué se entrega y dónde, no el proveedor ni el valor.

1. Quien recibe escanea el QR. Abre `/confirmar/<código>`, sin menú ni cuenta.
2. Ve el ítem, la cantidad y el municipio, y elige **llegó**, **no llegó** o **llegó incompleto**.
3. Puede adjuntar una foto. La API la vuelve a codificar y le quita la ubicación y los demás metadatos.
4. Cada persona responde una sola vez por entrega.

## Reportar por Telegram

Cualquier persona puede escribirle al bot «en mi vereda no llegó nada» con `/reportar`, compartir su ubicación y contar en pocas palabras qué pasó. Recibe un ticket. Es un reporte ciudadano **sin verificar**: pone a mirar, no acusa a nadie ni frena pagos por sí solo.

## Qué pasa con lo que dicen

- Con tres personas distintas que dicen «no llegó» sobre una entrega que ya tiene recibido, se abre la alerta `entrega_fantasma`. Mientras esté abierta, los pagos de ese proveedor se frenan (F10) hasta que un [supervisor](supervisor.md) la resuelva.
- Lo que se publica sobre personas sale agregado: un conteo de 1 a 4 aparece como «<5».
- Lo que se guarda es una huella de la persona, nunca la cédula, el teléfono ni el correo.

Detalle técnico en [Radar ciudadano](../radar-ciudadano.md), [Veeduría](../veeduria.md) y [Entregas y datos personales](../beneficiarios.md).
