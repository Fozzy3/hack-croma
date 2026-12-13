# Data warehouse de datos abiertos

El back lo lee directo, en solo lectura, con el módulo `analisis` (`ANALISIS_DB_URL`, `ANALISIS_DB_USER` y `ANALISIS_DB_PASSWORD` en el `.env`). En local basta un `.env` en la raíz con esas tres líneas: no copies todo `env.example`, que trae valores de producción. Es otra base: el cupo y los pagos siguen en el Postgres de la app.

Es un Postgres 19 en ClickHouse Cloud. Los datos salen de datos.gov.co, descargados completos el 12 de diciembre de 2026, y cada tabla dice su fecha de corte en `core.corte`.

## Qué hay y qué no

- **Solo empresas** ([legal.md](legal.md), Ley 1581). Un NIT de empresa son 9 dígitos que empiezan por 8 o 9, sin dígito de verificación.
- Los contratos con personas naturales están, pero con `proveedor = 'Persona natural'` y `doc_proveedor` vacío.
- No hay cédulas, cuentas bancarias, teléfonos, correos, representantes legales ni supervisores.
- La copia completa (`raw`) se queda en Parquet, en el equipo que hizo la carga. No sube a la nube.

## core: tablas limpias

| Tabla | Una fila es | Fuente |
|---|---|---|
| `fact_contrato` | Un contrato de SECOP I o II (`id_contrato` = `CO1.PCCNTR.…` o `S1-<id_adjudicacion>`), con `notice_uid` para la extensión | `jbjy-vk9h`, `f789-7hwg`, `qddk-cgux` |
| `fact_proceso` | Un proceso de SECOP II, con número de oferentes | `p6dx-8zbt` |
| `fact_factura` | Una factura de SECOP II | `ibyt-yi2f` |
| `fact_pago` | Una línea del plan de pagos, con **CUFE** | `uymx-8p3j` |
| `fact_fuente` | Contrato × fuente del dinero: PGN, SGP, regalías, propios, crédito, otros (privados y cooperación) | `jbjy-vk9h`, `3xwx-53wt` |
| `fact_adicion` | Una adición o modificación | `7fix-nd37`, `cb9c-h8sn` |
| `fact_rubro` | Contrato × rubro presupuestal | `cwhv-7fnp` |
| `fact_tvec` | Ítem comprado en la Tienda Virtual: precio unitario, cantidad, unidad | `3hdv-smhz` |
| `fact_presupuesto` | SIIF: apropiación, compromiso, obligación y pago por rubro y periodo | `f85n-h38d` |
| `fact_ejecucion_pgn` | Ejecución agregada del Presupuesto General de la Nación | `xjxk-qhsc` |
| `fact_cooperacion` | Aporte de un cooperante, ONG o privado a una intervención (USD) | `2d3i-f9wd` (APC) |
| `fact_emergencia` | Evento atendido por la UNGRD | `2343-nuqp` |
| `fact_fondo_adaptacion` | Proyecto del Fondo Adaptación | `8yvj-6du4` |
| `fact_multa` | Multa o sanción en SECOP I | `4n4q-k399` |
| `dim_proveedor` | Empresa: matrícula RUES más antigua (vacía al 12 de diciembre de 2026), CIIU, dirección, si es ESAL o del régimen especial (DIAN), multas | RUES `c82u-588k`, `qmzu-gj57`, `8tdc-u2ga` |
| `dim_entidad` | Entidad pública | SECOP |
| `corte` | Filas y fecha de corte de cada tabla | — |

## mart: vistas listas para usar

| Vista | Pregunta |
|---|---|
| `v_contratos_sismo` | Contratos del sismo desde el 10-ago-2026, con el filtro de [requerimientos.md §6](requerimientos.md), más los que mencionan el Fondo Milagro |
| `v_fondo_milagro` | Los de arriba que mencionan el Fondo Milagro |
| `precios_referencia` | Mediana, p25 y p75 por ítem y unidad en la Tienda Virtual. El sobreprecio es más de mediana × 1,3 |
| `v_cufe_duplicado` | CUFE que aparece en más de un pago: duplicada exacta |
| `v_direccion_repetida` | Dos o más empresas con la misma dirección |
| `v_proveedor_recien_creado` | Contratos firmados menos de 90 días después de la matrícula |
| `v_factura_duplicada` | Mismo proveedor, número y valor de factura en contratos distintos |
| `v_facturado_mayor_contrato` | Lo facturado supera el valor del contrato |
| `v_sobrecosto_adiciones` | Adiciones de más del 50 % (L4) |
| `v_contratacion_directa_emergencia` | Contratación directa por urgencia manifiesta, por entidad y mes |
| `v_oferente_unico` | Procesos competitivos con una sola oferta |
| `v_concentracion_proveedor` | Índice HHI de proveedores por entidad y año |
| `v_fraccionamiento` | Tres o más contratos de mínima cuantía con el mismo proveedor y la misma entidad en un mes |
| `v_precio_atipico` | Contrato de más de 10 veces la mediana de su código UNSPSC y año |
| `v_ruta_del_dinero` | Cuánto puso cada fuente por año y cuánto se pagó |
| `v_ejecucion_presupuestal` | SIIF: % comprometido y pagado por entidad |
| `v_esal_contratistas` | ONG y ESAL que contratan con el Estado |
| `v_cooperacion_por_actor` | Cooperación oficial frente a privados y ONG |
| `v_ayuda_vs_dano` | Emergencias UNGRD frente a contratos de urgencia por municipio |
| `v_sancionados_activos` | Empresas multadas que siguieron contratando |
| `v_ranking_alertas_proveedor` | Cuántas señales tiene cada empresa |

Las vistas muestran **hechos**, no acusaciones: una señal no afirma que haya fraude.

## API (módulo `analisis`)

| Ruta | Uso |
|---|---|
| `GET /analisis/estado` | Tablas y fecha de corte |
| `GET /analisis/contratos/{id}` | Contrato, proveedor, fuentes, facturas, pagos con CUFE, adiciones, proceso y hechos |
| `GET /analisis/proveedores/{nit}` | Ficha de la empresa, entidades, contratos recientes, multas y misma dirección |
| `GET /analisis/avisos/{codigo}` | Procesos y contratos de un `noticeUID` (extensión) |
| `GET /analisis/buscar?q=` | Por id de contrato o NIT |
| `GET /analisis/sismo?departamento=&limit=&offset=` | Resumen y lista de contratos del sismo |
| `GET /analisis/cufe/{cufe}` | Pagos de SECOP II que ya usaron esa factura |
| `GET /analisis/precios?item=&unidad=` | Precio de referencia y umbral de sobreprecio |
| `GET /precios/ajustado?item=&unidad=&municipio=&precio=` | Banda ajustada por el factor geográfico del municipio (módulo cupo; sin warehouse acepta `base=`) |
| `GET /analisis/contrafactual?corte=AAAA-MM-DD` | Máquina del tiempo: contratos del sismo en SECOP II que los controles de la plataforma habrían retenido para revisión, por causa, con lo ya pagado. Se guarda una hora por fecha de corte. Pantalla `/contrafactual` |
| `GET /analisis/observacion?departamento=&limit=` | Modo observación SECOP: posible fraccionamiento (3 o más contratos de mínima o menor cuantía, misma entidad, proveedor y clase UNSPSC, en un mes, desde el sismo) y concentración (HHI por entidad en el año, de `v_concentracion_proveedor`, y por municipio desde el sismo). No bloquea nada: son señales para revisar. Se guarda una hora por departamento y límite. Pantalla `/observacion` |

Si el warehouse no está configurado o no responde, responde 503. Un id o NIT mal formado da 400, y uno que no está da 404.
