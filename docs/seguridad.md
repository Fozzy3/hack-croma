# Seguridad

<p class="kupo-eyebrow">Quién puede qué, qué se protege y qué no</p>

Esta página junta lo que protege a KUPO y a las personas cuyos datos toca. La política de reporte de vulnerabilidades está en [SECURITY.md](https://github.com/Fozzy3/hack-croma/blob/main/SECURITY.md). El marco legal está en [Marco legal](legal.md).

## Quién puede hacer qué

Hay cuatro cargos: coordinador, ordenador, supervisor y tesorero. Viajan en el encabezado `X-Rol`, y los permisos por ruta están en `RolesConfig`. La tabla completa está en [Endpoints](api.md#permisos).

| | Demo | Datos reales |
| --- | --- | --- |
| Cargo | Se elige en la página. **No autentica** | `X-Rol` debe ser el cargo de ese correo en `CARGOS_REALES` |
| Quien no está en la lista | – | Solo lee |
| Operaciones que inventan datos | Sí | 409 `solo_en_demo` |

- `CARGOS_REALES` va como `correo:cargo`, separado por comas, con un solo cargo por correo. Si una entrada está mal escrita, la API no arranca.
- El correo llega en `Remote-User`, que pone Caddy después del inicio de sesión con Google. **La API confía en ese encabezado: no se debe exponer sin el proxy delante.** Caddy borra `Remote-User` y los `X-Auth-Request-*` que mande el navegador, y la API no publica puertos.
- En la cadena queda como `persona:<huella>`, nunca el correo.
- **Ciudadanía no es un cargo.** Sus rutas (`/ciudadania/**`) no piden `X-Rol`: no hay cargo de la entidad que sirva ahí. Con datos reales manda el correo de la sesión, del que se guarda un HMAC. En la demo, la persona lleva una clave al azar en `X-Ciudadano`, y en la base queda su SHA-256. El caso de otra persona responde 404 ([Ciudadanía](ciudadania.md#quién-ve-qué)).
- Quien contrata no confirma el recibido (F4) ni paga: son otros cargos. F4 compara cargos declarados, no personas. En la demo, quien pidió el gasto podría firmar el recibido diciéndose supervisor, y ahí lo frena la llamada. Con datos reales cada correo tiene un solo cargo.

## Capas de protección

| Capa | Qué hay |
| --- | --- |
| Transporte | TLS 1.3 con intercambio de llaves poscuántico híbrido (ML-KEM-768 con X25519), y X25519 solo como respaldo. Lo configura Caddy |
| Cabeceras | HSTS, `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy` y una CSP estricta en la web |
| Identidad | Login con Google por oauth2-proxy. Sin sesión, la API responde 401 con `codigo: sin_sesion` |
| Límites | Cuerpo de hasta 1 MB, 120 escrituras por minuto por IP y 20 por minuto en `/ai`. Detalle en [Operación de la API](api-operacion.md#límites) |
| Token opcional | Con `API_TOKEN`, `/ai` y las escrituras piden `X-Api-Token` |
| Repetición | `Idempotency-Key`: reintentar un POST no duplica un contrato |
| Contenedores | La API corre con `cap_drop: ALL`, `no-new-privileges` y 1 GB de memoria |
| Auditoría | Cada movimiento queda en una cadena de hashes, con sello de tiempo externo. Un registro viejo editado se ve en qué bloque ([Blindaje](blindaje.md)) |
| Cadena de suministro | Las imágenes se firman con cosign y llevan SBOM. El despliegue entra a GCP con Workload Identity, sin guardar llaves de GCP en GitHub |
| CI | Gitleaks contra secretos, actionlint y zizmor sobre los workflows, y Trivy sobre dependencias e imagen, cada cambio y cada lunes |

## Datos personales

KUPO se diseñó para no guardar datos personales en claro.

| Dato | Cómo se trata |
| --- | --- |
| Cédula de un hogar en una entrega | Se convierte en el navegador en un HMAC-SHA256 con una sal compartida y nunca llega a la API ([detalle](beneficiarios.md)) |
| Teléfono, correo y chat | Solo su HMAC |
| Cuenta de ciudadanía | HMAC del correo con datos reales, o SHA-256 de una clave al azar en la demo. Los casos no llevan nombre, documento, teléfono ni correo: esos se llenan a mano en el papel. La persona puede borrar todo con `DELETE /ciudadania/yo` |
| Reportes y respuestas de vecinos | Quien responde queda como un HMAC. Un conteo de 1 a 4 personas sale como «<5» (k-anonimato) |
| Fotos de una entrega | Se vuelven a codificar sin EXIF ni ubicación. Solo las ve el supervisor |
| Lo que va a la IA | Un filtro determinista tapa correos, cédulas y teléfonos antes de cada llamada a DeepInfra ([Blindaje](blindaje.md#2-datos-personales-tapados-antes-de-la-ia)). El audio que va a transcribirse no pasa por ese filtro |
| Bodega de datos abiertos | Solo empresas. Las personas naturales salen como «Persona natural», sin documento |
| Sello externo | La autoridad de sellado de tiempo (DigiCert por defecto, fuera de Colombia) solo recibe un SHA-256, nunca datos |

La política completa y el responsable están en [kupo.lumak.co/privacidad](https://kupo.lumak.co/privacidad). El responsable es el equipo KUPO; el correo de contacto está en esa página. También hay páginas de términos, cookies, accesibilidad y seguridad, enlazadas desde el pie de la aplicación.

## Qué no cubre

- **El cargo de la demo no autentica.** Está a propósito: es una demo.
- **La cédula es seudonimizada, no anonimizada.** Quien tenga la sal recorre las cédulas posibles en minutos. Si la sal se filtra, los seudónimos quedan expuestos.
- **La sal de las llamadas.** `LLAMADAS_SAL_TELEFONO` trae un valor por defecto público para desarrollo. El despliegue con Docker Compose no arranca si falta en el `.env`, pero quien corra la API por su cuenta debe fijarla. Si se cambia después, la misma persona da otra huella.
- **La cadena no es distribuida.** Quien controle la base puede rehacerla entera. El sello externo acota esa ventana a una hora.
- **Datos personales pendientes.** Faltan cosas que pide la ley, como guardar la prueba de cada autorización y un plazo de borrado automático para el asistente ([lista](legal.md#datos-personales)).
- **El agente atacante encontró huecos.** 97 de 500 intentos pasaron. Están en [Agente atacante](red-team.md).

## Reportar una vulnerabilidad

No abras un issue público. Usa el reporte privado de GitHub: pestaña **Security** del repositorio, **Report a vulnerability**. Si encuentras un secreto expuesto, repórtalo por la misma vía. El acuse de recibo es en unos 5 días hábiles. Los tiempos son un objetivo, no una garantía.
