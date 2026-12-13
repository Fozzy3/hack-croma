# Seguridad web: XSS, cabeceras, inyección y WAF

Revisión del 13 de diciembre de 2026 contra el código de `main` y contra producción (`https://kupo.lumak.co` y `https://api.kupo.lumak.co`). Responde a tres preguntas: ¿hay WAF?, ¿estamos a salvo de XSS?, ¿y de scripts raros?

**Respuesta corta:** WAF no hay. Contra XSS y scripts ajenos hay cuatro capas que no dependen de un WAF (el front no interpreta HTML, Angular sanea los enlaces, la CSP prohíbe scripts que no sean del sitio y la API solo responde JSON). No se encontró ninguna inyección SQL ni XSS explotable; sí se endurecieron tres puntos por si el código cambia.

## 1. Estado por área

| Área | Estado | Evidencia |
|---|---|---|
| XSS en el front (Angular) | Bien | Ningún `innerHTML`, `[innerHtml]`, `bypassSecurityTrust*`, `insertAdjacentHTML`, `document.write` ni `eval` en `apps/web/src` (solo en una prueba: `core/utiles.spec.ts`). Las plantillas interpolan texto, y Angular lo escapa. |
| Markdown del asistente | Bien | `features/asistente/markdown.ts` no produce HTML: devuelve trozos de texto y negrita que la plantilla pinta con nodos. Solo interpreta `**`, viñetas y números; `<img onerror>` y `[x](javascript:…)` quedan como texto (prueba nueva `markdown.test.mjs`). |
| Enlaces con datos del servidor | Bien | `[href]` con datos (`p.url` de SECOP, `a.fuente`, `e.telegram`, `e.url`) los sanea Angular: un `javascript:` sale como `unsafe:`. Los que abren pestaña llevan `rel="noopener"`. Además la CSP corta `javascript:` (no hay `script-src 'unsafe-inline'`). |
| Páginas imprimibles (expediente y hoja del QR) | Bien, endurecido | `core/imprimible.ts` escapa antes de dar formato y solo acepta enlaces `https?://` (prueba existente `imprimible.test.mjs`). `radar/hoja-qr.ts` incrustaba el SVG del QR si no tenía `on\w+=`, que se salta con `onload =` (espacio antes del `=`). El SVG lo dibuja nuestra API (`CodigoQr.java`: un `rect` y un `path`), así que no era explotable, pero ahora el filtro rechaza scripts, manejadores con espacios, enlaces, `foreignObject`, `use`, `image` y similares. Pruebas: `hoja-qr.test.mjs`. |
| JSON-LD de la landing | Bien | `landing.astro` usa `set:html={JSON.stringify({...})}` con un objeto literal fijo, sin datos del usuario ni del servidor. Un `</script>` no puede aparecer porque no hay texto variable. La CSP lo permite: un `application/ld+json` no se ejecuta, y no cuenta como script. |
| Extensión de SECOP | Corregido | `apps/extension/content.js` pinta con `innerHTML` pero escapa cada valor con `esc()`. Faltaba escapar las clases (`s.nivel`, `r.semaforo`) y exigir `http(s)` en dos enlaces (`r.enlaces.json`, `res.web`): un `javascript:` correría en la página de SECOP. Ahora van con `clase()` y `seguro()`. |
| SVG subidos | No aplica | Nadie sube SVG. El único SVG es el QR que genera la API. |
| Fotos del radar | Bien | `radar/domain/Foto.java`: solo JPEG/PNG por los primeros bytes, 700 KB, máximo 8.000 px por lado y 40 millones de píxeles (antes de decodificar, contra bombas), y se vuelve a codificar desde píxeles (sin EXIF, GPS ni XMP). Solo el supervisor las ve. |
| CSP del front | Bien, con una deuda | `default-src 'self'; script-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'` y `connect-src` solo a la API, ElevenLabs y LiveKit. La deuda es `style-src 'unsafe-inline'` (ver sección 5). |
| CSP de la API | Corregido | Antes no tenía. Ahora `default-src 'none'; frame-ancestors 'none'` (con una política propia para Swagger UI). |
| Otras cabeceras | Corregido | Faltaban `Permissions-Policy`, `Cross-Origin-Opener-Policy` y `Cross-Origin-Resource-Policy` en los dos hosts, y `X-Robots-Tag` en la API. Ya estaban HSTS, `nosniff`, `X-Frame-Options`, `Referrer-Policy`, y sin `Server`. |
| `upgrade-insecure-requests` | No aplicado a propósito | No hay recursos `http://`; HSTS con `includeSubDomains` ya obliga a `https`; y con `ESQUEMA=http` (desarrollo local) rompería las llamadas a `api.localhost`. |
| Inyección SQL | Bien, endurecido | Todo valor del usuario va como parámetro `?`. Las 11 concatenaciones que hay son nombres de tabla o columna, todos de listas cerradas del código (tabla de abajo). Se agregó una lista blanca en los tres puntos donde el nombre entra por un parámetro de método. |
| Subidas | Bien, con una nota | No hay `multipart`. Facturas: solo PDF (`consumes = application/pdf`), 1 MB, y la API no interpreta XML. Audio: lista de tipos y 2 MB. Foto: ver arriba. `LimitesFilter` rechaza lo que declare más de 1 MB y todo `Transfer-Encoding`; Caddy corta en 5 MB. La nota: PDFBox abre el PDF con 1 MB sin tope de páginas (ver pendientes). |
| SSRF | Bien | Toda URL de salida viene de configuración (`DeepInfraProperties`, `ELEVENLABS`, `SELLO_TSA_URL`, `CromaCliente`, `ASISTENTE_LAYA_URL`), no de la petición. Ningún endpoint pide una URL. |
| Redirecciones abiertas | Bien | `/demo?rd=` solo acepta rutas propias (regex en el Caddyfile). Probado en producción con `https://evil.com`, `//evil.com`, `/%09/evil.com`, `/%2f/evil.com`, `/\evil.com`, `javascript:…` y `%0d%0a`: todos terminan en `/inicio`. `/ingresar?rd=` aplica la misma regex en el navegador y oauth2-proxy limita `WHITELIST_DOMAINS` a `DOMINIO`. |
| Cookies | Bien | `hack_demo`: `Secure; HttpOnly; SameSite=Lax`, 8 h. Sesión de Google (`_hack_sesion`): `COOKIE_SECURE=true`, `SAMESITE=lax`, `HttpOnly` por defecto, 8 h. CORS con credenciales solo para `https://kupo.lumak.co` (probado: otro origen recibe 403 en el preflight). |
| Límites de tasa | Bien, con una nota | `LimitesFilter`: 120 escrituras por minuto por IP y 20 de IA por minuto; las lecturas no tienen tope. Está en memoria: con varias copias de la API, cada una cuenta aparte. Con Cloudflare por delante hay que ajustar la IP (sección 4). |
| Errores | Bien | `ApiErrorHandler` devuelve `{error, codigo}`; lo inesperado se registra y responde un mensaje genérico; `SERVER_ERROR_INCLUDE_STACKTRACE=never` en producción. `/health/x` da 404 vacío. |
| Actuator | Bien | Solo se expone `health` (`management.endpoints.web.exposure.include: health`), en `/health`. `/actuator` pide sesión (401). `/health` público muestra estado y milisegundos por servicio, a propósito y documentado en `Sonda`. |
| Swagger | Bien | `/swagger-ui.html` y `/v3/api-docs` pasan por `forward_auth`: sin sesión, 401. |
| WAF | En detección | Coraza + OWASP CRS en el Caddy de `web`, sobre `api.`; anota sin bloquear (`WAF_MODO`, sección 4). |

### Concatenaciones SQL revisadas

| Archivo | Lo que se concatena | De dónde viene |
|---|---|---|
| `AlertaService.resolver` (3 usos) | `sobre`: `proveedor`, `asignacion` o `factura` | Lo decide el código según qué columna de la alerta es nula. Ahora con lista blanca. |
| `Movimientos.alertar` | `sobre` | Literales de 8 llamadas (`proveedor`, `asignacion`, `factura`). Ahora con lista blanca. |
| `CupoService.exigirLibre` y `exigirExiste` | `tabla` | Literales `actor` o `rubro`. Ahora con lista blanca. |
| `IntentosBloqueados` | `factura_id` o `asignacion_id` | Condicional sobre un texto interno. |
| `ExpedienteService` | tabla `sello%` | Sale de `information_schema` y además pasa por `NOMBRE_TABLA` (`[a-z_][a-z0-9_]{0,62}`). |
| `Simulacro` | esquema `simulacro_<12 hex>` | Bytes al azar del propio simulacro. |
| `AtaqueService`, `AgenteAtacante`, `VozDeLaComunidad` (`liberar`) | `sobre` | Literales de métodos privados. |
| `CiudadaniaService.mover` | fragmento `campos` | Literales de tres métodos; los valores van como `?`. |
| `SorteoService.entregas` | `filtro` (`AND f.id = ?`) | Literal; el valor va como `?`. |
| `PostgisFeatureRepository.search` | `AND … = ?` | Fragmentos fijos; categoría, caja y límite van como `?`. |

## 2. Qué protege contra qué

| Amenaza | Quién la frena |
|---|---|
| Un script inyectado en un texto (nombre de proveedor, justificación, pregunta al asistente, objeto del contrato) | El front pinta texto, no HTML; y aunque se colara, la CSP `script-src 'self'` no ejecuta scripts en línea ni de otros sitios. |
| `javascript:` en un enlace | Angular lo marca `unsafe:`; la CSP lo bloquea. |
| Que otra página meta KUPO en un `<iframe>` (clickjacking) | `frame-ancestors 'none'` y `X-Frame-Options: DENY`, también en la API. |
| Que un script ajeno envíe datos a otro servidor | `connect-src` solo permite la API, ElevenLabs y LiveKit; `form-action 'self'`; `base-uri 'self'`. |
| Que el navegador adivine el tipo de un archivo | `X-Content-Type-Options: nosniff`. |
| Que la API se abra como página y ejecute algo | `Content-Security-Policy: default-src 'none'` en `api.`: ni scripts ni estilos ni imágenes. |
| Que una página de otro sitio use la cámara, el micrófono o la ubicación | `Permissions-Policy`: micrófono y cámara solo para este origen; ubicación, pagos, USB, sensores y pantalla, apagados. |
| Que otro origen lea nuestras respuestas con la cookie | CORS solo `https://kupo.lumak.co`; `SameSite=Lax`. |
| Que otra ventana controle la nuestra o que otro sitio incruste nuestros archivos | `Cross-Origin-Opener-Policy: same-origin-allow-popups` y `Cross-Origin-Resource-Policy: same-site`. |
| Inyección SQL | Parámetros `?` y listas blancas en los nombres. |
| Que el buscador indexe la API | `X-Robots-Tag: noindex, nofollow` (menos `/llms.txt` y `/openapi-publico.json`, que son públicos a propósito). |
| Fuerza bruta y abuso de las escrituras y de la IA | `LimitesFilter` por IP. |

**Lo que esto no cubre y un WAF sí:** ataques de volumen (DDoS en capa 7), robots que prueban rutas, firmas conocidas de escáneres (`sqlmap`, `nikto`), reglas virtuales para una vulnerabilidad nueva mientras sale el arreglo, y bloqueo por reputación de IP o por país.

## 3. Cabeceras en producción

Con el Caddyfile nuevo (se activa al desplegar el siguiente tag; hoy producción sigue con las de antes):

| Cabecera | `kupo.lumak.co` | `api.kupo.lumak.co` |
|---|---|---|
| `Strict-Transport-Security` | `max-age=31536000; includeSubDomains` | igual |
| `Content-Security-Policy` | la del front | `default-src 'none'; frame-ancestors 'none'` (Swagger: `default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; …`) |
| `X-Content-Type-Options` / `X-Frame-Options` / `Referrer-Policy` | `nosniff` / `DENY` / `strict-origin-when-cross-origin` | igual |
| `Permissions-Policy` | `camera=(self), microphone=(self)` y el resto apagado | igual |
| `Cross-Origin-Opener-Policy` | `same-origin-allow-popups` | igual |
| `Cross-Origin-Resource-Policy` | `same-site` | igual |
| `X-Robots-Tag` | no (se indexan la portada y las páginas legales) | `noindex, nofollow` salvo `/llms.txt` y `/openapi-publico.json` |

Decisiones para no romper nada:

- **COOP `same-origin-allow-popups` y no `same-origin`:** el expediente y la hoja del QR se abren con `window.open('')` y luego se les asigna la página imprimible. Con `same-origin` el navegador cortaría esa relación y la hoja saldría en blanco.
- **Sin COEP:** `require-corp` bloquearía los mosaicos de OpenStreetMap.
- **`Permissions-Policy`:** el micrófono lo usan el asistente de voz y ElevenLabs; la cámara queda por si la foto del radar pasa a `getUserMedia` (hoy usa `<input capture>`, que no depende de la política). No hay uso de geolocalización en el código.
- **`img-src data:` y `https://tile.openstreetmap.org`, `wss://api.`, ElevenLabs y LiveKit:** no se tocaron.

Comprobación: `curl -sI https://kupo.lumak.co/` y `curl -sI https://api.kupo.lumak.co/health`, o `https://securityheaders.com`.

## 4. WAF: opciones y recomendación

Hoy no hay WAF. El tráfico llega directo al Caddy de borde de la VM (`~/migrador/Caddyfile`), que termina TLS y pasa a `hack-web:80`. Los precios son los publicados a la fecha de esta revisión y hay que confirmarlos antes de decidir.

| | Cloudflare (proxy naranja) | Coraza + OWASP CRS en el Caddy de `web` | Google Cloud Armor |
|---|---|---|---|
| Qué es | WAF y DDoS en la nube de Cloudflare, delante del origen | Módulo de Caddy con las reglas del OWASP Core Rule Set, dentro del contenedor `web` | WAF de GCP, sobre un balanceador de carga HTTP(S) externo |
| Costo | Plan Free: 0 USD (DDoS sin límite, conjunto gratuito de reglas administradas, 5 reglas propias, 1 regla de límite de tasa). Reglas administradas completas y OWASP: plan Pro, unos 20-25 USD al mes. Certificado para `api.kupo.lumak.co`: ver abajo, unos 10 USD al mes | 0 USD; cuesta CPU y memoria de la VM (2 núcleos, 8 GB) | Balanceador (unos 18 USD al mes por la regla de reenvío), política (5 USD), 1 USD por regla y 0,75 USD por millón de peticiones; más el tráfico. Del orden de 30 USD al mes mínimo |
| DDoS de volumen | Sí, es lo que mejor hace | No: llega a la VM | Sí (Google) |
| Reglas OWASP (SQLi, XSS, etc.) | Free: solo el conjunto gratuito; Pro: sí | Sí, CRS completo | Sí (reglas preconfiguradas) |
| Oculta la IP de la VM | Sí | No | Sí |
| Cambios que exige | DNS, modo SSL, IP real, firewall (abajo) | Imagen del contenedor `web` y su Caddyfile; sin tocar DNS ni el Caddy de borde | Balanceador nuevo, mover DNS y el certificado, reemplazar al Caddy de borde que comparte `migrador` |
| Falsos positivos | Pocos con el conjunto gratuito | Muchos al principio: hay que afinar con tráfico real (textos largos en español, JSON con montos) | Moderados |
| Mantenimiento | Bajo | Medio: reglas, afinado y recompilar la imagen cuando suba Caddy | Medio |
| Encaje con este despliegue | Bueno, con un problema de certificado | Bueno | Malo: hay un solo VM y un Caddy compartido; el balanceador cuesta más que la VM de la demo |

**Problema del certificado con Cloudflare.** El certificado Universal de Cloudflare cubre `lumak.co` y `*.lumak.co`, o sea `kupo.lumak.co` sí, pero `api.kupo.lumak.co` (segundo nivel) no. Para ponerlo detrás del proxy hay que comprar Advanced Certificate Manager (unos 10 USD al mes) con `*.kupo.lumak.co`. Alternativas: dejar `api.` en gris (sin WAF, justo donde más se necesita) o renombrar la API a `api-kupo.lumak.co`, lo que rompe la cookie compartida (`Domain=kupo.lumak.co`), CORS y el QR impreso. Conviene confirmarlo en el panel antes de empezar.

### Recomendación

1. **Primero Coraza, solo en detección.** No cambia DNS ni toca el Caddy de borde, no puede tumbar nada (solo escribe en el registro lo que habría bloqueado), cuesta 0 y deja evidencia de qué reglas chocarían con el tráfico real. Pasar a bloqueo cuando lleve unos días sin falsos positivos.
2. **Después Cloudflare Free en `kupo.lumak.co`** si preocupa un ataque de volumen o ocultar la IP de la VM, y con ACM si se quiere `api.` también detrás. Es decisión suya porque cambia el DNS y el Caddy de borde.
3. **Cloud Armor, no:** el costo y el rediseño no se justifican para una sola VM.

### Pasos para Coraza

**Aplicado.** `apps/web/Dockerfile` compila Caddy con el módulo y el `Caddyfile` trae el bloque `(waf)` importado en `api.`. El modo sale de la variable `WAF_MODO` (por defecto `DetectionOnly`; `On` para bloquear, sin recompilar). Diferencias con el ejemplo de abajo: no lee respuestas (`SecResponseBodyAccess Off`, para no retener el WebSocket ni el audio), el límite del cuerpo es 5 MB como el de la API y el registro de auditoría sale por stdout.

1. En `apps/web/Dockerfile`, compilar Caddy con el módulo y copiarlo a la imagen final:

   ```dockerfile
   FROM caddy:2.11-builder AS caddy
   RUN xcaddy build --with github.com/corazawaf/coraza-caddy/v2

   FROM caddy:2.11-alpine
   COPY --from=caddy /usr/bin/caddy /usr/bin/caddy
   ```

   La versión del módulo debe ser compatible con la de Caddy (`xcaddy` lo dice si no).
2. En el Caddyfile, un bloque global y una política común, solo detección:

   ```caddyfile
   {
   	order coraza_waf first
   	servers { trusted_proxies static private_ranges }
   }
   (waf) {
   	coraza_waf {
   		load_owasp_crs
   		directives `
   			Include @coraza.conf-recommended
   			Include @crs-setup.conf.example
   			Include @owasp_crs/*.conf
   			SecRuleEngine DetectionOnly
   			SecRequestBodyLimit 1048576
   		`
   	}
   }
   ```

   e `import waf` en `{$ESQUEMA}://api.{$DOMINIO}` (y, si se quiere, en el del front), antes del `forward_auth`.
3. Mirar el registro: `docker logs hack-web-1 2>&1 | grep -i coraza`. Las reglas que disparan con tráfico legítimo se apagan con `SecRuleRemoveById` o se limitan a una ruta.
4. Cuando no queden falsos positivos, cambiar a `SecRuleEngine On`.

### Pasos para Cloudflare

1. Panel de Cloudflare, zona `lumak.co`: poner en naranja (proxied) `kupo` y, con ACM, `api.kupo`. **SSL/TLS: Full (strict)**: el Caddy de borde ya tiene certificado válido de Let's Encrypt; la renovación por HTTP-01 sigue funcionando a través del proxy.
2. **IP real.** Sin esto, el límite por IP vería todo el tráfico como una sola IP (la de Cloudflare). En `~/migrador/Caddyfile`, en el bloque global:

   ```caddyfile
   {
   	servers {
   		trusted_proxies static <rangos de https://www.cloudflare.com/ips-v4 y ips-v6>
   		client_ip_headers CF-Connecting-IP
   	}
   }
   ```

   y en el `reverse_proxy hack-web:80`: `header_up X-Forwarded-For {client_ip}`. La API (`forward-headers-strategy: native`) toma la última IP no privada de `X-Forwarded-For`, que así es la de la persona. Comprobar con una escritura y mirando la IP en el registro de la API antes de dar por buena la configuración.
3. Mantener `curves x25519mlkem768 x25519` en el borde. Cloudflare negocia el intercambio poscuántico con el navegador; el tramo hacia el origen depende de lo que soporte Cloudflare en ese momento.
4. En el firewall de GCP, abrir 80 y 443 solo a los rangos de Cloudflare. Si no, quien conozca la IP de la VM salta el WAF.
5. WebSocket (`/vivo`): Cloudflare lo soporta en todos los planes; probar que los avisos en vivo siguen llegando.
6. Reglas: activar el conjunto administrado gratuito y una regla de límite de tasa sobre `/asistente*` y `/ai/*`.
7. Revertir es volver a gris la nube del DNS.

## 5. Pendiente

- **WAF** (sección 4). Decisión de quien coordina.
- **`style-src 'unsafe-inline'`.** Angular escribe estilos en línea. Quitarlo exige nonces o `autoCsp` y una prueba completa de las pantallas; no es de bajo riesgo. Mientras tanto, `script-src 'self'` es lo que frena la ejecución de scripts.
- **PDF de facturas.** `LectorFacturas` abre con PDFBox un PDF de hasta 1 MB sin límite de páginas ni de texto extraído. El límite de 20 peticiones de IA por minuto y por IP lo acota. Un tope de páginas es un cambio chico, pero cambia qué PDFs se aceptan.
- **Límite de tasa en memoria** (`LimitesFilter`): hay que pasarlo a Postgres antes de tener dos copias de la API.
- **`/health` público con detalle** (milisegundos por servicio): es una decisión documentada; pasar a `when-authorized` lo esconde pero quita información al monitor.
- **Hoja imprimible y CSP.** `paginaImprimible` (`core/imprimible.ts`) trae un botón «Imprimir» con `onclick="window.print()"`. Una página `blob:` abierta desde el sitio suele heredar su CSP, y `script-src 'self'` no permite manejadores en línea: si el botón no responde, se imprime con Ctrl+P. No se probó en navegadores reales; conviene asignar el evento desde la página que la abre.
- **CSP en modo informe.** Sin un `report-uri` no se ve qué bloquea la CSP en los navegadores reales.

## 6. Pruebas y verificación

- API (JUnit): `ListaBlancaTest` (nombres permitidos y 9 intentos de inyección).
- Front (`node --test`): `radar/hoja-qr.test.mjs` (SVG con script, `onload =`, enlaces y objetos embebidos) y `asistente/markdown.test.mjs` (HTML y `javascript:` quedan como texto).
- Caddyfile: adaptado con `caddy adapt` (`ESQUEMA=http` y `https`) y levantado en la VM para revisar las cabeceras reales de cada ruta.
- Producción, con `curl` (13 de diciembre): redirecciones `rd` (7 variantes), CORS con origen ajeno (403), cookies, `/actuator`, Swagger y `/v3/api-docs` (401 sin sesión), `TRACE` (405).
- Cabeceras: con la imagen `web:0.2.0` y el Caddyfile nuevo, con `ESQUEMA=http` y detrás de respuestas de prueba, las siete rutas revisadas del front y de `api.` traen las cabeceras de la sección 3 sin repetirse, y Swagger recibe su CSP propia.
- API: `ListaBlancaTest` más `CupoTest`, `CupoControllerTest`, `IntentosBloqueadosTest`, `CalibracionTest`, `ExpedienteTest`, `FacturaTest` y `LlamadaTest` (63 pruebas, verdes) contra Postgres (`db:0.2.0`) en la VM.
- Coraza: `xcaddy build --with github.com/corazawaf/coraza-caddy/v2` sobre `caddy:2.11-builder` compila; con `load_owasp_crs` y `SecRuleEngine DetectionOnly`, una petición normal, una con `UNION SELECT`, una con `<script>` y una con `User-Agent: sqlmap` responden 200 y las reglas de SQLi y XSS quedan en el registro (13 líneas). Sin afinar, así que los falsos positivos con el tráfico real están por medir.
