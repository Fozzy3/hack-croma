# Gotchas: corregir sí o sí

Lo que se construyó y **no se comprobó de verdad**: con llaves reales, en un navegador contra el despliegue o con datos reales. Las pruebas automáticas pasan, pero esto falta. Hay que revisarlo antes de la demo o decirlo en el pitch.

Estado al 12 de diciembre de 2026, noche.

## 1. Croma: DIAN con RADIAN, RUES y Procuraduría

- [x] **Croma de verdad:** el RUES respondió en vivo el 12 de diciembre de 2026. Falta poner `CROMA_API_KEY` en el `.env` del servidor.
- [ ] **⚠️ Procuraduría y DIAN en vivo:** la Procuraduría no respondió en tres intentos (Croma avisa que la fuente está caída). Cuando no responde, el proveedor puede quedar **aprobado sin esa consulta**: en la verificación la fuente dice solo "SECOP y RUES". La DIAN no se ha probado: hace falta el CUFE de una factura real y el NIT de quien la emitió.
- [ ] **Forma de las respuestas.** Se sacó de docs.usecroma.com y de la especificación OpenAPI en api.croma.run, pero no se probó. Todo el parseo está en `shared/croma/CromaMapper.java`. Revisar:
  - [ ] **Factura anulada:** no existe un campo "anulada". Hoy se considera anulada si una validación o un evento dice "anulad".
  - [ ] **Evento 031 = reclamo:** es una suposición, la documentación no lo lista. El 037 (endoso) sí está confirmado.
  - [ ] **Procuraduría:** se cuenta la longitud de `records[]`, o 1 cuando `has_records` es verdadero y no trae registros.
  - [x] **RUES:** la fecha de matrícula se lee de `data.entity.registration_date`. Si el número es la cédula de una persona (`identification_class`), no cuenta como la empresa.
- [ ] **⚠️ Consultas lentas:** no llegó ningún 202. Con algunas empresas el RUES tardó más de 30 s y la API corta a los 6 s: sigue sin ese dato. Una que falló respondió en 1 s al repetirla. Antes del pitch, consultar las empresas de la demo hasta que queden en la caché (24 horas).
- [ ] **Pantalla de facturas:** sigue diciendo "DIAN (simulada)" aunque Croma esté activo. Ajustar los textos de F6 y F7.

## 2. Colusión como compuerta

- [ ] **Navegador:** las pantallas `/colusion` y el bloque de cotizaciones en `/cupo` no se abrieron contra la API. Solo se probaron con el build y las pruebas.
- [ ] **Hash de la cédula del representante:** en http fuera de localhost no existe `crypto.subtle`, así que el navegador manda el número normalizado y el back calcula el hash. En producción (https) no aplica, pero hay que comprobarlo.
- [ ] **Huella de movimientos:** la tabla `comparacion_colusion` no está en `Movimientos.huella()`. La integridad depende del hash de evidencia que va sellado en la cadena.

## 3. Sorteo de las llamadas

- [ ] **Semilla del sorteo:** la genera y guarda el servidor hasta la revelación. No hay una fuente pública de azar (drand), así que hay que confiar en el servidor.
- [ ] **Migración:** se renombró de `V2026121203` a `V12_2`. Si alguna base ya la tenía aplicada con el nombre viejo, Flyway va a reclamar. Las bases de prueba se crearon de cero.

## 4. Extensión de Chrome sobre SECOP II

- [ ] **Enlace "Abrir el análisis completo en KUPO":** lleva a `/alertas?contrato=<id>`, pero esa ruta no existe en la web y `/alertas` ignora el parámetro. Falta una ruta de detalle de contrato.
- [ ] **Requerimiento R11:** en `docs/requerimientos.md` describe un panel lateral que no lee la página. Lo que se construyó es una insignia flotante que lee el texto si la URL no trae el código. Hay que actualizar R11 o avisarle al equipo.
- [ ] **Sesión:** la extensión usa la sesión del navegador en kupo.lumak.co. Sin iniciar sesión, la API responde 401.
- [ ] **Páginas reales de SECOP:** se probó con Chromium contra producción y una página local que imita SECOP. Falta probar más páginas reales de community.secop.gov.co, que cambian de estructura.

## 5. Datos y bodega

- [ ] **Proveedores con matrícula del RUES:** `core.dim_proveedor` tiene matrícula en 144.402 de 269.714 empresas. Los demás no tienen fecha.
- [ ] **Hechos del corte del sismo:** procesos, facturas y pagos en la bodega todavía son el corte desde el 10 de agosto de 2026. El histórico completo depende de la descarga de contratos de SECOP II que sigue en curso en Pavilion.
- [ ] **⚠️ Despliegue:** kupo.lumak.co corre una versión vieja (faltan `/cupo/fase` y `/analisis/contrafactual`). Además pide usuario y contraseña del navegador (401) en todas las páginas, también en la demo: quitarlo o darle la clave al jurado.

## 6. Veeduría ciudadana por Telegram

- [ ] **Telegram real:** no se probó con mensajes reales de Telegram. Faltan el botón de ubicación en un celular, el formato real de `location` y que el teclado se cierre después. Todo se probó contra un servidor simulado.
- [ ] **Recorrido completo:** nunca se probó bot → API → web con la API corriendo de verdad. Tampoco la interacción con `ApiTokenFilter` (cuando `API_TOKEN` está puesto), `LimitesFilter` ni `IdempotenciaFilter`.
- [ ] **Navegador:** no se abrieron la sección de `/alertas` ni la capa del geovisor (rombos morados, leyenda y tooltips). Solo compilan.
- [ ] **Polígonos municipales:** el repo no los trae. El municipio se ubica por el centro DIVIPOLA más cercano, hasta 35 km. Cerca de los bordes puede asignar el municipio vecino, y un punto alejado de todo centro queda sin municipio. Lo correcto es cargar los polígonos del DANE en `geo_features`.
- [ ] **Bodega:** con el warehouse conectado, el primer reporte puede tardar unos 8 s y solo mira los 200 contratos más grandes del sismo.
- [ ] **Clasificador de reportes:** usa palabras clave y solo se probó con 13 frases inventadas. Las frases ambiguas pueden quedar mal; por ejemplo, "falt…" le gana a "no llegó".
- [ ] **Variables de entorno:** `VEEDURIA_TOKEN` es obligatoria en la API y en el bot; si falta, el módulo responde 503. `VEEDURIA_SECRETO` es la llave del HMAC. Ninguna está puesta en producción.
- [ ] **Huella del chat:** la que manda el bot depende del token del bot. Si el token se cambia, se reinician el límite por persona y el conteo de vecinos.
- [ ] **WhatsApp:** solo está documentado, no implementado.
- [ ] **Foto adjunta:** no está implementada.
- [ ] **Migración V16:** solo corrió en una base de prueba.

## 7. Cruce de beneficiarios entre actores

- [ ] **Navegador:** no se abrió en un navegador `/entregas`: formulario, hash en el navegador, borrado de la caja de la cédula y botón de demo. Tampoco la capa de cobertura del geovisor: íconos, tooltips, si se monta con los círculos de contratos y cómo se ve en celular. Solo se probó la API en vivo en local.
- [ ] **Alertas en `/alertas`:** las alertas `ayuda_duplicada` viven en su propia tabla, así que **no salen en `/alertas`** y el revisor no las resuelve desde allí.
- [ ] **Integridad:** la huella de `Movimientos` no incluye las tablas de beneficiarios. Una manipulación solo se detecta lote por lote en `/beneficiarios/lotes`, no con `/ledger/verify`.
- [ ] **Datos de afectados:** hogares afectados por vereda se cargan a mano o son sintéticos. No está conectado `fact_emergencia` (UNGRD) de la bodega.
- [ ] **Demo:**
  - [ ] Los códigos DIVIPOLA (66001, 66170, 66682) se escribieron de memoria. Hay que confirmarlos.
  - [ ] Las coordenadas de las veredas son inventadas.
  - [x] `scripts/demo.sh` corrió de punta a punta sobre una base vacía.
- [ ] **Navegador y seguridad:**
  - [ ] `crypto.subtle` exige https o localhost. Probarlo en el dominio de producción.
  - [ ] Los gestores de contraseñas pueden ofrecer guardar la sal.
- [ ] **Re-identificación:** no hay un conteo mínimo por celda, así que una vereda con muy pocas entregas puede delatar a alguien.
- [ ] **Lectura legal:** no la revisó un abogado. El HMAC con sal compartida es seudonimización, y sigue siendo dato personal según la Ley 1581.
- [ ] **Roles:** el rol se declara, no se autentica. Cualquiera puede registrar entregas a nombre de cualquier actor. Pasa lo mismo en todo el sistema.
- [ ] **Volumen:** no se probó con miles de entregas. El límite es 5000 por lote.
- [ ] **Migración V14:** solo corrió en una base de prueba.

## 8. Modo "Ataca el sistema" (`/ataca`)

- [ ] **Producción:** no se abrió en kupo.lumak.co ni contra la API desplegada, detrás de Caddy, con la sesión demo ni con `API_TOKEN` puesto. Sí se vio en local con Chrome headless, en escritorio y en celular.
- [ ] **`CREATE SCHEMA`:** cada ataque crea un esquema `simulacro_*` dentro de una transacción que se revierte. **El usuario de la base en producción necesita el permiso `CREATE SCHEMA`.** No se revisó.
- [ ] **Bodega y Croma:** no se probó con el warehouse ni con `CROMA_API_KEY` conectados.
- [ ] **Candado de la cadena:** cada ataque toma el candado de la cadena durante 130 a 650 ms. Una escritura real que llegue en ese momento tiene que esperar. No se midió con carga.
- [ ] **Aislamiento:** depende de que el `search_path` reanalice las sentencias preparadas. No se probó con el pool de conexiones de producción después de muchas peticiones.
- [ ] **Ataque 4 (beneficiario fantasma):** usa "nadie contesta", no la alerta de teléfono compartido de la idea 1. Hay que revisarlo al juntar con la idea 1.
- [ ] **Pitch:**
  - [ ] **No decir que el ataque "queda en la auditoría".** El bloque y su hash pertenecen al simulacro y se descartan con el rollback.
  - [ ] La relación de los ataques 1 y 4 con sus casos reales es una inferencia nuestra.

## 9. Red de proveedores (`/colusion` → pestaña Red, `GET /analisis/red`)

- [x] **Legal:** la caché `croma_consulta` guarda solo datos de la empresa y huellas, y de la Procuraduría solo cuántos registros hay. Los nombres, documentos y teléfonos que traiga Croma no se guardan.
- [ ] **Campos del RUES en Croma:** los representantes llegan en `related_parties` y la actividad en `primary_activity`. Teléfonos y direcciones llegaron vacíos en las dos respuestas vistas, y no se ha visto un socio: preguntarle a Croma si los entrega.
- [ ] **Columnas de la bodega:** no se probaron contra la bodega real.
  - `core.dim_proveedor.ciiu`: falta ver en qué formato viene.
  - `fact_contrato.unspsc`: se supone de 8 dígitos.
  - `mart.v_direccion_repetida.nits`: se supone que es un arreglo.
- [ ] **Tabla CIIU → UNSPSC:** es nuestra, no oficial, y no está calibrada con casos reales.
- [ ] **Tiempo de respuesta con llave:** con `CROMA_API_KEY`, la compuerta al asignar puede hacer hasta 5 consultas en vivo de hasta 5 s cada una, dentro de la transacción. No se midió.
- [ ] **Grafo en la app:** no se vio corriendo dentro de la app. Solo se revisó un render estático.
- [ ] **Comparaciones viejas:** `cotizan_juntas` solo encuentra las que se guardaron con el NIT normalizado.
- [ ] **Vínculos indirectos:** la quinta señal solo mira vínculos directos. Si A y C se conectan a través de B, no sale.

## 10. Llamada que verifica, sorteo por riesgo y teléfono compartido

- [ ] **ElevenLabs en el navegador:** no se probó con el flujo nuevo. Falta comprobar:
  - [ ] Que `registrar_respuesta` reciba `cantidad` y `atributo` desde el SDK del navegador.
  - [ ] Que el agente acepte `atributo = "ninguno"` y siga el prompt nuevo sin sugerirle cifras al beneficiario.
- [ ] **Voz en el celular:** la pregunta de "¿cuántas…?" con Web Speech no se probó en un celular real.
- [ ] **Navegador:** el panel `/llamada` (cotejo y pesos del sorteo) no se revisó visualmente.
- [x] **Tour de la demo:** `scripts/demo.sh` y los 15 pasos corrieron completos sobre una base vacía el 12 de diciembre de 2026: la factura se paga y la cadena queda íntegra. En la llamada hay que responder la cantidad que dice el tour (16 tanques); con menos, se abre una alerta y **el pago se frena**.
- [ ] **Cantidades de prueba:** lo esperado por familia es la factura dividida entre 5. No es un dato real.
- [ ] **Familias:** cada familia es un código por ronda. La misma familia real en dos facturas cuenta dos veces para el umbral de teléfono compartido.
- [ ] **Llave HMAC:** la de desarrollo es pública. Hay que poner `LLAMADAS_SAL_TELEFONO` en producción. Si después se cambia, las huellas viejas dejan de compararse con las nuevas.
- [ ] **Integridad:** lo reportado y el veredicto no entran a la huella de `Movimientos`. Si se modifican en la base, `ledger.verify()` no falla.
- [ ] **Documentación legal:** `docs/legal.md` no menciona la huella HMAC de los teléfonos.
- [ ] **Pesos de colusión y empresa reciente:** no se probaron con datos reales.

## 11. Sobreprecio con ajuste geográfico (`/precios/ajustado` y la tarjeta en `/cupo`)

- [ ] **Calibración:** los pesos del factor, sus radios y el tope de 1,60 son una propuesta. No se calibraron con costos de flete reales ni con diferencias de precio por región en SECOP o la Tienda Virtual.
- [ ] **Distancias:** son líneas rectas entre centros de municipio, no rutas por carretera ni por río. Una vereda lejana toma el factor del centro de su municipio.
- [ ] **Acceso difícil:** se define por una lista de departamentos, no por la categoría de ruralidad del DANE. Todo Chocó suma +0,25, incluida Quibdó. Zonas rurales apartadas de otros departamentos no suman, por ejemplo la de Tumaco.
- [ ] **⚠️ Flete contado dos veces:** no se sabe si los precios de la Tienda Virtual ya incluyen flete o IVA. Si lo incluyen, el factor cobra el flete dos veces. No se probó con la bodega conectada.
- [ ] **Facturas:** el camino de facturas con la banda ajustada no tiene una prueba propia.
- [ ] **`municipios.json` duplicado:** el archivo quedó en dos lugares, `apps/web/public` y los recursos de la API. Si se actualiza uno, hay que actualizar el otro.
- [ ] **Municipios ambiguos:** un nombre que no lleva al municipio único, como "Armenia" sin el departamento, usa la banda plana. La alerta lo dice.
- [ ] **Parámetros:** se leen al arrancar. Cambiarlos exige reiniciar la API.
- [ ] **Navegador:** la tarjeta nueva de `/cupo` no se abrió en un navegador.
- [ ] **Prueba ajustada:** el corte de una prueba existente de Pereira subió de 1.300.000 a 1.365.000, porque Pereira ahora tiene factor 1,05.

## 12. Fases de la urgencia que se vence (U1-U4, `/cupo/fase`, `/cupo/simular-fase`)

- [ ] **⚠️ Hoy es fase 3 (día 125):** toda asignación real necesita una justificación de 150 caracteres o más. Sin ella la bloquea U3; con una corta se va a revisión (U4). El tour de la web y "Ataca el sistema" ya mandan una. **Cualquier otro script o cliente que cree asignaciones sin justificación se va a frenar.** Ensayar el tour y `/ataca` con la fecha real.
- [ ] **Base legal:** las fases y sus límites son una política propuesta por nosotros, no la ley: 15, 90 y 365 días; 100, 50 y 20 %; base de $1.500 M; 150 caracteres. En el código se cita el art. 66 de la Ley 1523 sin volver a leerlo. El límite de 12 meses viene de la sentencia C-394 sobre el Decreto 1420.
- [ ] **Fecha de la declaratoria:** se sembró el 10 de agosto de 2026, el día del sismo, pero el Decreto 1171 declara el desastre el 11 de agosto. Hay que decidir cuál usar.
- [ ] **El revisor no revisa la fase:** al aceptar una asignación en revisión no se vuelven a aplicar U1 ni U2, así que podría aceptar una después del día 365.
- [ ] **Integridad:** `fase`, `dia_emergencia` y `justificacion` no entran en la huella de `Movimientos`. Si se edita una justificación después, la cadena no se rompe.
- [ ] **Simulador:**
  - [ ] Cualquier rol lo puede usar.
  - [ ] Toma el candado de la emergencia y gasta valores de la secuencia, así que quedan huecos en los ids.
  - [ ] No incluye la colusión en la vista previa.
- [ ] **Escenario del sismo:** en `escenario_sismo.py`, los contratos reales de más de $300 M ahora los bloquea U2.
- [ ] **Navegador:** no se abrió en un navegador el banner, el deslizador de días ni el simulador.

## 13. Máquina del tiempo del sismo (`/contrafactual`, `GET /analisis/contrafactual`)

- [x] **Cifras comprobadas en vivo** el 12 de diciembre de 2026, con la bodega completa: 15,6 M contratos, 23,8 M facturas y 23,5 M pagos.
  - Retenidos: **121 de 1.320** contratos del sismo en SECOP II (9,2 %).
  - Valor retenido: **$253.614 millones**, el 81,5 % del valor total.
  - De lo retenido ya se habían pagado **$17.579 millones**.
  - Tiempo de respuesta: menos de 2 s con la caché de `/analisis/sismo`.
  - El corte del sismo daba 115 contratos y $213.016 millones. Usar las cifras nuevas.
- [ ] **⚠️ El precio atípico explica 100 de los 121** y es una aproximación: valor del contrato más de 10 veces la mediana de su UNSPSC. **En el pitch, decir "habría quedado retenido para revisión", nunca "sobrecosto".**
- [ ] **Tiempo de respuesta:** el límite es de 15 s. `v_direccion_repetida` no está materializada y recorre unas 270 mil filas, así que el primer cálculo en frío podría pasarse.
- [ ] **El precio atípico es una aproximación:** más de 10 veces la mediana UNSPSC del año, no la regla de la app de +30 % por ítem. Dirección, matrícula y precios se leen como están hoy, no como estaban el día de la firma.
- [ ] **El monto retenido es el valor total del contrato,** también cuando el control real actuaría sobre una sola factura.
- [ ] **"Ya pagado":** suma `fact_pago` con `fecha_pago`. Se supone que si tiene fecha, se pagó.
- [ ] **Fuentes vacías:** `core.corte` está vacía, así que la lista de fuentes llega vacía. La pantalla muestra en su lugar la fecha de descarga.
- [ ] **Navegador:** la pantalla no se abrió en un navegador.

## 14. Blindaje técnico (fuzzing, datos personales antes de la IA, calibración de alertas)

- [x] **Fuzzing de 10.000 operaciones:** pasó sin violar ninguna invariante, en 659 s, con la semilla `45303848218717`. Por defecto la suite corre 1.000 operaciones, en unos 30 s.
- [ ] **Qué no cubre el fuzzer:**
  - [ ] Cotizaciones con colusión.
  - [ ] `llamadas.cerrar`.
  - [ ] Precios de referencia variables: el simulado siempre devuelve $1 M.
  - [ ] Las fases de la urgencia.
  - [ ] La banda geográfica.
  - [ ] Concurrencia: corre en un solo hilo.
- [ ] **Datos personales que siguen saliendo hacia la IA:**
  - [ ] El audio que va a Whisper no se tapa.
  - [ ] Lo que se dice en la llamada de ElevenLabs no se tapa.
  - [ ] Una cédula escrita sin la palabra "cédula" o "C.C." pasa sin tapar, a propósito.
- [ ] **Un monto que parece celular se tapa:** un monto sin puntos que parece un número de celular, como "3001234567", sin "$" ni "pesos" cerca, se tapa como `[TEL]`.
- [ ] **Sin prueba real con DeepInfra:** el filtro no se probó con DeepInfra en vivo ni con PDFs de facturas reales.
- [ ] **Motivo al resolver alertas:** `POST /alertas/{id}/liberar` y `/confirmar` ahora **exigen** `motivo`. Cualquier cliente viejo que no lo mande recibe 400. Ya se actualizaron el tour, `demo.sh` y `carga.js`.
- [ ] **Navegador:** la tabla "Precisión de cada regla" de `/alertas` no se revisó visualmente.

## 15. Reputación que mueve el cupo (regla P3, `/proveedores/{nit}/reputacion`, `POST /demo/reputacion`)

- [ ] **Navegador:** no se abrieron ni la curva SVG, ni la tarjeta de demo en `/proveedores`, ni el aviso en `/cupo`.
- [ ] **Pesos y bandas sin calibrar:** son una propuesta, no están calibrados con entregas reales: −15, −10, −8 y +1, con bandas en 80 y 50.
- [ ] **Base del recorte:** si el proveedor no tiene monto máximo propio, la base es su contrato aceptado más grande. Confirmar que esa es la regla que queremos.
- [ ] **Integridad:** `reputacion_evento` no entra en la huella de `Movimientos`. La curva solo la prueba el texto sellado de cada cambio.
- [ ] **Reportes ciudadanos sin rol:** los reportes pueden bajar el máximo a 0, pero nunca abren la alerta `reputacion_critica`, porque no hay un rol que la firme.
- [ ] **Liberar la alerta no rehabilita:** liberar la alerta `reputacion_critica` no rehabilita al proveedor. Eso solo lo hace `POST /proveedores/{nit}/reputacion/rehabilitar`.
- [ ] **Demo:** el contrato de 15 tanques puede quedar en revisión si la bodega marca el precio. Igual pasa P3.

## 16. Base de datos y migraciones

- [ ] **⚠️ Flyway y el orden de las migraciones:** las ramas en paralelo crearon V13 a V21 en desorden (no hay V15, V17 ni V19). Toda base que se haya migrado a medias rechaza el arranque. Me pasó con la base local de desarrollo, que tenía V14 y V16 pero no V13. En local se arregla con `SPRING_FLYWAY_OUT_OF_ORDER=true`. **Antes de desplegar, revisar `flyway_schema_history` en producción.** Si falta alguna versión intermedia, poner esa variable al arrancar.
- [ ] **Conexiones de Postgres:** con varias suites corriendo al tiempo, Postgres se queda sin conexiones ("too many clients"). No es un error del código, pero conviene saberlo.

## 17. Libro abierto para agentes (`/llms.txt`, `/openapi-publico.json`, `apps/mcp`)

- [ ] **⚠️ Legal: `GET /ledger` expone datos personales.** Cada bloque lleva `quien <correo>` o `telegram:<id>`, que pone `Movimientos.sellar`. Eso contradice `docs/legal.md` ("los bloques no llevan datos personales"). Se dejó por fuera de llms.txt, de OpenAPI y del MCP, pero el endpoint sigue abierto. **Hay que guardar una huella del correo, no el correo.**
- [ ] **⚠️ Personas naturales en `/analisis/sismo` en producción:** el subagente vio que la API desplegada devuelve `doc_proveedor` y `proveedor` de contratistas que son personas naturales. La bodega de Pavilion está limpia: 0 documentos que no sean de empresa en `core.fact_contrato` y en `mart.v_contratos_sismo`, el 12 de diciembre de 2026. **Revisar a qué base apunta producción.**
- [ ] **Producción detrás de login:**
  - [ ] Sin sesión, `api.kupo.lumak.co` responde 401, salvo `/health`. Un agente anónimo solo lee los datos de demo, con la cookie `hack_demo=1`.
  - [ ] `kupo.lumak.co` está detrás de autenticación básica, desde un proxy que no está en el repo, así que `/llms.txt` responde 401. Solo el dominio `api.` lo serviría, y eso después de un redeploy con el Caddyfile nuevo.
- [ ] **Producción desactualizada:** `/analisis/contrafactual`, `/beneficiarios/cobertura`, `/veeduria/*` y `/alertas/precision` dan 404 allá. Esas partes del OpenAPI y del MCP no se probaron con respuestas reales de producción.
- [ ] **Sin límite de lecturas por IP:** un agente podría martillar `/analisis/contrafactual`, que es pesado.
- [ ] **Springdoc:** `/v3/api-docs` le pone a `/alertas` el esquema `Alerta` de beneficiarios, porque hay dos records con el mismo nombre.
- [ ] **MCP:** no se probó dentro de Claude Desktop ni Claude Code, solo con un handshake JSON-RPC manual.

## 18. Expediente para la Contraloría (`/alertas/{id}/expediente.json` y `.md`)

- [ ] **⚠️ Resolución 0075 de 2026 de la Contraloría:** el expediente la cita marcada "por verificar". Nadie leyó su texto, solo notas de prensa. El alcance del Decreto-Ley 403 de 2020 es lectura nuestra, y los artículos de la Ley 1474 no se releyeron. **Verificar antes de mencionarla en el pitch.**
- [ ] **Navegador:** no se abrieron el botón, la descarga ni la vista imprimible. Faltan el bloqueador de ventanas emergentes y la impresión.
- [ ] **Sello externo:** la detección del sello RFC 3161 es genérica y nunca se probó con la tabla real de sellos.
- [ ] **Bloques tapados:** en los bloques con `contenidoTapado`, el hash solo se puede recalcular con el texto original de `GET /ledger`, que hoy muestra el correo de quien firmó. Ver la sección 17.
- [ ] **Hash del expediente:** cambia cada vez que crece la cadena, porque incluye la verificación completa.
- [ ] **Reportes ciudadanos:** se cruzan por nombre de municipio. Un nombre con tildes distintas o repetido en dos departamentos puede contar mal.
- [ ] **Roles:** el rol se declara, no se autentica. Cualquiera que mande `X-Rol: coordinador` puede exportar.

## 19. Rendición de cuentas en audio (`/rendicion/{municipio}`, botón en `/geo`, `/resumen` en Telegram)

- [ ] **DeepInfra:** no se probó en vivo, porque no había llave. No sabemos si el modelo copia las cifras al pie de la letra. Si inventa alguna, el verificador la rechaza y se lee la plantilla.
- [ ] **ElevenLabs:** no se probó la voz real. Hace falta `RENDICION_ELEVENLABS_VOZ` con una voz que hable español, y una llave con permiso de texto a voz. Sin eso se usa la voz del navegador, que varía según el sistema operativo.
- [ ] **Navegador:** no se abrieron el botón ni la tarjeta en `/geo`.
- [ ] **Telegram:** `sendAudio` no se probó contra Telegram real.
- [ ] **Bodega:** las cifras de SECOP no se probaron con la bodega conectada. La primera llamada puede tardar unos 8 s.
- [ ] **Caché en memoria:** el guion y el MP3 se guardan en memoria. Después de reiniciar, `/rendicion/audio/{huella}` da 404 hasta que se vuelva a pedir la rendición.
- [ ] **Bloques en la cadena:** se crea un bloque por cada huella distinta, o sea al menos uno por municipio cada día que alguien lo pida.
- [ ] **`RENDICION_ELEVENLABS` vacía en el `.env`** rompe el arranque. Dejarla comentada.

## 20. Sello de tiempo externo de la cadena (RFC 3161, `/cadena/sellos`)

- [ ] **⚠️ Nunca se selló con freetsa.org de verdad.** El 12 de diciembre en la noche freetsa respondió **500 con una página HTML**, incluso a una solicitud hecha con `openssl ts -query` y `curl`: estaba caída, no es el código. Todo se probó con una TSA local de openssl (`src/test/resources/sello/generar.sh`). Antes de la demo correr `SELLO_TSA_REAL=1 mvn test -Dtest=TsaRealTest` (manda un hash al azar). Si freetsa sigue caída, poner otra TSA en `SELLO_TSA_URL` (por ejemplo `http://timestamp.digicert.com`) y probarla igual.
- [ ] **Tokens reales sin probar en el lector propio:** el lector DER es nuestro, sin BouncyCastle. Soporta RSA y ECDSA con SHA-1/256/384/512 y DER de largo definido. Si una TSA responde en BER o con RSASSA-PSS, el sello no se guarda (queda en el log).
- [ ] **Cadena de certificados:** sin `SELLO_TSA_CA` la API solo comprueba la firma con el certificado que trae el token, no que sea de freetsa. Para la cadena completa: poner `SELLO_TSA_CA` con el PEM de https://freetsa.org/files/cacert.pem, o usar `scripts/sellar_cadena.sh verificar`. Sin CRL ni OCSP.
- [ ] **`scripts/sellar_cadena.sh`:** no se corrió contra la API (sí la verificación de openssl contra la TSA local). Necesita `jq`, `curl` y `openssl`.
- [ ] **Programado:** sella cada hora si hubo cambios, 5 minutos después de arrancar. No se probó corriendo. Si hay dos instancias de la API sobre la misma base, cada una sella por su lado.
- [ ] **Navegador:** la tarjeta «Testigo externo» de `/cadena` (botón «Sellar ahora», descarga del `.tsr`) no se abrió. Solo compila.
- [ ] **Pitch:** el sello prueba que la cadena terminaba así en esa fecha, no que los datos sean ciertos. Entre dos sellos (una hora) una reescritura sigue siendo posible.

## 21. Radar de intentos frenados (`GET /alertas/protegido`, banner en `/alertas` y `/geo`)

- [ ] **⚠️ Reintentos inflan los pesos:** cada `POST /asignaciones` bloqueado crea una asignación bloqueada nueva, así que la misma compra reintentada 5 veces cuenta 5 veces su monto. Solo se deduplica por fila (asignación o factura), no por «la misma compra».
- [ ] **⚠️ Pitch:** «protegido» es «frenado antes del giro», no «fraude evitado». Una retención que el revisor luego libera sigue contando. Lo que entra a la cuenta: todo 409 por regla (C, P, U, F) y toda asignación en revisión o factura en rojo al registrarla.
- [ ] **No cuenta:** alertas que aparecen después de registrar la factura (por ejemplo, la llamada a beneficiarios) hasta que alguien intenta pagar y sale F5. Tampoco cuenta lo que se frena dentro de `/ataca` o del simulador de fases (a propósito).
- [ ] **Sin monto:** C3, C7, C10 y el rebloqueo al liberar una alerta (`/alertas/{id}/liberar`) cuentan con lo que faltaba como monto, que puede ser 0.
- [ ] **Datos de la demo:** el tour y `scripts/demo.sh` generan intentos frenados de verdad; el banner los va a mostrar. Revisar la cifra antes de presentar.
- [ ] **Navegador:** el banner no se abrió en `/alertas` ni en `/geo`. Solo compila. Si la API falla, el banner no se muestra.
- [ ] **Migración V22:** solo corrió en la base de prueba.

## 22. Quién hace qué dónde (`GET /geo/3w`) y denuncia asistida (`GET /llamadas/{id}/denuncia`)

- [ ] **Navegador:** no se abrieron la sección "Quién hace qué dónde" de `/geo` (filtros, tabla, cuadros rojos, tooltips, celular, junto a la capa de cobertura) ni "Preparar denuncia" en `/llamada` y en el panel de cotejo.
- [ ] **⚠️ Alerta renombrada:** `posible_duplicidad_entre_actores` ahora es `compra_duplicada_actores`. Las bases viejas conservan el tipo viejo, y se muestran las dos etiquetas. **Revisar el tour, los scripts y el guion del pitch** por si usan el nombre viejo.
- [ ] **Umbral y ventana:** 50 % de palabras en común y 30 días son una propuesta. Cambiar `TRES_W_VENTANA_DIAS` exige reiniciar la API.
- [ ] **Municipios ambiguos:** un municipio con nombre ambiguo queda fuera del mapa. Las entregas de beneficiarios solo traen el nombre, sin departamento.
- [ ] **Filtro por rubro:** el filtro cruza con las entregas solo por nombre igual. "Alimentación" no encuentra "mercado".
- [ ] **Re-identificación:** el 3W publica conteos de entregas por actor y municipio sin un mínimo por celda.
- [ ] **Canales de denuncia:** los nombres y las URL raíz de las entidades no se volvieron a comprobar contra los sitios oficiales. La orientación de a cuál entidad acudir es lectura nuestra, sin revisión de un abogado.
- [ ] **Telegram:** la orientación del recibo de `/reportar` solo se probó contra el servidor simulado.
- [ ] **Hash del bloque en la denuncia:** se busca por el texto `llamada #<id> |`. Si cambia ese formato, el borrador sale sin hash.
- [ ] **Sin autenticación:** `GET /llamadas/{id}/denuncia` está abierto. Sin datos de la familia, pero se puede leer adivinando el id.

## 23. Modo observación SECOP (`/observacion`, `GET /analisis/observacion`)

- [ ] **⚠️ Tiempo contra la bodega real:** las consultas solo se probaron en un Postgres local con datos de juguete. La API local apuntaba al checkout principal, así que el endpoint nuevo no se midió contra la bodega. Lo pesado es una lectura de `core.fact_contrato` desde el 10 de agosto (no hay índice solo por `fecha_firma`), y puede tardar lo mismo que `v_contratos_sismo`, unos 8 s en frío. El límite es de 15 s. Si se pasa, la respuesta trae `incompleto` con la concentración por entidad, y ese resultado no se guarda en la caché. La respuesta trae `tiempos_ms`: mirarlo en la primera llamada.
- [ ] **Umbral de cuantía:** el warehouse no trae el umbral de mínima y menor cuantía de cada entidad, así que la señal de fraccionamiento es la repetición (3 o más contratos en un mes, misma entidad, proveedor y clase UNSPSC), no "justo debajo del umbral".
- [ ] **Umbrales propuestos:** 5 proveedores o más, $1.000 M o más y HHI desde 2.500. No están calibrados.
- [ ] **Municipio:** es el de la entidad que contrata (`fact_contrato.municipio`), no el lugar de la obra.
- [ ] **Nombres de departamento:** el back quita tildes y pasa a mayúsculas. No se comprobó que "Distrito Capital de Bogotá" ni "San Andrés, Providencia y Santa Catalina" coincidan con lo que guarda el warehouse.
- [ ] **Navegador:** la pantalla no se abrió en un navegador, solo compila.
- [ ] **Pitch:** decir "señal para revisar", nunca "corrupción" ni "fraccionamiento ilegal". Son entidades y empresas reales.

## 24. Cuadre a cualquier fecha (`GET /cupo/cuadre?fecha=`, tarjeta en `/cupo`)

- [ ] **⚠️ Historia desde la migración V26:** antes de aplicarla no había historia de topes ni de compromisos. Lo que ya existía entra con su estado de ese día: actor, compromiso y rubro con fecha `-infinity`; asignación y factura con su `creada_en`, pero con el estado de ese día. Para fechas anteriores a la migración la respuesta trae `exacto: false` y una nota. **En producción, el cuadre solo es exacto desde el redeploy.** Se podría rehacer más atrás leyendo los textos de los bloques de la cadena, pero no se hizo.
- [ ] **Hora de la transacción:** cada foto lleva `now()`, la hora en que empezó la transacción. Si una operación empezó antes del instante pedido y terminó después, cuenta como hecha antes.
- [ ] **Integridad:** `historia_cuadre` no entra en la huella de `Movimientos`. Un disparador impide UPDATE y DELETE, pero un superusuario puede desactivarlo. Lo que se puede verificar es el último bloque de la cadena hasta esa fecha, que viene en la respuesta.
- [ ] **TRUNCATE:** si se vacía una tabla vigilada, se borra su historia (lo usan las pruebas). En producción nadie debería hacerlo.
- [ ] **Migración V26 sin V22 a V25:** se creó con ese número a pedido. Ver la sección 16 sobre Flyway y el orden de las migraciones. Solo corrió en una base de prueba.
- [ ] **Navegador:** el selector de fecha y hora de `/cupo` no se abrió en un navegador, solo compila.

## 25. Agente atacante (red team, `/ataca` → «Agente atacante», `/demo/redteam`)

- [x] **Corrida real** el 12 de diciembre de 2026, contra una base de prueba con la API corriendo: 500 intentos en 9,6 s, 231 frenados, 172 retenidos, 97 pasaron, 0 errores (semilla `2544305357535201`).
- [ ] **⚠️ Pitch: pasan 97 de 500, no 3.** Son huecos reales (ver `docs/red-team.md`): fraccionamiento, justificación de relleno o copiada, colusión con ruido, factura duplicada con número alterado, cómplice que contesta la llamada y tolerancias de diseño. Decir «el agente los encontró y están en la cola», no «todo se frena».
- [ ] **Navegador:** el panel (marcador, ráfaga en vivo, cola con aceptar y descartar) no se abrió en un navegador. Solo compila y pasa el build.
- [ ] **Producción:** no se corrió en kupo.lumak.co. Necesita el mismo permiso `CREATE SCHEMA` de la sección 8.
- [ ] **Candado de la cadena:** cada tanda de 25 intentos tiene el candado unos 0,5 s; una corrida de 500 lo toma 20 veces. No se midió con escrituras reales al mismo tiempo.
- [ ] **Precios fijos:** el agente usa su propio catálogo de precios (`CatalogoEnsayo`), no la bodega. Un ítem real sin referencia en la TVEC no se prueba aquí.
- [ ] **Registro simulado:** las empresas de papel con NIT 999 al azar no están en el registro simulado y caen por `sin_verificar`. Con NIT real y Croma no se probó.
- [ ] **Ráfaga en vivo en memoria:** los intentos de la ráfaga solo viven en la memoria de la API (últimas 5 corridas). Con varias instancias o tras reiniciar, la web ve el resumen pero no la lista. Una corrida que quedó «corriendo» al reiniciar se marca fallida.
- [ ] **Cola sin deduplicar:** cada noche suma unas 100 propuestas, muchas del mismo hueco. Falta agrupar por tipo y variante.
- [ ] **Hora de la corrida nocturna:** la de las 2:00 no se vio correr; solo se probó que está apagada en las pruebas.
- [ ] **Migración V27:** solo corrió en una base de prueba. Las ramas en paralelo pueden traer V22 a V26 después: revisar la sección 16.

## 26. Radar ciudadano contra entregas fantasma (QR por entrega, fotos sin EXIF, regla F10, k-anonimato)

- [ ] **⚠️ Riesgo de abuso:** basta que 3 personas digan "no llegó", por el QR o por veeduría, para frenar **todos** los pagos del proveedor (F10). Los reportes de veeduría cuentan para cualquier entrega con recibido del mismo municipio, no solo para la reportada. El GET del QR solo pide `X-Rol`, que se declara y no se autentica. **Acordarlo con el equipo antes del pitch.**
- [ ] **Navegador:** no se abrieron `/confirmar/{token}`, el botón "QR para la comunidad" de `/facturas` con su hoja imprimible, ni los "<5" en `/geo`, `/alertas` y cobertura.
- [ ] **QR impreso:** no se escaneó con un celular. Solo se decodificó con ZXing en las pruebas.
- [ ] **Telegram:** `/start <código>`, el teclado de respuestas y las fotos solo se probaron contra el servidor simulado.
- [ ] **Producción:** la ruta `@radar` de Caddy y la excepción del `ApiTokenFilter` no se probaron detrás de Caddy ni de oauth2-proxy.
- [ ] **Demo:** el QR impreso desde la demo apunta a `api-demo`. Un celular sin la cookie `hack_demo` llega a la API real y recibe 404. **Abrir `/demo` en el celular antes.**
- [ ] **Variables de entorno:**
  - [ ] El QR depende de `VEEDURIA_SECRETO` o `VEEDURIA_TOKEN`. Si cambian, todos los QR impresos dejan de servir. Sin ellas, los endpoints del QR dan 503.
  - [ ] `RADAR_WEB_URL` apunta a localhost por defecto y `TELEGRAM_BOT_USUARIO` viene vacía. Ninguna está puesta en producción.
- [ ] **Identidad por IP en la web:** vecinos detrás de la misma red cuentan como uno solo.
- [ ] **Una sola vez por factura:** si el revisor libera la alerta `entrega_fantasma`, esa factura no la vuelve a abrir aunque lleguen reportes nuevos.
- [ ] **Fotos:**
  - [ ] Se pierde la orientación EXIF, así que la foto puede salir de lado.
  - [ ] Se rechazan JPEG en CMYK, HEIC y WebP.
  - [ ] La foto puede mostrar caras o casas.
- [ ] **k-anonimato:** k = 5 es una propuesta. No cubre `/beneficiarios/entregas`, `/rendicion` ni los textos de las alertas, que llevan conteos exactos.
- [ ] **Nueva dependencia:** `com.google.zxing:core:3.5.3`. El build de Docker la descarga.
- [ ] **Migración V28:** solo corrió en bases de prueba y en la base local de desarrollo.

## 27. CI/CD (`.github/workflows/ci.yml`, `release.yml`, `despliegue.yml`)

- [ ] **⚠️ El despliegue automático nunca corrió.** Faltan los secrets `VM_HOST`, `VM_USUARIO`, `VM_LLAVE_SSH` y `VM_HUELLA`, y la variable `DOMINIO` (ver `despliegue/README.md`). Sin ellos el trabajo se salta. Probarlo primero a mano: *Actions → despliegue → Run workflow*.
- [ ] **Volver atrás no deshace migraciones:** el rollback solo cambia la versión de las imágenes. Si la versión nueva aplicó una migración, la vieja arranca sobre el esquema nuevo.
- [ ] **Usuario de SSH:** necesita permiso sobre Docker en la VM y escritura en `VM_DIRECTORIO`.
- [ ] **CI nuevo sin correr:** los trabajos `bot`, `mcp` y `extension`, y las pruebas de node de todo el front, no habían corrido en GitHub antes de este commit.

## 28. Bodega completa (12 de diciembre de 2026, noche)

- [x] **Carga completa sin errores:** `core` tiene el histórico de SECOP I y II (15,6 M contratos) y no hay ningún documento que no sea de empresa en `core.fact_contrato`.
- [ ] **⚠️ `/analisis/sismo` en frío tarda unos 12 s**, cerca del límite de 15 s de la consulta. Después queda en caché. **Abrirlo una vez antes de la demo para calentarlo.** Si se pasa del límite, subir el timeout o materializar `mart.v_contratos_sismo`.
- [ ] **`core.corte` volvió a llenarse** con 16 tablas. Ver si la pantalla de la máquina del tiempo ya muestra las fuentes.

## 29. Datos reales al entrar con Google (`MODO_DATOS`, `GET /modo`, servicio `real`)

- [x] **Probado de punta a punta contra la bodega real**, con una base vacía y `MODO_DATOS=real`. Se cargaron:
  - 5 actores, con $151.880 M comprometidos.
  - 6 rubros.
  - 65 proveedores, todos con RUES: 47 aprobados y 18 en revisión.
  - 78 asignaciones: **0 aceptadas**, 23 en revisión por falta de precio de referencia y **55 bloqueadas** (45 por U2, el tope de la fase, y 10 por P1).
- [ ] **⚠️ Con Google ninguna asignación real queda aceptada sola, así que la carga inicial trae 0 facturas.** Para ver facturas reales, un revisor libera contratos y luego se corre `escenario_sismo.py --solo-facturas` (está en `despliegue/README.md`). Probado: un contrato liberado cargó 5 facturas reales con su CUFE. **Para el pitch: "de 78 contratos reales del sismo, nuestras reglas habrían bloqueado 55 y mandado 23 a revisión".**
- [ ] **Llamadas solo en demo:** con Google, la llamada a beneficiarios devuelve 409 `solo_en_demo`, porque crea respuestas simuladas. En modo real ninguna factura llega a pagarse por ese camino. Es a propósito.
- [ ] **⚠️ La carga tarda unos 25 minutos.** Cada proveedor tarda unos 20 s en verificarse, porque `ProveedoresWarehouse.consultar` recorre todo `core.dim_proveedor` con una regexp para contar "misma dirección". Pasa también con cada inscripción manual. Si la carga se corta, no se repite sola: hay que vaciar la base.
- [ ] **Servicio `real` sin probar en Docker:** no se construyó la imagen `docker/real` ni se probó el servicio dentro de compose (con `--wait`, con una base que no está vacía, sin bodega).
- [ ] **Navegador:** no se vieron en un navegador la etiqueta de modo, los botones ocultos ni los mensajes de pantalla vacía.
- [ ] **Agente atacante:** sus corridas se guardan en la base real, rotuladas como simulacro en el panel.
- [ ] **Texto de la alerta de SECOP:** las facturas reales muestran "ya se cobró en SECOP". Es cierto, pero el texto dice "en otro contrato" cuando es el mismo.
- [ ] **⚠️ Cualquiera que entre con Google puede escribir en la base con datos reales**, porque el rol se elige en pantalla.

## 30. En vivo por WebSocket (`/vivo`) y sincronización silenciosa de los datos reales

- [x] **Comprobado en local contra la bodega:**
  - La carga real completa bajó de unos 25 minutos a **154 s**, gracias a `mart.mv_direccion_proveedor`.
  - Durante la carga, 212 bloques sellados se convirtieron en solo 38 mensajes por WebSocket, como mucho uno por área cada segundo.
  - El handshake da 403 con un Origin ajeno y 101 con uno permitido.
  - Los simulacros no emiten nada.
  - `--nuevos` no duplica: una segunda pasada dice "sin novedades".
- [ ] **Navegador:** no se vieron en un navegador el punto de estado ni los refrescos silenciosos, ni cómo se pausa la conexión con la pestaña oculta y vuelve al mostrarla.
- [ ] **Docker:** no se probaron en Docker el ciclo del servicio `real` cada `SYNC_MINUTOS`, el camino con `API_TOKEN` ni un `docker compose` completo con oauth2-proxy real. Caddy sí se probó, con un servidor de autenticación de prueba.
- [ ] **⚠️ La bodega debe tener `mart.mv_direccion_proveedor`** y hay que refrescarla cada vez que se recarga `dim_proveedor`. Si falta, falla la verificación de proveedores.
- [ ] **Una sola instancia de la API:** los avisos viven en memoria. Con varias copias de la API, cada una solo avisa de lo suyo. En un reinicio se pierden mensajes, pero el navegador refresca al reconectar.
- [ ] **Área por texto del sello:** el área de cada aviso sale del texto del sello. Un `sellar(...)` nuevo o con otro texto cae en "cadena", y entonces solo se refresca la auditoría.
- [ ] **Límite por IP:** se permiten 8 conexiones por IP. En el wifi del evento, con muchas pestañas, podría quedarse corto. Se ajusta con `app.vivo.por-ip`.
- [ ] **Límites de `--nuevos`:**
  - No sube los compromisos, así que los contratos nuevos que no caben quedan bloqueados.
  - Omite los contratos con un tipo de gasto nuevo o con proveedor que no está en el RUES.
