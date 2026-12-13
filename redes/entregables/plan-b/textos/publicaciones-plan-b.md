# Textos para publicar (plan B)

Revisión de `../../textos/publicaciones.md` con las cifras del guion y del README, más un texto para acompañar el video del plan B.

**Etiquetas obligatorias.** En LinkedIn escribe `@Croma` y `@Colombia Tech` y elige en la lista las páginas `company/use-croma` y `company/colombia-tech`. En X, Croma es `@use_croma`; Colombia Tech no tiene cuenta oficial de X conocida, así que la publicación principal va en LinkedIn.

**Cambios frente a la versión anterior**

- La cifra del sismo era «1.552 contratos, 84 % directa». 1.552 es lo que muestra el geovisor, que suma SECOP I y los contratos que solo mencionan el Fondo Milagro (`docs/requerimientos.md`, sección 6). La cifra de SECOP II que usan el guion y el README es **1.215 contratos y 89 % del valor por contratación directa** (consulta del 12 de diciembre de 2026). Ahora se usa esa en todos los textos.
- Quité los emojis de viñeta. Las viñetas quedan con guion.
- El caso de La Guajira se mantiene, con su fuente en `docs/como-se-paga.md` (Procuraduría, 2025).
- La comparación con Pacioli salió del post principal. Sin el video de la sátira no se entiende.
- Agregué lo que pregunta el jurado en viabilidad: piloto, costo, software libre y OCDS (`docs/viabilidad.md`).

## 1. LinkedIn, con el video del plan B (principal)

Adjuntar `video/kupo-plan-b-con-voz.mp4` (o la versión sin voz), con la portada `portadas/linkedin/kupo-plan-b-linkedin.jpg` y los subtítulos `video/kupo-plan-b.srt`.

> Después del sismo se firmaron 1.215 contratos en SECOP II. El 89 % del valor fue por contratación directa, sin concurso. Cuando algo sale mal, se descubre después de pagar.
>
> En el GovTech Hackathon 2026, reto Reconstrucción (PNUD · SIGOB), hicimos KUPO: revisa cada gasto de la emergencia antes de pagarlo.
>
> - Cada rubro tiene un tope. Si un contrato no cabe, se bloquea y KUPO dice cuánto falta.
> - Una empresa recién creada o con la dirección de otra queda en revisión. Una factura repetida se bloquea por su CUFE.
> - Antes del pago, KUPO llama a la familia. Si dice que no le llegó, el pago se frena y decide una persona.
> - Todo queda en una cadena de auditoría: si alguien cambia un registro, se nota.
>
> Arranca con un piloto en un municipio, corre en una sola máquina por menos de 60 USD al mes, es software libre (GPL) y publica los contratos en OCDS. Complementa a SECOP, no lo reemplaza.
>
> En el video, menos de un minuto y medio con capturas reales de la aplicación. La demo no pide cuenta y usa datos ficticios: https://kupo.lumak.co
>
> Gracias a @Croma y @Colombia Tech por el reto, y a PNUD · SIGOB y ClickHouse.
>
> Juan Felipe Rodríguez Galindo y Carlos Mora
>
> #GovTech #DatosAbiertos #ContrataciónPública #GestiónDelRiesgo #SoftwareLibre

## 2. LinkedIn, con el carrusel (si el video no sale)

Subir las 6 láminas `imagenes/kupo-plan-b-carrusel-1.png` … `-6.png` como documento o como imágenes, en orden.

> ¿Y si el gasto de una emergencia se validara antes de pagar, y no después?
>
> Después del sismo hubo 1.215 contratos en SECOP II y el 89 % del valor fue sin concurso. En el GovTech Hackathon 2026 (reto Reconstrucción, PNUD · SIGOB) construimos KUPO, que revisa el tope del rubro, el proveedor y la factura antes de cada pago, y llama a la familia para preguntar si la ayuda llegó.
>
> Desliza para ver cómo funciona y cómo se pone a andar en un municipio. La demo, sin cuenta y con datos ficticios: https://kupo.lumak.co
>
> Con @Croma y @Colombia Tech.
>
> #GovTech #DatosAbiertos #ContrataciónPública

## 3. LinkedIn, una sola imagen

Imagen: `imagenes/kupo-plan-b-linkedin.png`.

> La factura estaba en regla. El recibido también. La familia dijo que no le llegó nada, y el pago se frenó.
>
> Eso hace KUPO, nuestro proyecto del GovTech Hackathon 2026 (reto Reconstrucción, PNUD · SIGOB): valida cada gasto de la emergencia antes de pagar. Tope por rubro, proveedor, factura y una llamada a quien debía recibir la ayuda.
>
> Pruébalo sin cuenta, con datos ficticios: https://kupo.lumak.co
>
> Con @Croma y @Colombia Tech.

## 4. X, hilo corto

Imagen del primer post: `imagenes/kupo-plan-b-x.png`. Si va el video, adjuntar `video/kupo-plan-b-con-voz.mp4` en el primero (X acepta hasta 2:20).

1/ Después del sismo: 1.215 contratos en SECOP II, el 89 % del valor sin concurso. Los problemas se ven cuando la plata ya salió.

Hicimos KUPO para validar antes de pagar.

2/ Cada rubro tiene un tope: si un contrato no cabe, se bloquea. Empresa recién creada o con la dirección de otra: a revisión. Factura repetida: bloqueada por su CUFE.

3/ Antes del pago, KUPO llama a la familia. Si dice «no me llegó», el pago se frena y decide una persona. Todo queda en una cadena auditable.

4/ Piloto en un municipio, menos de 60 USD al mes, software libre y contratos en OCDS. #GovTech Hackathon 2026, reto Reconstrucción, con @use_croma. Demo sin cuenta: https://kupo.lumak.co

## 5. X, un solo post (menos de 280 caracteres)

> Después del sismo, el 89 % del valor contratado en SECOP II fue sin concurso. KUPO valida tope, proveedor y factura antes de pagar, y llama a la familia. #GovTech Hackathon 2026 con @use_croma. Demo: https://kupo.lumak.co

## Antes de publicar

- [ ] Ver el video completo en el celular, con y sin sonido. Escuchar sobre todo las frases 15 y 16 de la voz (`SIIF`, `SIGOB`, `SECOP`): el reconocimiento de voz las transcribe raro.
- [ ] Etiquetar a Croma y Colombia Tech desde la lista de LinkedIn (que queden en azul).
- [ ] Poner el enlace del post y del video en la primera línea del `README.md` del repo.
