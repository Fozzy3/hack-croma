# Inventario del material visual (KUPO · GovTech Hackathon 2026)

Hecho el 2026-12-13. Todo está bajo `redes/editables/`. Los originales pesados (`material/_crudo/`, `material/videos/originales/`) están ignorados por git.

## Estructura

```
redes/editables/
├── INVENTARIO.md                  este archivo
├── marca/
│   ├── kupo/                      (vacía: la marca KUPO la pone el equipo)
│   └── reto/
│       ├── identidad.md           colores, tipografías, estilo, nombres y cuentas para etiquetar
│       └── referencia/            OG del evento, skyline de Bogotá (referencia visual)
├── patrocinadores/<nombre>/       logos oficiales, cada uno en su carpeta
└── material/
    ├── _crudo/                    27 JPG tal como salieron del zip (ignorado por git)
    ├── fotos/
    │   ├── evento/                10 fotos seleccionadas del equipo (originales) + web/ (2048 px, JPEG q82, sin GPS)
    │   └── lugar/                 6 fotos de Wikimedia Commons con licencia libre (atribución abajo)
    └── videos/
        ├── originales/            3 MP4 de 8K (ignorado por git)
        └── miniaturas/            3 cuadros por video (1920 px)
```

`~/Downloads/Photos-1-001.zip` no se tocó. Los 3 MP4 se movieron de `_crudo/` a `videos/originales/`, así que en `_crudo/` solo quedan los JPG.

**Aviso sobre ubicación:** los JPG originales (también los de `fotos/evento/`) traen coordenadas GPS en el EXIF. Las versiones `web/` están sin metadatos; publicar solo esas o quitar el EXIF antes.

## 1. Fotos y videos del equipo

Cámara: Galaxy S24 Ultra, 12 de diciembre de 2026. Las medidas son las reales al mostrarse (varios JPG llevan la etiqueta de orientación EXIF y se ven **verticales**
aunque los píxeles crudos sean más anchos que altos). Convenciones: H = horizontal, V = vertical.

**Personas:** salen personas en 115857, 115900, 115902 (presentadora en el podio y público) y, de lejos, en 171901/171904/171908 y 171723 (alguien en el corredor y gente en el banner de la Universidad). En las fotos del
telón se leen nombres de jurados. **Para publicar fotos donde se les reconozca hace falta permiso de esas personas** (presentadora, jurados, asistentes). Los videos
no muestran personas identificables.

### Auditorio (apertura del evento, ~11:58)

| Archivo (en `_crudo/`) | Real | Escena | Calidad | Para qué sirve |
|---|---|---|---|---|
| `20261212_115857.jpg` | H 4000×1848 | Podio de la Universidad del Rosario con una persona hablando; en el telón la diapositiva «Los retos» con los 4 salones (Justicia, Transparencia, **Reconstrucción**, Empleabilidad) y los logos de ClickHouse, MotherDuck, Firecrawl y TypeSafe AI; banderas de Colombia y del Rosario | Buena, texto del telón legible; algo suave | Carrusel (el reto de Reconstrucción visible); portada si se recorta. **Seleccionada** |
| `20261212_115900.jpg` | H 4000×1848 | Panorámica del auditorio: techo triangular, reflectores, público de espaldas, presentadora al fondo | Buena, nítida | Carrusel, fondo de video (con velo oscuro). **Seleccionada** |
| `20261212_115902.jpg` | H 4000×1848 | Igual que la anterior, movida | Mala, desenfocada | Descartada |

### Interior del Claustro (13:13–13:14, escalera y pasillo)

| Archivo | Real | Escena | Calidad | Para qué sirve |
|---|---|---|---|---|
| `20261212_131305.jpg` | V 3218×6976 | Óleo de la Coronación de la Virgen en marco dorado y placa «A Goethe» (1932) debajo | Buena, algo oscura | Historia (detalle de patrimonio) |
| `20261212_131319.jpg` | V 3218×6976 | Óleo de la Virgen con el Niño y ángeles, marco dorado, cornisa del techo | Buena | Historia |
| `20261212_131334.jpg` | V 7246×15696 (114 MP, 7,8 MB) | Pintura del techo (Virgen con el Niño y santos) con molduras | Muy alta resolución; pesada | Historia/fondo; usar versión reducida |
| `20261212_131343.jpg` | V 1996×4328 | Placa de mármol «D.O.M. Honra a este Colegio Mayor… Darío Echandía» | Buena, plana | Detalle; poco uso |
| `20261212_131348.jpg` | V 3194×6928 | Placa «A Goethe… 22 de marzo de 1932» | Buena | Detalle; poco uso |
| `20261212_131429.jpg` | H 4000×2252 | Pintura del techo con marco de yeso rosa y crema, tomada hacia arriba; **la pintura queda girada 90°** | Buena; colores cálidos | Carrusel/fondo (rotar 90° si se quiere derecha). **Seleccionada** |
| `20261212_131430.jpg` | H 4000×2252 | Igual, ligeramente más inclinada | Buena | Alternativa |
| `20261212_131433.jpg` | H 4000×2252 | Igual, más inclinada | Buena | Alternativa |

### Patio del Claustro (16:09–16:25 y 17:17–17:19)

| Archivo | Real | Escena | Calidad | Para qué sirve |
|---|---|---|---|---|
| `20261212_160933.jpg` | V 1848×4000 | Patio de ladrillo en espina, estatua de fray Cristóbal de Torres entre jardín y galerías, cielo con nubes | Muy buena, composición simétrica | **Historia** / portada vertical. **Seleccionada** |
| `20261212_160937.jpg` | V 1848×4000 | Patio con mucho piso de ladrillo, estatua al fondo, cielo azul con nubes | Muy buena, mucho espacio libre para texto | **Historia** con titular. **Seleccionada** |
| `20261212_160947.jpg` | H 4000×1848 | Panorámica del patio: dos pisos de arcos, estatua al centro, cielo nublado y edificio moderno a la derecha | Muy buena, ultra ancha | **Portada** horizontal, fondo de video. **Seleccionada** |
| `20261212_160951.jpg` | H 4000×1848 | Estatua en contrapicado, cielo nublado, cornisa y tejado | Buena | Carrusel |
| `20261212_161001.jpg` | H 4000×1848 | Estatua vista de espaldas a contraluz, casi en silueta | Regular, oscura | Descartada (alternativa) |
| `20261212_161020.jpg` | V 1848×4000 | Estatua en silueta contra un cielo azul con nubes dramáticas | Buena, dramática | **Historia** / portada oscura. **Seleccionada** |
| `20261212_161027.jpg` | V 1848×4000 | Igual, más nubes | Buena | Alternativa |
| `20261212_161032.jpg` | V 1848×4000 | Pedestal con la inscripción «Fr. Cristóbal de Torres, los hijos del Colegio, 1909» y escudo en bronce | Muy buena, textura y detalle | Carrusel (detalle), historia. **Seleccionada** |
| `20261212_161034.jpg` | V 1848×4000 | Igual, encuadre un poco más abierto | Muy buena | Alternativa |
| `20261212_162523.jpg` | V 1848×4000 | Estatua en contrapicado con cielo blanquecino y halo azul | Mala: lavada, sobreexpuesta | Descartada |
| `20261212_162530.jpg` | V 3536×7656 | Estatua de perfil en contrapicado, rostro y libro, cielo gris azulado | Buena, mucho detalle | Historia (alternativa) |
| `20261212_171723.jpg` | V 3768×8160 | Estatua de perfil con balcones blancos y arcos; al fondo, un banner de la Universidad del Rosario | Buena | Historia (alternativa) |
| `20261212_171731.jpg` | V 1884×4080 | Cerro oriental con una estatua blanca en la cima y antenas, cielo azul | Regular (zoom lejano) | Contexto de Bogotá, poco uso |
| `20261212_171901.jpg` | V 1884×4080 | Estatua vista desde el segundo piso: techo de teja, barandas, arcos, escalera | Buena | **Historia** / carrusel. **Seleccionada** |
| `20261212_171904.jpg` | V 1884×4080 | Igual, encuadre un poco más bajo | Buena | Alternativa |
| `20261212_171908.jpg` | V 7532×16320 (123 MP, 17 MB) | Vista desde arriba del patio con la estatua, cielo azul con nubes iluminadas al atardecer, torre del Claustro y un edificio de ladrillo | Muy buena; ideal para recortar | **Portada vertical** / historia. **Seleccionada** |

### Mejores 10 (copiadas con nombre descriptivo)

Originales en `material/fotos/evento/`, versión web (2048 px de lado largo, JPEG calidad 82, sin EXIF, orientación ya aplicada) en `material/fotos/evento/web/`.

| # | Archivo | Pieza |
|---|---|---|
| 1 | `evento_auditorio-podio-pantalla-retos_20261212_115857.jpg` | Carrusel (el reto «Reconstrucción» en el telón); lleva personas |
| 2 | `evento_auditorio-panoramica-publico_20261212_115900.jpg` | Carrusel / fondo de video; lleva personas |
| 3 | `claustro_patio-panoramica-estatua_20261212_160947.jpg` | **Portada** horizontal, fondo de video |
| 4 | `claustro_patio-cenital-vertical-atardecer_20261212_171908.jpg` | **Portada** y historia vertical (recortar del original) |
| 5 | `claustro_patio-estatua-vertical-nubes_20261212_160933.jpg` | Historia |
| 6 | `claustro_patio-ladrillo-vertical-cielo_20261212_160937.jpg` | Historia con titular grande |
| 7 | `claustro_estatua-contraluz-vertical_20261212_161020.jpg` | Historia / portada oscura |
| 8 | `claustro_estatua-perfil-balcon-vertical_20261212_171901.jpg` | Historia / carrusel |
| 9 | `claustro_escudo-pedestal-vertical_20261212_161032.jpg` | Carrusel (detalle del pedestal y escudo) |
| 10 | `claustro_cielorraso-pintura-horizontal_20261212_131429.jpg` | Carrusel / fondo |

En las fotos del zip no se ve al equipo trabajando: el material es del auditorio y del Claustro. Si se quieren fotos del equipo, hay que tomarlas.

### Videos

Los tres: HEVC, 7680×4320 (8K), 30 fps, horizontal, sin rotación. Mucho para editar en un Mac: crear un proxy de 1080p o editar sobre una copia reducida (no se recodificó nada aquí). En `material/videos/originales/`.

| Archivo | Duración | Peso | Qué pasa | Miniaturas (`material/videos/miniaturas/`) |
|---|---|---|---|---|
| `20261212_131216.mp4` | 17,9 s | 179 MB | Recorrido de cámara en mano por la escalera del Claustro: ventana de madera, óleo de la Virgen con el Niño, y al final acerca la placa «Por esta escala Francisco José de Caldas… 29 de octubre de 1816» | `_p15` ventana y óleo; `_p50` placa de Caldas junto a la ventana; `_p85` primer plano de la placa |
| `20261212_131401.mp4` | 32,3 s | 324 MB | Sigue el recorrido: placa «A Goethe», puerta con vitral, ventana alta con luz, y termina en la pintura del techo | `_p15` placa y puerta; `_p50` ventana y óleo con movimiento; `_p85` pintura del techo con moldura |
| `20261212_171656.mp4` | 12,4 s | 124 MB | Paneo lento del patio al atardecer: galerías blancas, cerros orientales y el cerro con la estatua, estatua de fray Cristóbal en primer plano, pendones de patrocinadores en los arcos | `_p15` cerros con luz de tarde; `_p50` cerro y galería; `_p85` patio con torre y edificio |

Mejores: `20261212_171656.mp4` (fondo de video, intro/cierre, 12 s, sin personas) y `20261212_131216.mp4` (recorrido por el patrimonio, para un reel de 15 s).
El segundo (`131401`) sirve como corte de apoyo. Las miniaturas se sacaron con `ffmpeg -ss` (un cuadro por posición, 15 %, 50 % y 85 %), sin recodificar el video.

## 2. Identidad visual del reto

Ver [`marca/reto/identidad.md`](marca/reto/identidad.md): paleta (`#1c1c1a`, `#f7f6f1`, `#a4d4ff`), tipografía Mosvita (Regular/ExtraBold), estilo, nombres y cuentas para etiquetar
(Croma: LinkedIn `company/use-croma`, X `@use_croma`; Colombia Tech: LinkedIn `company/colombia-tech`, **X no encontrada**).

## 3. Logos de patrocinadores y organizadores

Carpetas en `patrocinadores/`. «Guía de marca» indica si la organización publica reglas de uso.

| Organización | Archivos (versión) | Origen | Guía de marca |
|---|---|---|---|
| **GovTech Summit** (Colombia Tech) | `logo-govtech-blanco.png`, `logo-govtech-negro.png` (960×142, PNG), `govtech-summit-white-colombiatech.png` (1920×283, transparente) | <https://hack.usecroma.com/brand/logo-govtech-blanco.png> y `-negro.png`; <https://colombiatech.co> (`govtech-summit-white.png`) | No encontrada |
| **Colombia Tech** | `logotipo-bone.png` (858×98), `isotipo-bone.png` (608×448), PNG transparente, versión «bone» (clara) | <https://colombiatech.co> (assets del sitio) | No encontrada. No hay versión oscura: se puede usar sobre fondos oscuros tal cual |
| **Croma** | `croma.svg` (negro `#0A0A0A`), `croma-white.svg` (blanco), SVG | <https://hack.usecroma.com/partners/croma.svg>; <https://latamgovtech.com/hackathon/croma-white.svg> | No encontrada |
| **Claude Community** | `claude-community.webp` (raster, sin SVG) | <https://hack.usecroma.com/partners/claude-community.webp> | No encontrada para este logo (la de Anthropic es aparte y no se tocó) |
| **ClickHouse** | `clickhouse-logo/` y `clickhouse-logomark/`: SVG y PNG en negro y blanco (oficiales); `clickhouse-sitio-hackathon.png` (el del sitio, 474×89) | Descargas oficiales de <https://clickhouse.com> (`/static/brand-assets/clickhouse-logo.zip`, `clickhouse-logomark.zip`) | **Sí:** <https://clickhouse.com/legal/trademark-policy>. Resumen: no se puede cambiar el logo salvo escalarlo (ni colores, proporciones ni combinarlo con otros logos), solo se acepta versión monocroma si el contexto lo exige, y para usos que sugieran respaldo oficial hay que pedir licencia. **En las piezas poner el logo solo y a escala, sin mezclarlo en una franja con otros.** |
| **MotherDuck** | `motherduck.svg` (color) | <https://hack.usecroma.com/partners/motherduck.svg> | No encontrada |
| **Firecrawl** | `firecrawl.svg` (color) | <https://hack.usecroma.com/partners/firecrawl.svg> | No encontrada |
| **TypeSafe AI** | `typesafe-ai.svg`, `typesafe.png` (400×400) | <https://latamgovtech.com/hackathon/typesafe-ai.svg>; <https://hack.usecroma.com/partners/typesafe.png> | No encontrada |
| **Universidad del Rosario** | `universidad-del-rosario-rojo.svg` (rojo, sitio oficial), `universidad-del-rosario-white.svg` (blanco) | <https://urosario.edu.co/themes/custom/urosario/images/logo.svg>; <https://latamgovtech.com/hackathon/universidad-del-rosario-white.svg> | **Sí:** manual de marca <https://www.urosario.edu.co/sites/default/files/2024-02/manual-de-marca-ur-20.pdf> (no descargado) |
| **ETB** | `etb-azul.svg`, `etb-blanco.svg`, `etb-somos-turquesa.svg`, `etb-menu-90x68.png` (muy pequeño, no usar) | Menú de <https://etb.com> (`/img/iconos-menu/`) | No encontrada. Son los íconos del menú del sitio, no un kit de prensa |
| **Open Society Foundations** (aliado en la página de Colombia Tech) | `open-society-foundations-white.png` (600×166, blanco) | <https://latamgovtech.com/hackathon/open-society-foundations-white.png> | No encontrada |

### Faltantes

- **PNUD (UNDP):** no se pudo bajar. undp.org responde 403 a clientes automatizados y no tiene en el sitio una página pública de descarga del logo. Fuente oficial: el Portal de Marca de UNDP
  y su manual <https://www.undp.org/sites/g/files/zskgke326/files/2021-08/UNDP%20Brand%20Manual%20rev.2020.pdf> (según el manual, el logo se reproduce solo desde el arte oficial). Hay que pedirlo a PNUD/SIGOB o al staff de Croma.
- **SIGOB:** no se pudo bajar. sigob.org y web.sigob.org no respondieron (tiempo agotado desde esta máquina). Pedirlo a PNUD · SIGOB o al staff de Croma. Misma observación de uso de marca que PNUD.
- **Alcaldía Mayor de Bogotá / otros aliados del sitio de Colombia Tech** (Ceiba, logo de Bogotá, Microsoft): no se pidieron; no están en el reto.
- **Claude Community** y los logos de MotherDuck, Firecrawl y TypeSafe AI salen del sitio del hackathon, no de un kit de marca propio; si se quiere versión clara/oscura, buscar en cada sitio oficial.
- **Mosvita** (tipografía) no se copió; ver `identidad.md`.

## 4. Fotos del lugar (Claustro, Universidad del Rosario, Bogotá)

En `material/fotos/lugar/`. Todas desde Wikimedia Commons con licencia libre; **hay que dar el crédito indicado** (CC BY-SA obliga a atribuir y a compartir igual las adaptaciones; el dominio público no exige nada, pero conviene citar).
Nota: las fotos propias del equipo del patio (`fotos/evento/claustro_*`) son mejores y no necesitan atribución; estas sirven de apoyo (vista aérea, historia).

| Archivo | Autor | Licencia | Página en Commons | Qué muestra |
|---|---|---|---|---|
| `claustro_vista-aerea-patio_sede-claustro-MutisiaClematis.jpg` (3840×2558) | MutisiaClematis (2024-05-24) | CC BY-SA 4.0 | <https://commons.wikimedia.org/wiki/File:Sede_Claustro_Universidad_del_Rosario.jpg> | Vista aérea de la Sede Claustro: patio con la estatua, tejados y calle |
| `claustro_patio-desde-torre_AndresJaramillo1992.jpg` (1600×1200) | AndresJaramillo1992 (2012-09-26) | CC BY-SA 3.0 | <https://commons.wikimedia.org/wiki/File:Claustro_de_la_Universidad_de_Nuestra_Se%C3%B1ora_del_Rosario.jpg> | Patio con estatua visto desde arriba, tejas y galerías |
| `claustro_estatua-fray-cristobal-torres-contrapicado_FelipeRestrepoAcosta.jpg` (2948×2213) | Felipe Restrepo Acosta (2012-02-15) | CC BY-SA 3.0 | <https://commons.wikimedia.org/wiki/File:Escultura_de_fray_Crist%C3%B3bal_de_Torres_U_Rosario.JPG> | Estatua del fundador sobre su pedestal, galerías detrás |
| `claustro_estatua-fray-cristobal-torres-cielo_FelipeRestrepoAcosta.jpg` (3840×2880) | Felipe Restrepo Acosta (2012-04-09) | CC BY-SA 3.0 | <https://commons.wikimedia.org/wiki/File:Fray_Crist%C3%B3bal_de_Torres.JPG> | Estatua con cielo azul amplio, ideal para texto |
| `claustro_fachada-calle-exterior_Racso.jpg` (3648×2736) | Racso (Oscar Fernando Gómez) (2012-09-08) | CC BY-SA 3.0 | <https://commons.wikimedia.org/wiki/File:Claustro_del_Colegio_Mayor_de_Nuestra_Se%C3%B1ora_del_Rosario_(Bogot%C3%A1)_01.JPG> | Fachada blanca del Colegio Mayor sobre la calle; salen peatones (anónimos, de lejos) |
| `capilla_portada-historica-1886_JulioRacinesBemal.jpg` (1080×1454) | Julio Racines Bemal (1848–1913), 1886; digitalizada por la BnF (Gallica) | Dominio público | <https://commons.wikimedia.org/wiki/File:Entrada_Capilla_Universidad_del_Rosario_-_Bogota.jpg> | Fotografía histórica en blanco y negro de la portada de la capilla |

Texto sugerido de crédito: «Foto: {Autor}, CC BY-SA {versión}, vía Wikimedia Commons». Para la de 1886: «Foto: Julio Racines Bemal, 1886, dominio público, vía Wikimedia Commons (BnF Gallica)».
Algunas imágenes quedaron con tamaño mayor al de 2048 px porque Commons devolvió el original; ninguna pasa de 4 MB.

## 5. Resumen de permisos y cuidados

- **Personas fotografiadas:** presentadora del podio, público del auditorio (115857, 115900, 115902) y los asistentes diminutos de 171723/171901/171908 y de la foto de la fachada de Commons. Pedir autorización a quienes se reconozcan antes de publicar.
- **Jurados y nombres:** en el telón de 115857 se leen los nombres y cargos del jurado (Tomás Orozco, Juan Esteban Uribe, etc.). Pedirles permiso si se publica esa foto sin recorte, o recortar el telón.
- **Logos:** son marcas de terceros. Usarlos solo para decir quién patrocina/organiza el evento, sin modificarlos. ClickHouse tiene política escrita (ver arriba).
- **Etiquetado:** el reto exige etiquetar a Croma y Colombia Tech en LinkedIn o X (ver `identidad.md`).
- **GPS en los originales:** usar las versiones `web/`.
