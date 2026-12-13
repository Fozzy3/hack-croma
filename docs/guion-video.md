# Guion del video (88 segundos)

**La idea:** KUPO es **un retrato renacentista que cobra vida** y persigue al funcionario por el Claustro. Cada vez que va a pagar, el retrato **saca la mano del marco y lo frena**. Las reglas se explican con objetos de verdad (un vaso, un sello, unos clips) y cada objeto corta al sistema real haciendo lo mismo.

De [Dollar Shave Club](https://www.youtube.com/watch?v=ZUG9qYTJMsI) sale la caminata hablando a cámara, con cara seria mientras pasan cosas absurdas. De [Loom](https://www.youtube.com/watch?v=bgOu-fN0QT4), que el producto le hable al personaje. Lo nuestro es el lugar: un claustro de derecho donde todo es solemne, menos lo que ocurre.

![Tablero con las ocho escenas](video/tablero.jpg)

**Animaciones de referencia**, con personajes en pixel art, subtítulos y las pantallas reales de la aplicación. Sus tiempos y textos son propios: no siguen la tabla de abajo.

- [`video/referencia-2/referencia.mp4`](video/referencia-2/referencia.mp4) (2 minutos): la sátira. Una estatua explica el tope, Pacioli el motor de reglas, La escuela de Atenas las fuentes de datos, La ciudad ideal la arquitectura ([imagen](video/referencia-2/arquitectura.png)) y el Hombre de Vitruvio los canales: web y Telegram hoy; extensión y WhatsApp, en camino.
- [`video/referencia-1/referencia.mp4`](video/referencia-1/referencia.mp4) (89 segundos): la primera, casi toda en la aplicación.

Para cambiar una se edita su `animar.py` y se corre `python3 animar.py`.

## Personajes

| Quién | Cómo es |
|---|---|
| **Funcionario** | Con afán y buena persona. Solo quiere sellar y seguir. No es corrupto ni tonto. Camisa clara y saco |
| **Croma** | El retrato: pose de la Gioconda, manos cruzadas, media sonrisa. Nunca levanta la voz. Manto o chal oscuro |
| **Proveedor** | Cinco segundos, con bigote falso. Puede ser el mismo funcionario |
| **Marta** | La beneficiaria. Seria, sin actuar de más. **Con ella no hay chistes, ni marco, ni pinturas** |

Se graba con tres personas. Con dos también: quien hace de proveedor hace de funcionario, y Marta la graba quien hace de Croma.

## Estilo visual

El Claustro ya tiene los colores y los arcos de nuestra landing, así que el video y la página se ven como una sola cosa.

| Color | En el lugar | Qué significa en el video |
|---|---|---|
| Tinta `#0E0E0E` | El bronce de la estatua | Fondos y rótulos |
| Papel `#F5F5F2` | Columnas y paredes | Facturas, Marta |
| Cinabro `#B3321F` | Tejas y ladrillo | Freno: tope, sello, alerta |
| Ultramar `#1F3A6B` | El agua del vaso | La plata |
| Ocre `#E0B35A` | Los marcos dorados | Croma y los números romanos |

- **Encuadre:** de frente y simétrico, con el personaje centrado en un arco o entre dos columnas. La cámara es tan seria como el edificio; el chiste lo hace lo que pasa adentro.
- **Letra:** IBM Plex Sans en negrita y el remate en cursiva, como en la landing: «Quieto ahí. *¿Y sí llegaron?*»
- **Capítulos** con tono de tratado antiguo: «I. Del proveedor y su bigote», «II. Del vaso y su tope», «III. De la factura que volvió», «IV. De la llamada». Duran menos de un segundo.
- **Luz:** un solo lado iluminado y el resto oscuro. Si se graba de noche, mejor: se parece más a un cuadro.
- **Humor:** nadie se ríe ni actúa de chistoso. Después de cada remate, medio segundo quietos.

Los rótulos ya están hechos en [`video/rotulos/`](video/rotulos): PNG transparentes de 1920 × 1080, para poner encima del video. Para cambiar un texto se edita `video/fuente.html`.

## Guion

| # | Tiempo | Mesa | Corte al sistema | Se oye |
|---|---|---|---|---|
| 1 | 0–8 s | **Corredor alto.** El funcionario levanta el sello PAGADO en una mesita. A su lado, un retrato quieto. **La mano sale del marco y le agarra la muñeca.** Imagen congelada y título | | **Funcionario:** «Ochenta tanques de agua. Listo, pago». **Croma:** «Quieto ahí. ¿Y sí llegaron?» |
| 2 | 8–20 s | **Corredor alto.** Croma camina hacia la cámara con el marco puesto alrededor de la cara. Detrás, el funcionario lo sigue y se le van cayendo papeles | Las cifras, grandes, encima | **Croma:** «Después del sismo se firmaron 1.215 contratos. El 89 % de la plata, sin concurso. Yo reviso cada gasto antes de pagar: de entidades, ONG y cooperantes». |
| 3 | 20–30 s | **Escalera.** El proveedor sube con una carpeta. Arriba lo espera el retrato, que le despega el bigote | **Proveedores:** Obras Nuevas Ejemplo, en revisión | **Proveedor:** «Buenas. Empresa muy seria». **Croma:** «Creada hace menos de tres meses. Y con la dirección de otra. A revisión». |
| 4 | 30–44 s | **Mesa con el patio desenfocado atrás.** Un vaso con una raya roja que dice TOPE. El funcionario sirve agua y la mano tapa el vaso al llegar a la raya. Después sube la raya y sigue sirviendo | **Cupo:** «Contrato bloqueado. A Agua le faltan $ 35.000.000». Luego el tope sube de $300 a $345 millones | **Croma:** «Cada rubro tiene un tope. ¿Cincuenta tanques más? No caben». *(pausa)* «Llega una donación, alguien la verifica y el tope sube». |
| 5 | 44–51 s | **Corredor.** El funcionario le pasa una factura al retrato. Pasa otra igual. Vuelve hecha un avión de papel | **Facturas:** «Bloqueada. CUFE repetido» | **Funcionario:** «Esta factura. Y esta otra». **Croma:** «Es la misma». |
| 6 | 51–57 s | **Mesa, desde arriba.** Tres golpes de sello | Factura anulada en la DIAN *(simulada)* · «Otro actor ya compró lo mismo» · geovisor | **Croma:** «¿La DIAN la anuló? ¿Otro ya compró lo mismo? También lo veo». |
| 7 | 57–78 s | **La llamada.** Ver abajo | Factura de amarillo a rojo: «Pago frenado por una alerta» | Ver abajo |
| 8 | 78–88 s | **Patio.** Una fila de papeles unidos con clips; sacan uno y la cadena se abre. Después, los dos dedos a punto de tocarse, como en *La creación de Adán* | **Auditoría:** cadena verificada. Corte a la pintura y logo | **Croma:** «Todo queda encadenado: si alguien cambia algo, se nota». *(pausa)* «KUPO. Valida antes, no después». |

### La escena 7, plano por plano

Es la que hay que presumir. Aquí se acaba la música y el video cambia de ritmo: los cortes pasan de dos segundos a planos largos.

| Tiempo | Plano | Se oye |
|---|---|---|
| 57–60 s | El funcionario vuelve a levantar el sello | **Funcionario:** «Papeles en regla. ¿Ahora sí?» **Croma:** «Falta preguntarle a alguien». |
| 60–62 s | Clic en **Llamar**. La música se corta en seco | Un celular timbra |
| 62–70 s | Pantalla partida: a la izquierda la mesa quieta; a la derecha Marta contesta | **Asistente (voz real del sistema):** «Nos informan que en Pereira ya entregaron: tanques de agua. ¿Usted recibió lo suyo?» |
| 70–73 s | Primer plano de Marta | **Marta:** «No. No me ha llegado nada». |
| 73–75 s | Silencio. El funcionario, con el sello en el aire, mira a cámara | Nada. Dos segundos completos |
| 75–78 s | La factura se pone roja y ese rojo tiñe toda la mesa. El funcionario baja el sello y lo deja a un lado | **Croma:** «El pago se frena. Y decide una persona». |

## Escenografía

Casi todo lo pone el Claustro. Falta esto:

| Cosa | Cómo se hace |
|---|---|
| **El marco** | Cartón de 60 × 80 cm con una ventana recortada, forrado en papel dorado o pintado de ocre. Dos tiras más angostas pegadas encima le dan relieve. Debe pesar poco: Croma camina con él |
| **El retrato quieto** | El marco parado sobre una mesa con tela oscura detrás. Croma se sienta entre la tela y el marco |
| **El manto** | Un chal, una bufanda ancha o una ruana oscura |
| **Facturas, PAGADO, TOPE y AGUA** | [`video/utileria.pdf`](video/utileria.pdf): tres facturas EJ-101 iguales y los letreros. El de PAGADO se pega a un corcho o una tapa |
| **El vaso** | **Plástico** transparente, cinta roja y una gota de colorante azul |
| **La cadena** | Seis hojas unidas con clips grandes. La sostienen dos personas |
| **El bigote** | Cartulina negra y cinta |
| **Rincón de Marta** | Otro lugar, con luz suave y pared sencilla. Sin escombros ni disfraz: no se representa el dolor de nadie |

### Cuidar el lugar

- **Pedir permiso** a la organización para grabar y preguntar hasta qué hora se puede estar en el patio y los corredores.
- No tocar, tapar ni apoyar nada en cuadros, placas, columnas ni la estatua. Ningún chiste ni sello encima de las pinturas religiosas.
- Nada cerca de la baranda del segundo piso: ni el vaso, ni el marco, ni el avión. La mesa va a dos metros y el avión se lanza hacia adentro.
- Que no se reconozcan personas ajenas al equipo, ni usar el escudo de la universidad: no dar a entender que respalda el proyecto.
- Nada de logos de la DIAN, SECOP ni entidades reales en los papeles.

## Cómo grabarlo

Celular en trípode, **horizontal, 1080p a 60 cuadros**, con exposición y foco bloqueados. Se graba por lugar, no en el orden del video:

1. **Corredor alto** (45 min). Escenas 1, 2, 5 y la mesa de la 7. La 2 se graba caminando hacia atrás, con otra persona guiando a quien lleva el celular.
2. **Escalera** (15 min). Escena 3.
3. **Mesa** (30 min). El vaso de frente, con el patio atrás. Después desde arriba: sellos y papeles.
4. **Patio** (15 min). Escena 8: cadena y dedos.
5. **Marta** (10 min), aparte y en vertical.

**La luz manda.** Con luz de día se graban primero corredor y patio. De noche, todo se puede hacer en el corredor y la mesa, con una sola lámpara o la linterna de otro celular a 45 grados, tapada con papel mantequilla. Las fotos de `video/fotos/` sirven de fondo si falta el plano abierto.

Trucos que se deciden al grabar:

- **La mano.** Croma espera quieto, como una pintura, dos segundos antes de sacarla. Esa quietud es la que sorprende.
- **Entrar al cuadro.** Al final de cada escena, acercar el celular hasta que la tela oscura del retrato llene la imagen. Ahí va el corte al sistema.
- **El sello.** Grabar un golpe seco contra la mesa en cada escena, para cortar con el sonido.
- **El audio.** Un segundo celular grabando sobre la mesa, fuera de cuadro. Grabar también diez segundos de silencio del cuarto.
- Tres tomas por frase, cada vez más rápidas. Casi siempre sirve la última.

### Lo que se graba del sistema

Base recién cargada: `make reset`, `make dev`, `make web` y `make demo`. Ventana de 1920 × 1080, para poder acercarse en edición sin perder nitidez, y sin marcadores ni notificaciones.

| Toma | Rol | Qué hacer |
|---|---|---|
| A. Proveedor | cualquiera | **Proveedores**, quieto sobre Obras Nuevas Ejemplo |
| B. Cupo bloqueado | actor | 50 tanques de $1.100.000 para Agua, proveedor Acueductos Ejemplo |
| C. Sube el tope | ordenador del gasto, luego coordinador | Cooperante Ejemplo compromete $150 millones; el coordinador lo verifica y la barra de Agua sube |
| D. Factura repetida | actor | En el contrato de tanques, cargar `docs/demo/factura-tanques.xml`. Después, **Registrar otra factura** con el mismo archivo |
| E. DIAN la anuló | actor | Registrar una factura con un CUFE de 96 caracteres terminado en `ffff` |
| F. Otro ya compró | ordenador del gasto, luego supervisor | Fundación Ejemplo pide 2 tanques iguales para Pereira, Risaralda. Mostrar la alerta |
| G. Geovisor | cualquiera | Un acercamiento lento. Necesita el warehouse; si no está, se quita |
| H. Recibido | supervisor | Recibido completo de EJ-101, 80 tanques |
| I. Llamada | supervisor | Desde el celular, abrir el contrato de tanques → **Llamar** ([cómo](llamada.md)). Marta dice que no |
| J. Cadena | cualquiera | **Auditoría**: cadena verificada |

La voz del asistente se toma de la toma I. Del saludo a la pregunta se corta en edición.

## Edición

En CapCut o DaVinci Resolve, 1920 × 1080. Color: contraste +15, saturación −18, sombras abajo y bordes oscurecidos. Es el ajuste del tablero.

| Efecto | Dónde | Cómo |
|---|---|---|
| **Congelado con borde** | Escena 1 | Congelar cuando la mano agarra, recortar a los dos, borde blanco grueso y `titulo.png` detrás |
| **Nace del humo** | Antes de la escena 1, un segundo | Grabar la pantalla de la landing: el humo forma la Gioconda. Fundir con Croma en la misma pose y tamaño |
| **El sistema en un arco** | Cada captura | Poner `ventana-arco.png` encima: la pantalla se ve por un arco del Claustro |
| **Entrar al cuadro** | Cada corte al sistema | Acercamiento rápido con desenfoque, cinco cuadros, y sigue la captura ya en movimiento |
| **El objeto es el dato** | Escena 4 | Alinear la raya roja del vaso con la línea del tope en la barra y pasar de una a otra con fundido corto |
| **Cortes con golpe** | Escena 6 | Un cuadro blanco y el sonido del sello en cada cambio |
| **Silencio** | Escena 7 | Quitar música y sonido del cuarto de 73 a 75 s |
| **Contagio rojo** | Escena 7 | El rojo de la factura se extiende a la mesa con una capa de color |
| **Cadena** | Escena 8 | Reproducir al revés el clip que se sale: la cadena se arma sola |
| **Dedos** | Escena 8 | Misma posición que en *La creación de Adán* de la landing; fundir de la mano real a la pintura |

- **Ritmo:** un corte cada 2 o 3 segundos hasta el 57. En la llamada, planos largos.
- **Subtítulos** grandes, de tres o cuatro palabras. Muchos lo verán sin sonido.
- **Capturas:** acercarse a una sola cifra o frase. Nunca la pantalla completa más de un segundo.
- **Música:** clavecín o cuerdas barrocas con percusión moderna, sin voz y de uso libre (la Biblioteca de audio de YouTube sirve). Entra en el congelado, se corta con el timbre y vuelve en la 8.

Textos obligatorios en pantalla:

- En cada captura del sistema: «Empresas y datos ficticios».
- Escena 2: «SECOP II, consulta del 12 de diciembre de 2026».
- Escena 6: «Verificación DIAN simulada».
- Escena 7: «Llamada simulada».
- Cierre: «Complementa a SECOP, no lo reemplaza».

## Si falta tiempo

Se recorta en este orden: la escena 6, el bigote de la 3 y el avión de la 5. No se tocan la mano del retrato, el vaso ni la llamada. El video debe durar entre 60 y 90 segundos.

## Antes de grabar

- [ ] Permiso para grabar en el Claustro y hora límite confirmados.
- [ ] Todos leen el guion en voz alta con cronómetro. Si pasa de 88 segundos, se quitan palabras.
- [ ] La llamada funciona en el celular real, con el micrófono permitido.
- [ ] Primero se graban las capturas: si algo falla, queda tiempo para arreglarlo.
- [ ] Video exportado y visto completo en otro celular, con y sin sonido.
- [ ] Publicado antes de las 9:00 a. m. del domingo. El cierre es a las 9:50.

## Publicación

[Ver en LinkedIn](https://es.linkedin.com/posts/carlos-mora027_govtech-gesti%C3%B3ndelriesgo-softwarelibre-activity-7537919602111082496-oV0o), 13 de diciembre de 2026:

> Buscamos un municipio para poner a prueba KUPO.
>
> ¿Qué pasaría si una alcaldía pudiera verificar el gasto de una emergencia antes de pagarlo?
>
> Eso es lo que hace KUPO: ayuda a controlar el presupuesto disponible, verificar proveedores y facturas, y comprobar que las ayudas realmente lleguen a sus destinatarios.
>
> Desarrollamos KUPO durante el GovTech Hackathon 2026 y ahora queremos llevarlo a un escenario real: un piloto de tres meses con un municipio.
>
> ¿Por qué probarlo?
>
> Bajo costo: funciona en una sola máquina por menos de 60 USD al mes.
>
> Software libre: licencia GPL, sin dependencia tecnológica obligatoria del equipo desarrollador.
>
> Transparencia: consulta información de SECOP II y publica los contratos en el estándar abierto OCDS.
>
> Pero no queremos venderlo como una solución terminada. El piloto también permitirá conectar los registros de beneficiarios, validar consultas a la DIAN con facturas reales y ajustar las reglas de control junto con la entidad.
>
> Buscamos una alcaldía dispuesta a probar, validar y construir con nosotros una herramienta que ayude a gestionar mejor los recursos durante una emergencia.
>
> Si trabajas en una alcaldía, en gestión del riesgo o en cooperación, nos gustaría conversar contigo. Y si conoces a alguien que pueda estar interesado, ¡compártele esta publicación!
>
> 🔗 https://kupo.lumak.co
>
> Con Croma y Colombia Tech.
>
> #GovTech #GestiónDelRiesgo #SoftwareLibre #Transparencia #InnovaciónPública
