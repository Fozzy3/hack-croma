# Guion de la locución (plan B)

Voz clonada de Juan Felipe con OmniVoice (`~/mi-voz-omnivoice/`, referencia empática), unas 180 palabras y 74 s de voz en un video de 88 s. Una frase por línea en [`frases.txt`](frases.txt): la línea N se guarda como `wav/NNN.wav` y corresponde a la línea con `"voz": N` en `../video/escenas.json`.

**Licencia:** los pesos de OmniVoice son CC-BY-NC. Esta locución sirve para la entrega del hackathon (uso no comercial), pero no para un uso comercial de KUPO.

En `frases.txt` el texto va escrito como se pronuncia: números en letras, «Kupo», «Secop», «Siif» y «Sigob». En pantalla y en los subtítulos va la forma escrita (`texto` en `escenas.json`).

| # | Escena | Se dice | Dura |
|---|---|---|---|
| 1 | Cifras | Después del sismo se firmaron mil doscientos quince contratos. | 4,8 s |
| 2 | Cifras | El ochenta y nueve por ciento del valor fue sin concurso. | 4,1 s |
| 3 | Problema | Y los problemas se descubren cuando la plata ya salió. | 4,0 s |
| 4 | Giro | Kupo hace lo contrario: valida antes de pagar. | 3,5 s |
| 5 | I. Cupo | Cada rubro tiene un tope. Si un contrato no cabe, se bloquea. | 4,4 s |
| 6 | I. Cupo | Llega una donación, alguien la verifica y el tope sube. | 4,1 s |
| 7 | II. Proveedor | Una empresa recién creada, con la dirección de otra, queda en revisión. | 5,2 s |
| 8 | III. Factura | Una factura repetida se bloquea, aunque le cambien el número. | 4,6 s |
| 9 | IV. Llamada | Y antes de pagar, Kupo llama a la familia para preguntar si la ayuda llegó. | 5,4 s |
| 10 | IV. Llamada | Si dice que no, el pago se frena. Y decide una persona. | 3,9 s |
| 11 | V. Auditoría | Todo queda encadenado en la auditoría: si alguien cambia algo, se nota. | 5,2 s |
| 12 | VI. Viabilidad | Kupo arranca con un piloto en un municipio. | 3,2 s |
| 13 | VI. Viabilidad | Corre en una sola máquina por menos de sesenta dólares al mes. | 4,6 s |
| 14 | VI. Viabilidad | Es software libre y publica en el estándar de contratación abierta. | 5,0 s |
| 15 | VI. Viabilidad | Y se conecta con el Siif y con el sistema Sigob, por la plataforma de interoperabilidad del Estado. | 6,5 s |
| 16 | Cierre | Complementa a Secop, no lo reemplaza. | 2,8 s |
| 17 | Cierre | Kupo valida antes, no después. | 2,3 s |

## Cómo se generó y qué revisar

- Tres corridas en Colab (GPU T4), con un gasto total de unas 0,15 unidades: 0,056 la primera (17 frases), 0,059 la segunda (rehizo la 15, la 16 y la 17) y 0,037 la tercera (dos variantes de la 16, que se descartaron).
- La primera versión de la 17 («Kupo. Valida antes…») se comía la palabra «Kupo». Se dejó «Kupo valida antes, no después.», sin punto en medio.
- Whisper transcribe la 16 como «Complementa seco» y la 15 como «sistema Sigop». Puede ser el reconocedor y no la voz, pero **hay que escucharlas**. Si suenan mal, cambia la línea en `frases.txt` y rehaz solo esa:
  `printf 'Complementa al Secop, no lo reemplaza.\n' > /tmp/f16.txt && FRASES=/tmp/f16.txt DESDE=16 scripts/generar-voz.sh`
  Después: `python3 video/construir.py --variante con-voz && scripts/render-video.sh con-voz && scripts/mezclar-voz.sh`.
