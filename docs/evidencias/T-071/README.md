# T-071 — Evidencia del smoke (2026-11-30)

Protocolo de CLAUDE.md: copia sin `.env` (`git archive` de la rama), MySQL 8.0.32 propio `t071-mysql` con `tmpfs` y
`--default-time-zone=America/Costa_Rica`, `TZ=America/Costa_Rica`, `APP_SCHEDULING_ENABLED=false` y
`-Djdk.net.hosts.file` que solo resuelve localhost (por eso `/fe/ae` no responde). Al terminar: `docker rm -f t071-mysql` y
borrado del directorio temporal. El token se generó en esa base desechable y **no aparece** en ningún archivo de esta carpeta
ni en el log de la app (comprobado con `grep` del valor y de su SHA-256: 0 coincidencias).

## Preparación de la base

1. Esquema con el jar de `prod` (V68): `SPRING_FLYWAY_ENABLED=false`, `SPRING_JPA_HIBERNATE_DDL_AUTO=create` y el ADMIN de
   bootstrap.
2. Jar de la rama con `SPRING_FLYWAY_BASELINE_VERSION=68`: Flyway aplica **V69** (0,061 s) y Hibernate valida el esquema
   (`ddl-auto: validate`) sin errores.
3. A mano (base vacía): tramo de régimen SIMPLIFICADO desde 2000-01-01 (como las pruebas de integración), cuentas 5.3.01.001,
   2.1.01.001, 1.1.04.001, 1.1.01.001 y sus parámetros `CPP_*`.
4. Como ADMIN: token generado en `/api/admin/integraciones/tokens` (respuesta con `Cache-Control: no-store`; en la base solo el
   hash de 64 caracteres; usuario técnico `integracion.gastos@erp.invalid` con `tecnico=1`, sin contraseña, rol
   `INTEGRACION_GASTOS`) y proveedor 3101234567 creado por la API (queda `SIN_VERIFICAR`: `/fe/ae` bloqueado).

## Resultados

- [`smoke-curl.txt`](smoke-curl.txt): `registrada.json` con foto → 201 REGISTRADA `CPP-2026-00001`; repetido → 200 con el mismo
  cuerpo; `borrador-sin-identificacion.json` con foto → 201 BORRADOR `[SIN_IDENTIFICACION]`; token inválido → 401; sin token
  → 401; el mismo token en `/api/compras/contado` → 403 (la cadena web lo ignora y rechaza el POST sin sesión ni CSRF);
  `invalido.json` → 400 con la lista de errores.
- [`smoke-pantalla-confirmar.txt`](smoke-pantalla-confirmar.txt) y las capturas: la pantalla real
  `/compras/borradores/1/confirmar` en Chromium headless (sesión del ADMIN): muestra el borrador con su foto y motivos, precarga
  consecutivo, fecha y las 2 líneas con 5.3.01.001; se busca y elige el proveedor y **Confirmar** registra `CPP-2026-00002` con
  pago `PP-2026-00002` y el comprobante adjunto; el borrador queda CONFIRMADO y el botón deshabilitado.
- [`smoke-base.txt`](smoke-base.txt): estado final. Dos CxP PAGADAS con la foto en `cxp/<id>/<UUID>.jpg` (`image/jpeg`), el
  borrador 1 CONFIRMADO enlazado a la CxP 2, una fila de idempotencia por `origen_id`, el token con último uso registrado y
  Flyway en V69.

Errores del log, todos esperados en una base vacía sin red: empresa única y configuración de Hacienda sin filas (chequeos de
arranque) y `/fe/ae` inalcanzable al crear el proveedor.

## Revisión 1 (2026-11-30): motivo `REGLA_ERP`

Mismo protocolo, en una base nueva (`t071-mysql`, tmpfs, eliminada al final): esquema V68 con el jar de `prod`, jar de la rama
con `SPRING_FLYWAY_BASELINE_VERSION=68` (aplica V69) y la misma preparación; proveedores 3101234567 y 3101555666 creados por la API.

- [`smoke-r1-curl.txt`](smoke-r1-curl.txt): `registrada.json` → 201 `CPP-2026-00001`, repetido → 200 igual;
  `borrador-sin-identificacion.json` → 201 `[SIN_IDENTIFICACION]`; **`borrador-regla-erp.json` (fecha 2099-11-20) → 201
  `{"estado":"BORRADOR","id":2,"motivos":["REGLA_ERP"]}`** sin observación ni mensaje del ERP en el cuerpo, repetido → 200 igual;
  token inválido → 401; `invalido.json` → 400. El detalle del borrador en el ERP (sesión ADMIN) sí trae la observación
  «La fecha de emisión del comprobante no puede ser futura».
- [`smoke-r1-pantalla-regla-erp.txt`](smoke-r1-pantalla-regla-erp.txt) y [`smoke-r1-borrador-regla-erp.png`](smoke-r1-borrador-regla-erp.png):
  `/compras/borradores` real en Chromium headless, filtro 2099-11: la lista muestra el motivo «Una regla del ERP la rechazó (ver
  observación)» y el detalle, además, el texto de la regla. La foto aparece rota porque el archivo de prueba solo tiene la
  cabecera JPEG (no es una imagen real).
- [`smoke-r1-base.txt`](smoke-r1-base.txt): estado final (borrador 2 PENDIENTE con `REGLA_ERP` y la observación; Flyway en V69).
  El cliente `mysql` del contenedor mostró la «ó» mal codificada; se corrigió a mano en el archivo.
- El caso «tratamiento de IVA no fijado» (régimen general) lo cubre `CompraGastosIT.reglaDelErpTratamientoNoFijado`.
- Token y su SHA-256 en el log de la app: 0 coincidencias; ninguno en esta carpeta.
