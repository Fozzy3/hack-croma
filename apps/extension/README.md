# Extensión de Chrome sobre SECOP (R11)

Sobre una página de SECOP II muestra, sin salir de ahí, el análisis del contrato que hace Lumak: precio frente a la mediana, proveedor, facturas y señales de colusión, con un semáforo. Es Manifest V3, de solo lectura y sin dependencias ni compilación.

## Cómo funciona

- `content.js` corre en `community.secop.gov.co` (y otros `*.secop.gov.co`). Toma el código del aviso de la URL (`noticeUID=CO1.NTC.…`) o un `CO1.PCCNTR.…`. Solo si la URL no lo trae, lo busca en el texto visible de la página.
- También lee el NIT y el valor que muestra la página, pero no los envía: el valor se compara en pantalla con el de datos abiertos y el NIT llena el buscador cuando no hay código.
- `background.js` (service worker) es el único que llama a la API, así que no hay problemas de CORS ni de contenido mixto. Llama a `GET /analisis/avisos/{codigo}`, `GET /analisis/contratos/{id}` y `GET /analisis/proveedores/{nit}` (o `GET /analisis/buscar?q=`). Si un aviso tiene varios contratos, muestra la lista para elegir.
- El panel se pinta en un shadow DOM cerrado, en la esquina inferior derecha, para que el CSS de SECOP no lo toque. Se usa con teclado y se cierra con Esc.
- No lleva la clave de Croma: esa vive solo en el `.env` del back.

### Semáforo

Son hechos y comparaciones, no un juicio de sospecha (R11):

| Color | Cuándo |
|---|---|
| Rojo, «Revisar con prioridad» | Vale 3 o más veces la mediana de su código UNSPSC, lo facturado supera el contrato, hay un CUFE repetido o el proveedor tiene multas |
| Amarillo, «Revisar» | Entre 1,5 y 3 veces la mediana, más de 5 % sobre el precio base, matrícula de menos de 90 días al firmar, dirección compartida con otras empresas o un solo oferente |
| Verde | Ninguna de las anteriores |

`POST /analisis/colusion` no se usa: compara cotizaciones que SECOP no publica. Desde SECOP las señales de colusión son la dirección compartida y el oferente único.

## Instalar

1. Abrir `chrome://extensions` y activar el **Modo de desarrollador**.
2. **Cargar extensión sin empaquetar** y elegir esta carpeta, `apps/extension`.
3. Entrar a <https://hack.lumak.co> con Google o con **Probar la demo**. La extensión usa esa sesión: sin ella la API responde 401 y el panel dice «inicie sesión».

Por defecto consulta `https://api.hack.lumak.co`. Para usar otra API (por ejemplo `http://localhost:8080` con `make` en local), clic en el ícono de la extensión, cambiar la dirección y **Guardar**. Chrome pide permiso para esa dirección.

## Demo

1. Abrir <https://community.secop.gov.co/Public/Tendering/OpportunityDetail/Index?noticeUID=CO1.NTC.11157244&isFromPublicArea=True&isModal=False>.
2. Aparece la píldora «Lumak: Revisar con prioridad» en rojo. Al abrirla: contrato `CO1.PCCNTR.10163039` de la Secretaría de Bienestar Social de Cali, 401 veces la mediana de su código UNSPSC, 9 % sobre el precio base y un solo oferente.
3. **Abrir el análisis completo en Lumak** lleva a la página.

### Sin acceso a SECOP

```bash
cd apps/extension/demo && python3 -m http.server 8000
```

- <http://localhost:8000/secop.html?noticeUID=CO1.NTC.11157244>: el mismo caso, leído de la URL.
- <http://localhost:8000/secop.html>: sin parámetros, toma `CO1.PCCNTR.10163039` del texto y compara el valor de la página con el de datos abiertos.

## Revisar

```bash
python3 -m json.tool manifest.json > /dev/null && for f in *.js; do node --check "$f"; done
```
