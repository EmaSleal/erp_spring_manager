# Respaldo y restauración en producción (MySQL y volúmenes)

Guía operativa de respaldos de producción en `astro-prod` hacia Garage S3 en `pve2` (`pve2_garage`, bucket `erp-backups`, endpoint `https://s3.astro-solutions.net`). Implementa ADR-093 §0 y la parte operativa de P-038 (T-076).

Este documento **no contiene secretos**: todos los valores entre `<>` se sustituyen en el momento y nunca se guardan en el repositorio, la memoria del proyecto ni en logs.

---

## 1. Inventario de qué se respalda, dónde, cada cuánto y retención

| Recurso | Origen en `astro-prod` | Mecanismo | Destino en `pve2_garage` (`erp-backups`) | Horario (UTC) | Retención | Contenedor detenido |
|---|---|---|---|---|---|---|
| Base de datos `facturas_monrachem` | Contenedor `whats_orders_mysql` | `mysqldump --single-transaction --routines --triggers --events --set-gtid-purged=OFF` → `gzip` → cifrado `age` (clave pública) → `rclone` (`systemd` timer) | `erp/mysql/facturas_monrachem_<YYYYMMDDTHHMMSSZ>.sql.gz.age` | Diario `03:45 UTC` (`+0–120 s`) | 30 días más recientes + el 1.º de cada mes de los últimos 12 meses | No (dump consistente InnoDB) |
| Adjuntos de compras / logo / favicon | Volumen `erpspringmanagementprod-app-kt7fqn_uploads_data` | Dokploy `volume_backup` (`erp-uploads`, `tar` → S3) | `erpspringmanagementprod-app-kt7fqn_app/erp/uploads/` | Diario `03:00 UTC` | 30 copias | No (`turnOff=false`) |
| Comprobantes electrónicos (XML/PDF) | Volumen `erpspringmanagementprod-app-kt7fqn_comprobantes_data` | Dokploy `volume_backup` (`erp-comprobantes`, `tar` → S3) | `erpspringmanagementprod-app-kt7fqn_app/erp/comprobantes/` | Diario `03:10 UTC` | 30 copias | No (`turnOff=false`) |
| Sellos digitales | Volumen `erpspringmanagementprod-app-kt7fqn_sellos_data` | Dokploy `volume_backup` (`erp-sellos`, `tar` → S3) | `erpspringmanagementprod-app-kt7fqn_app/erp/sellos/` | Diario `03:20 UTC` | 14 copias | No (`turnOff=false`) |
| Certificados de Hacienda | Volumen `erpspringmanagementprod-app-kt7fqn_certificados_data` | Dokploy `volume_backup` (`erp-certificados`, `tar` → S3) | `erpspringmanagementprod-app-kt7fqn_app/erp/certificados/` | Diario `03:30 UTC` | 14 copias (igual que `erp-sellos`) | No (`turnOff=false`) |

> **Regla estricta (ADR-093 §0):** **Nunca** respaldar el volumen `erpspringmanagementprod-app-kt7fqn_mysql_data` copiando archivos con `tar` en caliente. Una copia de archivos de InnoDB con MySQL encendido puede quedar corrupta e irrecuperable. La base siempre se respalda de forma lógica con `mysqldump --single-transaction --routines --triggers --events --set-gtid-purged=OFF`.

---

## 2. Custodia de claves (fuera del servidor)

Dos piezas son indispensables para restaurar un respaldo de producción y **nunca** deben vivir junto a los respaldos ni en el repositorio:

| Secreto | Para qué sirve | Dónde debe guardarse | Dónde NO debe estar |
|---|---|---|---|
| **Clave privada `age`** (`AGE-SECRET-KEY-1…`) | Descifrar los archivos `.sql.gz.age` en `erp/mysql/` | Solo **fuera de `astro-prod`**, a cargo del usuario (gestor de contraseñas cifrado + copia offline). En `astro-prod` solo se guarda la **clave pública** (`age1…`). | Nunca en `astro-prod`, nunca en `pve2_garage`, nunca en git ni en la memoria del proyecto. |
| **`HACIENDA_CRYPTO_KEY`** (base64 de 32 bytes) | Descifrar las credenciales de `configuracion_hacienda` y `configuracion_email` (prefijo `enc:v1:`) al arrancar la app sobre una base restaurada | Gestor de contraseñas cifrado + copia offline (aparte de los volcados) y en las variables de entorno de producción en Dokploy. | Nunca en `pve2_garage`, nunca en git ni junto a los archivos de respaldo. |

Si se pierde la clave privada de `age`, los respaldos `.sql.gz.age` en `pve2_garage` no pueden descifrarse. Si se pierde `HACIENDA_CRYPTO_KEY`, la base sí se restaura pero habrá que generar una clave nueva y reingresar las credenciales de Hacienda y SMTP (ver `database/README.md`).

---

## 3. Instalación en `astro-prod`

### 3.1 Generar el par de claves `age` (en equipo local del usuario, fuera del servidor)

```bash
age-keygen -o age-erp-backup.key
chmod 600 age-erp-backup.key
# Extraer solo la clave pública (línea "public key: age1...")
grep '^# public key:' age-erp-backup.key | awk '{print $4}' > age-backup.pub
```

Guardar `age-erp-backup.key` en el gestor de contraseñas y copia offline. **No subir `age-erp-backup.key` a `astro-prod`.**

### 3.2 Instalar dependencias, scripts y timer en `astro-prod`

1. Instalar `age` y `rclone` en el host (`astro-prod`).
2. Copiar los scripts del repositorio y la clave pública:
   ```bash
   sudo install -d -m 755 /opt/erp-backup
   sudo install -d -m 700 /etc/erp-backup
   sudo install -d -m 755 /var/lib/erp-backup
   sudo install -m 644 database/scripts/_s3_common.sh /opt/erp-backup/_s3_common.sh
   sudo install -m 755 database/scripts/backup-s3.sh /opt/erp-backup/backup-s3.sh
   sudo install -m 755 database/scripts/restore-s3.sh /opt/erp-backup/restore-s3.sh
   sudo install -m 644 age-backup.pub /etc/erp-backup/age-backup.pub
   ```
3. Crear `/etc/erp-backup/s3.env` tomando como plantilla `deploy/systemd/s3.env.example` con las credenciales de `pve2_garage` y restringir permisos:
   ```bash
   sudo chmod 600 /etc/erp-backup/s3.env
   sudo chown root:root /etc/erp-backup/s3.env
   ```
   El script rechaza ejecutarse si los permisos del archivo permiten acceso a grupo u otros (solo admite `600` o `400`).
4. Ejecutar un respaldo manual inmediato y comprobar que aparece en `pve2_garage` y actualiza el estado:
   ```bash
   sudo /opt/erp-backup/backup-s3.sh \
     --s3-env-file /etc/erp-backup/s3.env \
     --state-file /var/lib/erp-backup/last-mysql-backup.status
   cat /var/lib/erp-backup/last-mysql-backup.status
   ```
5. Instalar y habilitar el servicio y temporizador `systemd`:
   ```bash
   sudo install -m 644 deploy/systemd/erp-mysql-backup.service /etc/systemd/system/
   sudo install -m 644 deploy/systemd/erp-mysql-backup.timer /etc/systemd/system/
   sudo systemctl daemon-reload
   sudo systemctl enable --now erp-mysql-backup.timer
   systemctl list-timers erp-mysql-backup.timer
   ```
6. En Dokploy, agregar el respaldo de volumen `erp-certificados`:
   - Volumen: `erpspringmanagementprod-app-kt7fqn_certificados_data`
   - Destino: `pve2_garage` (`erp-backups`)
   - Prefijo: `erp/certificados`
   - Cron: `30 3 * * *`
   - Retención (`keepLatestCount`): `14` (igual que `erp-sellos`)
   - `Turn Off Container`: desactivado (`false`).

---

## 4. Restauración paso a paso en un contenedor aislado (protocolo P-156 §3.2)

Este procedimiento sirve tanto para las pruebas mensuales como para verificar un respaldo antes de una recuperación real. **Nunca** se corre contra `whats_orders_mysql` ni desde la raíz del repo con `.env` presente.

1. **Preparar copia limpia del código y compilar el JAR (sin `.env`):**
   ```bash
   WORK="$(mktemp -d)"
   mkdir -p "$WORK/app" "$WORK/rt"/{certificados,sellos,uploads,comprobantes}
   git archive HEAD | tar -x -C "$WORK/app"
   (cd "$WORK/app" && ./mvnw -o package -DskipTests)
   printf '127.0.0.1 localhost\n::1 localhost\n' > "$WORK/rt/hosts-solo-localhost"
   ```

2. **Levantar un contenedor MySQL 8.0.32 desechable en `tmpfs` (zona Costa Rica, solo `127.0.0.1`):**
   ```bash
   docker run -d --name erp-restore-test --tmpfs /var/lib/mysql \
     -p 127.0.0.1:13399:3306 \
     -e MYSQL_ROOT_PASSWORD=restore_root_tmp \
     -e MYSQL_DATABASE=facturas_monrachem \
     -e MYSQL_USER=restore_app \
     -e MYSQL_PASSWORD=restore_app_tmp \
     -e TZ=America/Costa_Rica \
     mysql:8.0.32 --default-time-zone=-06:00 --authentication-policy=mysql_native_password
   ```
   Esperar a que `docker exec erp-restore-test mysqladmin ping -h 127.0.0.1 -u root -prestore_root_tmp --silent` responda.

3. **Descargar, descifrar y restaurar con `restore-s3.sh`** (entregando la clave privada solo en el momento):
   ```bash
   database/scripts/restore-s3.sh \
     --s3-env-file /ruta/segura/s3.env \
     --age-identity /ruta/temporal/age-erp-backup.key \
     --mysql-container erp-restore-test \
     --database facturas_monrachem \
     --latest
   ```
   Si el equipo local no tiene acceso directo a `https://s3.astro-solutions.net` por las reglas de Cloudflare (403), descargar primero el archivo **cifrado** (`.sql.gz.age`) a través de `astro-prod` (la clave privada nunca sale del equipo local) y restaurarlo con `--local-file`:
   ```bash
   ssh astro-prod 'sudo bash -c ". /opt/erp-backup/_s3_common.sh; s3_load_env_file /etc/erp-backup/s3.env; s3_require_config; s3_rclone cat \"$(s3_remote_path <archivo.sql.gz.age>)\""' > "$WORK/backup.sql.gz.age"
   database/scripts/restore-s3.sh \
     --local-file "$WORK/backup.sql.gz.age" \
     --age-identity /ruta/local/age-erp-backup.key \
     --mysql-container erp-restore-test \
     --database facturas_monrachem
   rm -f "$WORK/backup.sql.gz.age"
   ```
   *(El script valida la integridad `gzip`, restaura la base y muestra el conteo de tablas, procedimientos y triggers. Se niega a ejecutarse contra `whats_orders_mysql` salvo que se agregue `--allow-production`. Nota: en `s3.env` se usa `S3_SIGN_ACCEPT_ENCODING=false` porque Cloudflare reescribe `Accept-Encoding` y rompería la firma SigV4 hacia Garage S3.)*

4. **Arrancar la aplicación completamente aislada (sin red externa, jobs apagados, clave aleatoria):**
   ```bash
   env -i PATH="$PATH" HOME="$HOME" TZ=America/Costa_Rica \
     DB_URL='jdbc:mysql://127.0.0.1:13399/facturas_monrachem?serverTimezone=America/Costa_Rica' \
     DB_USERNAME=restore_app DB_PASSWORD=restore_app_tmp \
     META_WEBHOOK_VERIFY_TOKEN=restore-smoke-token \
     APP_BASE_URL=http://127.0.0.1:18399 CORS_ALLOWED_ORIGINS=http://127.0.0.1:18399 \
     SERVER_PORT=18399 \
     CERTIFICADOS_DIR="$WORK/rt/certificados" SELLOS_DIR="$WORK/rt/sellos" \
     UPLOADS_DIR="$WORK/rt/uploads" FACTURACION_DIRECTORIO_BASE="$WORK/rt/comprobantes" \
     HACIENDA_CRYPTO_KEY="$(openssl rand -base64 32)" \
     APP_SCHEDULING_ENABLED=false TIPO_CAMBIO_SYNC_ENABLED=false \
     java -Djdk.net.hosts.file="$WORK/rt/hosts-solo-localhost" \
     -jar "$WORK/app/target/"*.jar
   ```
   *(La advertencia de `IdentidadFiscalStartupCheck` es esperada porque se usó una `HACIENDA_CRYPTO_KEY` aleatoria; en una recuperación real se usa la clave de producción.)*

5. **Verificar funcionamiento básico:**
   - Logs de arranque: `Flyway DbValidate` sin errores (`Successfully validated ...`) y `Started WhatsOrdersManagerApplication`.
   - Autenticarse (con un usuario de prueba creado solo en `erp-restore-test`) y comprobar:
     - `GET /productos/records` responde `HTTP 200` y devuelve productos.
     - Crear una factura con líneas (`POST /facturas/guardar` + `PUT /lineas-factura/actualizar`) responde `HTTP 200` y calcula subtotal, IVA y total correctamente.
   - Nunca ejecutar `SELECT *` sobre `configuracion_hacienda` ni `configuracion_email`.

6. **Limpiar todo al terminar:**
   - Detener la aplicación Java.
   - Eliminar el contenedor y archivos temporales (y retirar la clave privada de cualquier ruta temporal):
     ```bash
     docker rm -f erp-restore-test
     rm -rf -- "$WORK"
     ```

### Recuperación real sobre producción (solo ante desastre)

1. Detener `whats_orders_app` para evitar escrituras durante la restauración.
2. Si la base actual todavía existe, tomar antes una copia de emergencia si es posible.
3. Llevar temporalmente la clave privada `age` al operador autorizado y ejecutar `restore-s3.sh` con `--mysql-container whats_orders_mysql --allow-production --object <archivo>`.
4. Borrar la clave privada temporal del servidor (`shred -u` / `rm -f`).
5. Restaurar los volúmenes (`uploads_data`, `comprobantes_data`, `sellos_data`, `certificados_data`) desde los `.tar` de `pve2_garage` si también se perdieron.
6. Verificar que `HACIENDA_CRYPTO_KEY` en Dokploy coincide con la de producción y arrancar `whats_orders_app`.

---

## 5. Prueba de restauración mensual

Un respaldo sin probar no garantiza recuperación. Una vez al mes (p. ej. el primer día hábil tras el cierre mensual):

1. Revisar en `astro-prod`:
   ```bash
   cat /var/lib/erp-backup/last-mysql-backup.status
   systemctl status erp-mysql-backup.timer --no-pager
   ```
   Confirmar que `LAST_SUCCESS_UTC` corresponde a las últimas 24 horas y `SIZE_BYTES > 0`.
2. Verificar en Dokploy que los 4 respaldos de volumen (`erp-uploads`, `erp-comprobantes`, `erp-sellos`, `erp-certificados`) tienen ejecución `done` reciente.
3. Ejecutar el procedimiento completo de la **sección 4** con `--latest` en un contenedor aislado y comprobar:
   - descifrado con la clave privada guardada fuera del servidor;
   - `Flyway validate` y arranque limpio de la app;
   - `GET /productos/records` → `200`;
   - alta de una factura con líneas → `200`;
   - eliminación total del contenedor y temporales al terminar.

---

## 6. Qué hacer si falla un respaldo

El script `backup-s3.sh` está diseñado para fallar de forma segura: **si cualquier paso falla, termina con código distinto de cero, no borra ningún respaldo previo en `pve2_garage` y no sobrescribe `LAST_SUCCESS_UTC` en el archivo de estado.**

1. **Inspeccionar el error en el journal:**
   ```bash
   journalctl -u erp-mysql-backup.service -n 100 --no-pager
   cat /var/lib/erp-backup/last-mysql-backup.status
   ```
2. **Causas frecuentes y diagnóstico:**
   - *Permisos del archivo S3:* si muestra `permisos inseguros`, corregir con `sudo chmod 600 /etc/erp-backup/s3.env`.
   - *Error de `mysqldump` o Docker:* verificar que `whats_orders_mysql` esté `Up (healthy)` (`docker ps`).
   - *Error de cifrado `age`:* confirmar que `/etc/erp-backup/age-backup.pub` existe y contiene una clave pública `age1…` válida.
   - *Error de subida S3 / `403` / timeout:* comprobar conectividad hacia `https://s3.astro-solutions.net` (túnel Cloudflare a `pve2_garage`), vigencia de credenciales S3 en `/etc/erp-backup/s3.env` y espacio libre en `pve2`.
   - *Verificación remota fallida (`tamaño local != remoto`):* revisar el objeto parcial en `erp/mysql/` y reintentar la ejecución.
3. **Re-ejecutar manualmente una vez corregida la causa:**
   ```bash
   sudo systemctl start erp-mysql-backup.service
   journalctl -u erp-mysql-backup.service -n 30 --no-pager
   cat /var/lib/erp-backup/last-mysql-backup.status
   ```
4. Confirmar que el nuevo objeto aparece en `pve2_garage` y que `LAST_SUCCESS_UTC` se actualizó.
