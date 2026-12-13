# Política de seguridad

## Versiones con soporte

| Versión | Soporte |
| --- | --- |
| 0.1.x | Sí |
| < 0.1 | No |

Los arreglos de seguridad salen en una versión de parche de la última línea. La instancia pública, https://kupo.lumak.co, se despliega desde los releases del repositorio con GitHub Actions.

## Cómo reportar una vulnerabilidad

No abras un issue público. Usa el reporte privado de GitHub:

1. Entra a la pestaña **Security** del repositorio.
2. Pulsa **Report a vulnerability**.
3. Describe el fallo, la versión o el commit, los pasos para reproducirlo y el impacto que esperas.

El reporte solo lo ven quien lo envía y quienes mantienen el repositorio. Si el arreglo lo amerita, se publica un aviso de seguridad con crédito para quien reportó, salvo que prefiera no aparecer.

Si encuentras un secreto expuesto (token, clave o contraseña), repórtalo por la misma vía aunque parezca inválido.

## Qué esperar

Es un proyecto de un equipo pequeño, así que los tiempos son un objetivo, no una garantía:

- Acuse de recibo en unos 5 días hábiles.
- Una primera evaluación (si se confirma y qué tan grave es) en unas 2 semanas.
- Los fallos confirmados se corrigen en una versión de parche; los graves van primero.

## Alcance

Entran la API (`apps/api`), la web (`apps/web`), la landing (`apps/design-system`), el bot (`apps/telegram`), la extensión (`apps/extension`), las imágenes publicadas en GHCR y la configuración de despliegue (`despliegue/`, `docker/`, `.github/workflows/`). Los servicios de terceros (Google, DeepInfra, ElevenLabs, Croma, Telegram, GitHub, GCP) se reportan a cada proveedor.

Las pruebas contra la instancia pública deben ser moderadas: nada de carga sostenida, ni acceso a datos más allá de lo necesario para demostrar el fallo. Con Google, los datos reales son de solo lectura; para probar escrituras usa la demo.

## Cómo está protegida

- **Transporte:** TLS 1.3 con intercambio de llaves poscuántico híbrido (ML-KEM-768 con X25519, `x25519mlkem768`), y X25519 solo como respaldo para clientes que aún no lo soportan. Lo configura Caddy, tanto el contenedor `web` como el proxy de borde. HSTS, `nosniff`, `X-Frame-Options: DENY`, una CSP estricta en el front y otra que no permite nada en la API, `Permissions-Policy` y políticas de origen cruzado.
- **Identidad:** inicio de sesión con Google por oauth2-proxy. Caddy borra los encabezados de identidad que mande el navegador y la API no publica puertos. Con Google, los datos reales son de solo lectura salvo para los correos autorizados.
- **Despliegue sin secretos en GitHub:** Actions entra a GCP con Workload Identity, con una cuenta de servicio que solo abre el túnel IAP hacia la VM y lee la llave de despliegue en Secret Manager. Las imágenes se firman con cosign y llevan SBOM.
- **Datos:** la bodega en la nube solo guarda empresas (Ley 1581 de 2012). La auditoría es una cadena de bloques con hash; si alguien edita un registro viejo, se ve en qué bloque.

El análisis de amenazas y las pruebas de ataque están en [Blindaje](docs/blindaje.md), [Red team](docs/red-team.md) y [Seguridad web](docs/seguridad-web.md) (XSS, cabeceras, SQL y WAF).
