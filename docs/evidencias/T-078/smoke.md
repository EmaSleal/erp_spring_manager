# T-078 — Smoke test sobre restauración de producción (criterio 8)

Resultado: **todos los pasos pasaron**; cero regresiones en los endpoints existentes y los 2 endpoints antes rotos por `@Procedure` (`/clave/{claveNumerica}` y `/factura/{facturaId}`) pasan de `HTTP 500` a `HTTP 200` (`404` en clave inexistente y `200 []` en factura sin comprobantes). Ejecutado según `CLAUDE.md` («Protocolo de verificación (smoke tests)») y `docs/despliegue/RESPALDO_Y_RESTAURACION.md §4`.

## Entorno y aislamiento

- **Código:** dos copias limpias exportadas con `git archive` (sin `.env` ni `.env.local`) en un directorio temporal desechable:
  - Línea base: `git archive prod`, compilado con `./mvnw -o package -DskipTests`.
  - Rama verificada: `git archive t-078-comprobantes-electronicos-sin-procedimie`, compilado con `./mvnw -o verify` (paquete JAR resultante).
- **Base de datos restaurada:** contenedor desechable `t078-smoke-mysql` (`mysql:8.0.32`, `--tmpfs /var/lib/mysql:rw`, `--default-time-zone=-06:00`, `--authentication-policy=mysql_native_password`, expuesto solo en `127.0.0.1`).
- **Respaldo de producción:** descargado en formato cifrado (`.sql.gz.age`, respaldo más reciente en `pve2_garage`, timestamp `20261204T193906Z`), descifrado localmente y restaurado mediante `database/scripts/restore-s3.sh --local-file ... --mysql-container t078-smoke-mysql --database facturas_monrachem`, eliminando el archivo cifrado temporal inmediatamente después.
  - Metadatos tras la restauración: `tablas=90`, `procedimientos=33`, `triggers=2` (los procedimientos siguen presentes en BD; su eliminación corresponde a la tarea 2b).
  - Esquema en el volcado: Flyway en `V72`.
  - Agregados sanitizados de `comprobante_electronico`: 17 registros (1 empresa activa, 14 facturas distintas con comprobante, 15 `FACTURA_ELECTRONICA` y 2 `NOTA_CREDITO` con `factura_id IS NULL`; 13 `ACEPTADO` y 4 `RECHAZADO`; 1 factura con 2 comprobantes históricos/vigente; rango de fechas de emisión `2026-11-13` a `2026-11-30`).
  - No se ejecutó `SELECT *` sobre `configuracion_hacienda` ni `configuracion_email`.
- **Ejecución aislada de ambos JARs:** `env -i`, `TZ=America/Costa_Rica`, `APP_SCHEDULING_ENABLED=false`, `TIPO_CAMBIO_SYNC_ENABLED=false`, `-Djdk.net.hosts.file` resolviendo únicamente `localhost`, `HACIENDA_CRYPTO_KEY` aleatoria de 32 bytes y directorios de trabajo temporales desechables. Autenticación con un usuario administrador sintético creado únicamente dentro de `t078-smoke-mysql`.

## Arranque y Flyway

1. **JAR de `prod`:** aplicó `V73` (`numeracion interna facturas`) de forma limpia y arrancó en 11.8 s (`Started WhatsOrdersManagerApplication`).
2. **JAR de `t-078` (contra la misma instancia ya en `V73`):** `Flyway DbValidate` validó las 74 migraciones (`Successfully validated 74 migrations`, 0 migraciones nuevas) y arrancó en 11.6 s.

## Comparación `prod` JAR vs `t-078` JAR

### 1. Pantalla y endpoints existentes (sin cambio de contrato)

Base API: `/api/facturas/electronica/comprobantes`

| Prueba / Endpoint | `prod` HTTP | `t-078` HTTP | `X-Total-Count` (`prod` / `t-078`) | Comparación de respuesta |
|---|---:|---:|---|---|
| `GET /facturas/comprobantes` (pantalla HTML) | 200 | 200 | — / — | Idéntica (1 845 líneas, 87 718 bytes; solo varía el token CSRF por sesión) |
| `GET /empresa/{id}?page=0&size=20` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (17 ítems incl. 2 NC, 15 861 bytes) |
| `GET /empresa/{id}?page=0&size=5` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (5 ítems, 4 201 bytes) |
| `GET /empresa/{id}?page=1&size=5` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (5 ítems, 5 079 bytes) |
| `GET /empresa/{id}?page=0&size=10000` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (17 ítems, 15 861 bytes) |
| `GET /empresa/{id}?page=0&size=20&vigente=true` | 200 | 200 | `16` / `16` | **Byte a byte idéntica** (16 ítems incl. 2 NC, 15 025 bytes) |
| `GET /empresa/{id}/estado/ACEPTADO?page=0&size=100` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (13 ítems, 12 148 bytes) |
| `GET /empresa/{id}/estado/RECHAZADO?page=0&size=100` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (4 ítems, 3 714 bytes) |
| `GET /empresa/{id}/estado/GENERADO?page=0&size=100` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (0 ítems, `[]`) |
| `GET /empresa/{id}/estado/ACEPTADO?page=0&size=100&vigente=true` | 200 | 200 | `13` / `13` | **Byte a byte idéntica** (13 ítems, 12 148 bytes) |
| `GET /empresa/{id}/fechas?fechaInicio=2026-11-01&fechaFin=2026-12-31&page=0&size=100` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (17 ítems, 15 861 bytes) |
| `GET /empresa/{id}/fechas?fechaInicio=2026-11-13&fechaFin=2026-11-20&page=0&size=100` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (12 ítems, 11 661 bytes) |
| `GET /empresa/{id}/estadisticas` | 200 | 200 | ausente / ausente | **JSON canónico idéntico** (`aceptados: 13`, `rechazados: 4`, resto `0`; 111 bytes; solo cambia el orden de claves de `Map.of` entre arranques JVM) |
| `GET /empresa/{id}/pendientes` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (1 ítem, 293 bytes) |
| `GET /estadisticas/tendencia?dias=30` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (768 bytes) |
| `GET /exportar/excel?fechaInicio=2026-11-01&fechaFin=2026-12-31` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (`Comprobantes encontrados: 17`) |
| `GET /exportar/excel?estado=ACEPTADO` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (`Comprobantes encontrados: 13`) |
| `GET /exportar/pdf?fechaInicio=2026-11-01&fechaFin=2026-12-31` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (`Comprobantes encontrados: 17`) |
| `GET /exportar/pdf?estado=ACEPTADO` | 200 | 200 | ausente / ausente | **Byte a byte idéntica** (`Comprobantes encontrados: 13`) |

### 2. Endpoints antes rotos por `@Procedure` (criterio 4)

| Endpoint y caso | `prod` HTTP | `t-078` HTTP | Verificación sanitizada en `t-078` |
|---|---:|---:|---|
| `GET /clave/{claveFacturaExistente}` | 500 | **200** | DTO completo de `FACTURA_ELECTRONICA` con `empresaId`, `empresaNombre` resuelto desde `configuracion_empresa`, `facturaId` y `facturaNumero` presentes |
| `GET /clave/{claveNotaCreditoExistente}` (`factura_id IS NULL`) | 500 | **200** | DTO completo de `NOTA_CREDITO` con `empresaNombre` presente y `facturaId: null` |
| `GET /clave/{claveInexistente}` | 500 | **404** | Cuerpo vacío |
| `GET /factura/{facturaConDosComprobantes}` | 500 | **200** | Lista JSON de 2 elementos ordenada estrictamente por `fechaEmision DESC, id DESC` (`vigente=true` más reciente primero, histórico `vigente=false` después), ambos con `empresaNombre` y `facturaNumero` |
| `GET /factura/{facturaConUnComprobante}` | 500 | **200** | Lista JSON de 1 elemento con `empresaNombre` y `facturaNumero` |
| `GET /factura/999999` (inexistente) | 500 | **200** | Lista JSON vacía `[]` |

## Limpieza y estado de Docker antes/después

- Contenedor eliminado por su nombre exacto: `docker rm -f t078-smoke-mysql`.
- Directorio temporal (copias `git archive`, JARs, respaldo cifrado, logs y salidas HTTP) eliminado por completo.
- Contenedores Docker antes y después idénticos (9): `unifi-network-application`, `unifi-db`, `redis`, `rabbitmq`, `mongo-express`, `mongodb`, `omarchy-windows`, `pgadmin`, `postgres`.
- Volúmenes Docker antes y después idénticos (8): sin volúmenes nuevos ni huérfanos.
