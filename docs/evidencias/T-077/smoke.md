# T-077 — Smoke test (criterio 9)

Resultado: **todos los pasos pasaron**; sin errores de implementación. Ejecutado según `CLAUDE.md` («Protocolo de verificación (smoke tests)»).

## Entorno
- Código: copia `git archive` del árbol con los cambios de T-077 (sin `.env` ni `.env.local`), compilada con `./mvnw -o -q -DskipTests package`. Línea base de esquema V72: copia `git archive prod`.
- Base de datos: contenedor `t077-smoke-mysql` (`mysql:8.0.32`) con `--tmpfs /var/lib/mysql:rw` y `--default-time-zone=America/Costa_Rica` (`@@global.time_zone = America/Costa_Rica`), eliminado al terminar por su nombre exacto.
- App: `env -i`, `TZ=America/Costa_Rica`, `APP_SCHEDULING_ENABLED=false`, `TIPO_CAMBIO_SYNC_ENABLED=false`, `-Djdk.net.hosts.file` con solo `localhost`, `HACIENDA_CRYPTO_KEY` aleatoria de 32 bytes y directorios de trabajo en un directorio temporal desechable eliminado al concluir.
- Semilla V72 equivalente a producción: el jar de `prod` con Flyway apagado y `ddl-auto=create` generó el esquema V72 (con `factura.numero_factura VARCHAR(50) DEFAULT NULL`, índice único autogenerado `UKq4rschxwntd1d2yt1heie7l5j` y usuario administrador de bootstrap). Se sembraron `configuracion_facturacion` (`serie_factura='FA'`, `formato_numero='{serie}-{numero}'`, `numero_inicial=1`, `numero_actual=41`, `activo=1`), régimen `GENERAL` desde `2000-01-01`, un cliente de prueba y 9 facturas existentes: `FA01-00033` y `FA-00033..FA-00040`.

## Migración V73 en el arranque

El jar de la rama arrancó con `SPRING_FLYWAY_ENABLED=true`, `SPRING_FLYWAY_BASELINE_ON_MIGRATE=true`, `SPRING_FLYWAY_BASELINE_VERSION=72` y `SPRING_JPA_HIBERNATE_DDL_AUTO=validate`.

Logs clave:
```
V73: columna factura.numero_factura marcada NOT NULL (varchar(50))
V73: restricción única uk_factura_numero_factura creada sobre factura.numero_factura
V73: índice único previo UKq4rschxwntd1d2yt1heie7l5j retirado tras asegurar uk_factura_numero_factura
V73: secuencia (FAC, 0) sembrada con ultimo=40 (numero_actual=41, maxEmitido=40, serie='FA', formato='{serie}-{numero}', otroFormatoIgnorados=1, muestra=[FA01-00033])
Successfully applied 1 migration to schema `t077smoke`, now at version v73 (execution time 00:00.068s)
```

Verificación en base de datos inmediatamente tras V73 (y con `ddl-auto=validate` en verde):
- `flyway_schema_history`: versiones `72` (`BASELINE`, `success=1`) y `73` (`numeracion interna facturas`, `JDBC`, `success=1`).
- `secuencias_documento`: `tipo='FAC'`, `anio=0`, `ultimo=40`.
- `information_schema.columns`: `factura.numero_factura` → `varchar(50)`, `IS_NULLABLE=NO`.
- `information_schema.statistics`: único índice sobre `factura.numero_factura` = `uk_factura_numero_factura` (`non_unique=0`); `UKq4rschxwntd1d2yt1heie7l5j` retirado.
- La factura `FA01-00033` quedó intacta (ignorada en el cálculo del máximo sin renumerarla).

## Pruebas funcionales y de concurrencia (API HTTP autenticada)

1. **Estado inicial de configuración y vista previa:**
   - `GET /api/configuracion/facturacion` → `200`, `data.numeroActual = 41`.
   - `GET /api/configuracion/facturacion/preview-numero` → `200`, `preview = "FA-00041"`.
2. **Dos facturas secuenciales (`POST /facturas/guardar` sin `numeroFactura`):**
   - Primera → `200`, `idFactura=10`, `numeroFactura="FA-00041"`, `regimenEmisor="GENERAL"`.
   - Segunda → `200`, `idFactura=11`, `numeroFactura="FA-00042"`, `regimenEmisor="GENERAL"`.
3. **Dos facturas concurrentes (dos peticiones `POST /facturas/guardar` sincronizadas con barrera):**
   - Hilo 1 → `200`, `idFactura=12`, `numeroFactura="FA-00043"`, `regimenEmisor="GENERAL"`.
   - Hilo 2 → `200`, `idFactura=13`, `numeroFactura="FA-00044"`, `regimenEmisor="GENERAL"`.
   - Números distintos y consecutivos, sin duplicados ni huecos.
4. **Configuración reflejando el próximo número real:**
   - `GET /api/configuracion/facturacion` → `200`, `data.numeroActual = 45`.
   - `GET /api/configuracion/facturacion/preview-numero` → `200`, `preview = "FA-00045"`.
5. **Rechazo de retroceso desde la configuración (`PUT /api/configuracion/facturacion`):**
   - Intento con `numeroActual = 44` → **`409 CONFLICT`**:
     `{"message":"No se puede retroceder el número actual a 44: ya se emitieron facturas hasta el consecutivo 44 (el próximo debe ser al menos 45)","success":false}`
   - Intento cambiando `numeroInicial = 10` (≤ 44) → **`409 CONFLICT`**:
     `{"message":"No se puede fijar el número inicial en 10: ya se emitieron facturas hasta el consecutivo 44 (debe ser mayor a 44)","success":false}`
   - `GET /api/configuracion/facturacion/preview-numero` posterior → `200`, `preview = "FA-00045"`.
6. **Estado final en base de datos:**
   - `secuencias_documento`: `('FAC', 0, 44)`.
   - `factura`: 13 filas (`FA01-00033`, `FA-00033..FA-00044`), todas únicas y sin huecos.

## Docker antes y después
Antes y después idénticos (`docker ps -a --format '{{.Names}}'`): `unifi-network-application`, `unifi-db`, `redis`, `rabbitmq`, `mongo-express`, `mongodb`, `omarchy-windows`, `pgadmin`, `postgres`; 8 volúmenes. `t077-smoke-mysql` eliminado por su nombre exacto; aplicación detenida; directorios temporales propios eliminados.
