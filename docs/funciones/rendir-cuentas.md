# Rendir cuentas

<p class="kupo-eyebrow">Que cualquiera pueda revisar</p>

Rendir cuentas es poder responder dónde está la plata, dónde falta ayuda y si alguien cambió un registro.

## Mapa

Ruta [`/geo`](https://kupo.lumak.co/demo?rd=/geo).

[![Geovisor con los contratos por municipio y las capas de ayuda](../assets/capturas/demo-geo.png)](../assets/capturas/demo-geo.png)

Un geovisor con los contratos por municipio. Cada círculo crece con el valor, y el borde punteado marca alertas abiertas. Hay dos capas: **Plataforma**, con los contratos de KUPO, y **SECOP**, con los contratos reales del sismo. Otras vistas:

- **Quién hace qué dónde (3W).** Qué actor entrega qué ayuda en qué municipio ([3W](../tres-w.md)).
- **Ayuda por zona.** Zonas sin ayuda, con ayuda de menos, equilibradas, con ayuda de más o sin dato de afectados.
- **Solo con alerta**, para filtrar.
- **Tablas**, la misma información en una lista.

## Auditoría

Ruta [`/cadena`](https://kupo.lumak.co/demo?rd=/cadena).

[![Auditoría: la cadena verificada y la lista de movimientos](../assets/capturas/demo-cadena.png)](../assets/capturas/demo-cadena.png)

Cada movimiento queda sellado con el hash del anterior, incluso los bloqueados. La pantalla dice si la cadena está verificada y cuántos bloques tiene. Si alguien cambia un registro viejo, se ve en qué bloque se rompe.

El **Testigo externo** agrega un sello de tiempo de una autoridad pública (RFC 3161) sobre la cabeza de la cadena. Coordinador y supervisor lo piden con **Sellar ahora**, y también se sella solo cada hora si hubo cambios. El sello prueba que en esa fecha la cadena terminaba así; no prueba que los datos sean ciertos. Detalle en [Blindaje](../blindaje.md#4-sello-de-tiempo-externo-de-la-cadena-rfc-3161).

!!! warning "Es una cadena de hashes en nuestra base"
    No es una red distribuida. Quien tenga la base podría reescribirla entera: para eso está el sello externo, que acota esa ventana a una hora. Las entregas a hogares y las cantidades de las familias quedan por fuera de la huella general.
