# Identidad visual del GovTech Hackathon 2026

Fuentes leídas el 2026-12-13: <https://hack.usecroma.com> (inicio, `/retos/gasto-de-la-emergencia`, `/perks` en la home), su CSS
(`/_next/static/immutable/chunks/2fj77qj32pkvr.css`) y la página hermana <https://latamgovtech.com/hackathon>.
Las muestras de referencia están en `referencia/` (imágenes OG del evento, skyline de Bogotá).

## Estilo general

- Minimalista, sobrio y editorial. Dos modos: **claro** (fondo crema, texto tinta) y **oscuro** (fondo tinta, texto crema).
- Hero oscuro con una **foto en blanco y negro de Bogotá** (skyline) muy oscurecida, título gigante en crema.
- Titulares en **ExtraBold (800)** con tracking apretado (`-0.02em` a `-0.035em`), en minúscula/caja de título normal (no gritan).
- **Mayúsculas solo para etiquetas pequeñas** (fecha, lugar, categoría): `uppercase` con tracking amplio (`0.08em` a `0.24em`). En la imagen OG la línea
  «12–13 DICIEMBRE, UNIVERSIDAD DEL ROSARIO, BOGOTÁ» va en mayúsculas, con la fecha en azul cielo y el lugar en crema.
- Subtítulos y cuerpo en Regular (400), sin adornos.
- **Bordes muy redondeados**: botones y chips `rounded-full` (píldora); tarjetas `rounded-3xl` (1.5 rem) y `rounded-2xl`; sin sombras fuertes,
  solo un filete de 1 px (`#1c1c1a17`).
- Poco color: casi todo es tinta y crema; el azul cielo solo como acento en fondo oscuro; naranja/verde/rojo solo para estados (cupos, alertas).
- Logos en blanco sobre oscuro: «Govtech Summit by Colombiatech» × «CROMA» (separados por una «×» pequeña).

## Paleta

| Rol | Hex | Uso en el sitio |
|---|---|---|
| Tinta | `#1c1c1a` | fondo oscuro, texto sobre claro, botones; es también el `theme-color` de latamgovtech.com |
| Crema | `#f7f6f1` | fondo claro, texto sobre oscuro (los titulares «Hackathon» de la OG son crema) |
| Azul cielo | `#a4d4ff` | acento: fecha en la OG, fondos de chips, texto destacado sobre tinta |
| Blanco | `#ffffff` | tarjetas sobre crema, logos en blanco |
| Texto tenue | `#1c1c1a70` (tinta al 44 %) | texto secundario sobre claro («faint») |
| Texto secundario | `#1c1c1aa3` (tinta al 64 %) | subtítulos sobre claro |
| Filete | `#1c1c1a17` (tinta al 9 %) | bordes y separadores |
| Crema atenuado | `#f7f6f124` / crema al 90 % | bordes y texto secundario sobre tinta |
| Naranja (estado) | `#fe6e00` (500), `#ff8b1a` (400), `#f05100` (600) | cupos casi llenos |
| Verde (estado) | `#05df72` (400), `#00a544` (600), `#008138` (700) | disponible / en vivo |
| Rojo (estado) | `#dc2828`, `#ba1c1c`, `#ff6568` | error / completo |

Para las piezas de KUPO: usar **tinta + crema + azul cielo** como base del reto y dejar el naranja/verde/rojo fuera, salvo que la marca KUPO los pida.

## Tipografías

- **Mosvita** (Regular 400 y ExtraBold 800), archivos `.otf` autoalojados en el sitio:
  - `https://hack.usecroma.com/_next/static/media/Mosvita_Regular-s.p.2p1kk-to5lk7_.otf`
  - `https://hack.usecroma.com/_next/static/media/Mosvita_ExtraBold-s.p.1sklow93-f5o3.otf`
  - No se copiaron al repositorio: no se sabe su licencia. Es una sans geométrica y redondeada, de la que no se publica nada oficial; confirmar con Croma si se quiere usar tal cual.
- Es la única fuente del sitio (también la «mono»). Respaldo del CSS: `ui-sans-serif, system-ui, sans-serif`.
- latamgovtech.com/hackathon (la página de Colombia Tech) carga **Inter** (400 a 900) desde Google Fonts; se puede usar como sustituto libre (licencia OFL)
  de Mosvita en las plantillas si no hay permiso para la fuente original.

## Cómo se escriben los nombres

| Nombre | Forma en el sitio | Observación |
|---|---|---|
| GovTech Summit | «GovTech Summit» en el texto («La extensión práctica del GovTech Summit») | El **logo** se lee «Govtech Summit, by Colombiatech»; en el texto corrido usar «GovTech Summit» con T mayúscula |
| GovTech Hackathon | «GovTech Hackathon 2026», título de la web «GovTech Hackathon 2026 · Croma» | En la OG solo «Hackathon» + «Soluciones a los retos públicos de Colombia» |
| Croma | «Croma» (el wordmark gráfico va en mayúsculas espaciadas: CROMA) | En texto: «Croma». Dominio: usecroma.com |
| Colombia Tech | «Colombia Tech» (pie de página: «© 2026 Colombia Tech») | Dos palabras. Es la organizadora. No confundir con «Colombia Tech Week» (evento de agosto) |
| Reto | «Reconstrucción» · «PNUD · SIGOB», «PNUD, con ClickHouse» · reto «Gasto de la emergencia con control previo» | PNUD en español; SIGOB todo en mayúsculas |
| Sede | «Universidad del Rosario, Sede Claustro» (agenda) o «Universidad del Rosario, Bogotá» | Fechas «12–13 diciembre» con raya en medio |
| Claude Community | «Claude Community» | |

## Datos del evento útiles para las piezas

- 12 y 13 de diciembre de 2026, Universidad del Rosario, Sede Claustro, Bogotá. 24 horas continuas (13:00 del sábado a 13:00 del domingo), premiación 15:00 en el Auditorio Mutis.
- Entrega por equipo: **video de 1 a 1,5 min (idealmente; hasta 2 min según la landing)**, **publicación en LinkedIn o X etiquetando a Croma y Colombia Tech**, repositorio y documentos opcionales. Las entregas cierran el domingo 13 a la 1:00 p. m.
- Reto 03 «Reconstrucción» (PNUD · SIGOB, con ClickHouse): «Gasto de la emergencia con control previo». Jurado: Tomás Orozco (PNUD · SIGOB) y Juan Esteban Uribe Vásquez (Head of GovTech, ETB).
- Criterios: Impacto público 30 %, Solución técnica 25 %, Innovación 20 %, Viabilidad 15 %, Pitch 10 %.

## Cuentas para etiquetar (verificadas en los sitios oficiales)

| Organización | LinkedIn | X | Instagram | Fuente |
|---|---|---|---|---|
| **Croma** | <https://www.linkedin.com/company/use-croma> (página «Croma» / `use-croma`) | **@use_croma** <https://x.com/use_croma> | @use_croma | pie de <https://usecroma.com/es> |
| **Colombia Tech** | <https://www.linkedin.com/company/colombia-tech> (página «Colombia Tech») | **No se encontró cuenta oficial de X** en colombiatech.co, colombiatechweek.co ni latamgovtech.com; confirmar con la organización | @colombiatechoficial | pie de <https://colombiatech.co> |
| Colombia Tech Week (evento aparte) | <https://www.linkedin.com/company/colombia-tech-week/> | no encontrado | @colombiatechweek | <https://colombiatechweek.co> |

- El sitio del hackathon **no publica handles**; solo dice «etiquetando a Croma y Colombia Tech».
- Para LinkedIn conviene escribir `@Croma` y `@Colombia Tech` y elegir la página de empresa de la lista (los enlaces de arriba son las correctas).
- Perfiles de LinkedIn de jurado y aliados (si se quiere mencionarlos): ver los enlaces en el HTML de <https://hack.usecroma.com> (por ejemplo, Tomás Orozco: <https://www.linkedin.com/in/tom%C3%A1s-orozco-75337520b/>; Juan Esteban Uribe Vásquez: <https://www.linkedin.com/in/juan-esteban-uribe-v%C3%A1squez-53096569/>). Pedirles permiso antes de etiquetarlos.
