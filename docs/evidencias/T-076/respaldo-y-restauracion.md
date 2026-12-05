# T-076 — Evidencia de despliegue en `astro-prod`, Dokploy y prueba de restauración real (criterios 7–10)

Fecha: 2026-12-04. Ejecutado con autorización explícita del usuario. Sin secretos ni datos personales; nunca se ejecutó `SELECT *` sobre `configuracion_hacienda` ni `configuracion_email`.

## 1. Instalación en `astro-prod` y respaldo manual inicial (criterio 7)

- **Binarios instalados en `astro-prod` (`aarch64`, Ubuntu 20.04.6 LTS):**
  - `/usr/local/bin/age` `v1.2.1`
  - `/usr/local/bin/rclone` `v1.76.0`
- **Archivos instalados y permisos verificados:**
  - `600 root:root /etc/erp-backup/s3.env` (poblado en el servidor con destino `pve2_garage`, `S3_SIGN_ACCEPT_ENCODING=false` por Cloudflare + Garage S3, sin exponer credenciales en logs)
  - `644 root:root /etc/erp-backup/age-backup.pub` (solo clave pública `age1…`; la clave privada se generó y permanece únicamente en el equipo local del usuario con permisos `600`, fuera del servidor y del repositorio)
  - `644 root:root /opt/erp-backup/_s3_common.sh`
  - `755 root:root /opt/erp-backup/backup-s3.sh`
  - `755 root:root /opt/erp-backup/restore-s3.sh`
  - `644 root:root /etc/systemd/system/erp-mysql-backup.service`
  - `644 root:root /etc/systemd/system/erp-mysql-backup.timer`
- **Respaldo manual inmediato:**
  - Objeto subido a `pve2_garage`: `erp-backups/erp/mysql/facturas_monrachem_20261204T193627Z.sql.gz.age`
  - Tamaño verificado remotamente: `110927` bytes
  - SHA-256: `41ef18339b04dd3c8fca179807189c5e57d97fad6a8e9a63e0fb62e3ff47ca6c`
  - Archivo `/var/lib/erp-backup/last-mysql-backup.status`: `STATUS=OK`, `LAST_SUCCESS_UTC=2026-12-04T19:36:29Z`.

## 2. Ejecución del servicio y timer `systemd` (criterio 10)

- Timer habilitado: `erp-mysql-backup.timer` (`NEXT: Sat 2026-12-05 03:46:34 UTC`, fuera de la ventana `03:00–03:20 UTC` de Dokploy).
- Ejecución forzada con `sudo systemctl start erp-mysql-backup.service`:
  - `erp-mysql-backup.service: Succeeded` (2 s en `journalctl -u erp-mysql-backup.service`).
  - Nuevo objeto en `pve2_garage`: `erp-backups/erp/mysql/facturas_monrachem_20261204T193906Z.sql.gz.age` (`110926` bytes, SHA-256 `47f1fe1958b298f332c63eba7ceede33ebb57d292c4b9ba479d6b5c7705c1354`).
  - Archivo de estado actualizado: `LAST_SUCCESS_UTC=2026-12-04T19:39:08Z`, `BACKUP_STAMP_UTC=20261204T193906Z`.
  - Objetos confirmados en `erp/mysql/`:
    - `110927 facturas_monrachem_20261204T193627Z.sql.gz.age` (conservado también por regla mensual: 1.º de `2026-12`)
    - `110926 facturas_monrachem_20261204T193906Z.sql.gz.age` (más reciente del día).

## 3. Prueba de restauración real en contenedor aislado (criterio 9)

Protocolo de `CLAUDE.md` e informe P-156 §3.2:

- **Obtención y descifrado del objeto del punto 7:**
  - Descargado cifrado desde `pve2_garage` vía `astro-prod` (la clave privada nunca salió del equipo local); SHA-256 verificado idéntico (`41ef18339b04dd3c8fca179807189c5e57d97fad6a8e9a63e0fb62e3ff47ca6c`).
  - Restaurado con `database/scripts/restore-s3.sh --local-file … --age-identity … --mysql-container t076-restore-mysql --database facturas_monrachem`.
  - Resultado del script: descifrado `age` OK, `gzip -t` OK, restauración completada (`tablas=90, procedimientos=33, triggers=2`).
- **Entorno aislado de verificación:**
  - Contenedor `t076-restore-mysql` (`mysql:8.0.32`, `--tmpfs /var/lib/mysql`, `--default-time-zone=-06:00`, puerto `127.0.0.1:13076`, usuario de aplicación sin `SUPER`).
  - Copia limpia `git archive` de la rama de la tarea sin `.env`; JAR `whats_orders_manager-1.3.0.jar` compilado con `./mvnw -o package -DskipTests`.
  - App arrancada con `env -i`, `TZ=America/Costa_Rica`, `APP_SCHEDULING_ENABLED=false`, `TIPO_CAMBIO_SYNC_ENABLED=false`, `-Djdk.net.hosts.file` solo `localhost` y `HACIENDA_CRYPTO_KEY` aleatoria.
- **Verificaciones:**
  1. `Flyway DbValidate`: `Successfully validated 73 migrations (00:00.017s)`; `Current version of schema facturas_monrachem: 72`; `Schema is up to date`.
  2. Arranque de la app: `Started WhatsOrdersManagerApplication in 12.692 seconds` (advertencia esperada de `IdentidadFiscalStartupCheck` por clave aleatoria).
  3. Inicio de sesión con usuario sintético creado solo en el contenedor aislado: `HTTP 200` → `/dashboard`.
  4. `GET /productos/records`: `HTTP 200`, `177` productos devueltos (procedimiento `ObtenerProductos` operativo).
  5. Creación de factura con líneas:
     - `POST /facturas/guardar`: `HTTP 200`, `idFactura=18`, `numeroFactura=FA-00041`, `regimenEmisor=GENERAL`.
     - `PUT /lineas-factura/actualizar` (1 línea × ₡1 130,00 al 13 %): `HTTP 200`, `{"idFactura":18,"moneda":"CRC","subtotal":1000.00,"igv":130.00,"total":1130.00,"lineas":1}`.
- **Limpieza:** Proceso Java detenido, contenedores desechables (`t076-restore-mysql`, `t076-restore-age`) eliminados con `docker rm -f` y archivos temporales borrados; estado de Docker y del repositorio verificado limpio.

## 4. Respaldo de `certificados_data` en Dokploy (criterio 8)

- **Configuración verificada en Dokploy (`volume_backup`):**
  - `name`: `erp-certificados`
  - `volumeName`: `erpspringmanagementprod-app-kt7fqn_certificados_data`
  - `destination`: `pve2_garage` (`erp-backups`)
  - `prefix`: `erp/certificados`
  - `cronExpression`: `30 3 * * *`
  - `keepLatestCount`: `14` (misma retención que `erp-sellos`)
  - `enabled`: `true`, `turnOff`: `false`
- **Ejecución manual verificada:**
  - Deployment `rvhhaFvd4iz9LSZCvQl7y` (`2026-12-04T20:18:06.923Z`): `status = done` (`Volume backup done`, `Upload to S3 done`, `Local backup file cleaned up`).
  - Objeto confirmado en `pve2_garage`: `erp-backups/erpspringmanagementprod-app-kt7fqn_app/erp/certificados/erpspringmanagementprod-app-kt7fqn_certificados_data-2026-12-04T20-18-06-927Z.tar` (`20480` bytes, contiene los 2 archivos `.p12` del volumen).
