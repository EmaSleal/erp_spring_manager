# T-073 — Smoke test (criterio 10)

Resultado: **todos los pasos pasaron**; sin errores de implementación. Protocolo de CLAUDE.md «Protocolo de verificación (smoke tests)».

## Entorno
- Código: copia `git archive` del árbol escrito con `git write-tree` (cambios de T-073 en el índice, sin commit), sin `.env`; jar con `./mvnw -q -DskipTests package`. Línea base de esquema: copia `git archive prod` (V71).
- Dos bases, cada una en su contenedor MySQL 8.0 con `--tmpfs /var/lib/mysql` y `--default-time-zone=America/Costa_Rica`: **A** `t073-mysql` (puerto 33073) y **B** `t073-mysql-b` (puerto 33074), ambos eliminados al final por su nombre.
- App: `env -i`, `TZ=America/Costa_Rica`, `APP_SCHEDULING_ENABLED=false`, `TIPO_CAMBIO_SYNC_ENABLED=false`, `-Djdk.net.hosts.file` solo localhost, `SPRING_PROFILES_ACTIVE=smoke`, `APP_CLOCK_FIXED=2027-04-10T10:00:00`, directorios en un temporal propio.
- Esquema: el jar de `prod` con Flyway apagado y `ddl-auto=create` genera la base V71; luego el jar de la rama con baseline 71 aplica **V72** («Successfully applied 1 migration … now at version v72»; `ddl-auto=validate` pasó). La base B se cargó con un volcado de esa misma base V71 sembrada (misma semilla).
- Dos ajustes de la base generada por Hibernate (no de la rama): (1) `periodos_contables_historial.accion` salió como ENUM y sin el CHECK `ck_pch_accion` que crea V65; se le dio la forma de V65 (`VARCHAR(12)` + CHECK) para que V72 pudiera hacer su `DROP CHECK`; (2) como la base se baseline-a en 71, V70 no corrió, así que las cuentas 2.1.02.003/004, 5.1.03.001, 5.4.01.001 y las claves RTS_* se sembraron por SQL con el mismo contenido que V70.
- Semilla: catálogo mínimo y claves CPP_* por SQL; admin de bootstrap (variables BOOTSTRAP_ADMIN_*) con todos los permisos (incluye `CONTABILIDAD_PERIODO_CERRAR_SIN_D105`, concedido por V72); régimen SIMPLIFICADO desde 2027-01-01 y tramo de parámetros 2027-01-01 (redondeo COLONES, EXENTAS 0) por API; compras del trimestre por la API de CxP: CPP-1 2027-01-15 (13 %, 10100 + 1313), CPP-2 2027-02-10 (1 %, 4000 + 40), CPP-3 2027-03-05 (2 %, 2000 + 40). Valores desechables.

## Base A — cierre normal con D-105 y protección del trimestre presentado

1. **Enero y febrero 2027** cierran sin control (`POST /api/contabilidad/periodos/2027/{1,2}/cerrar` → 200).
2. **Prevalidación de marzo** (`GET …/2027/3/prevalidacion`):
   ```
   {"aptoParaCerrar":false,"bloqueantes":["Calcule y contabilice el D-105 del trimestre antes de cerrar"],
    "cantidadAsientosContabilizados":1,"bloqueoD105":true,"puedeCerrarSinD105":true}
   ```
3. **Cerrar marzo sin declaración** → **409**:
   ```
   {"success":false,"message":"Calcule y contabilice el D-105 del trimestre antes de cerrar","data":["Calcule y contabilice el D-105 del trimestre antes de cerrar"]}
   ```
4. **Borrador pendiente** (insertado por SQL en `borrador_compra`: PENDIENTE, comprobante 2027-03-10, total 1130). `GET /api/d105/declaraciones?anio=2027&trimestre=1` → `acciones:["CALCULAR"]`, `borradoresPendientes:1`, `avisoRecalcular:null`, `cambios:null`.
5. **Calcular sin confirmar** (`POST /api/d105/declaraciones {"anio":2027,"trimestre":1}`) → **409** y con motivo corto (`"corto"`) → **409**:
   ```
   {"message":"Hay 1 borradores de compra pendientes en el trimestre; confirme con un motivo para contabilizar","error":"CONFIRMAR_BORRADORES","borradores":1}
   ```
6. **Calcular confirmando con motivo** (`confirmarBorradores:true`, `motivoBorradores:"El borrador pendiente es un duplicado que se descartara luego"`) → **201**, CALCULADA, cuota IVA 481, renta 262, total 743, y el DTO devuelve el motivo:
   ```
   | id | estado    | motivo_borradores                                             |
   |  2 | CALCULADA | El borrador pendiente es un duplicado que se descartara luego |
   ```
   (la declaración tiene id 2 porque el intento fallido previo consumió el id 1 al revertirse).
7. **Prevalidación de marzo con la declaración CALCULADA**: `aptoParaCerrar:true`, `bloqueoD105:false`. Un `{"sinD105":true,"motivo":"intento innecesario de excepcion"}` → **400** `La excepción solo aplica cuando el D-105 bloquea el cierre`. **Cierre normal de marzo** → **200** (`estado CERRADO`).
8. **Presentar** (`SMOKE-0001`, 2027-04-10) → PRESENTADA.
9. **Tramo que cambia un trimestre presentado** (`POST /api/d105/parametros` con `vigenteDesde 2027-03-01`, dentro de T1) → **409**:
   ```
   {"success":false,"message":"El tramo cambiaría los parámetros del trimestre 2027-T1, ya presentado; registre una rectificativa","data":null}
   ```
   Un tramo con `vigenteDesde 2027-04-15` (fuera del trimestre) → 200.
10. **Cambios desde la presentación.** Con marzo ya cerrado: CxP tardía CPP-4 (comprobante 2027-03-20, 13 %, 2000 + 260) → 200; su asiento de compra queda fechado **2027-04-01** (primer período abierto, ADR-079 §3b) mientras el D-105 la cuenta por la fecha del comprobante. Además se anula CPP-2 (con su asiento de reversión). Panel T1:
    ```
    hoy {totalComputable 15713.00, cuotaIva 519.00, renta 236.00, cuotaTotal 755.00}, difiere:true,
    acciones:["PAGAR","RECTIFICAR"], diferenciaCambios {iva "38.00", renta "-26.00"}, borradoresPendientes:1
    cambios: ANULADA cxp 2 CPP-2027-00002 (2027-02-10) CAT_1 4040.00 -> null
             NUEVA   cxp 4 CPP-2027-00004 (2027-03-20) null -> CAT_13 2260.00
    ```
    Comprobación: IVA hoy 519 − 481 = +38; renta 236 − 262 = −26 (lo que llevaría una rectificativa).
11. **Historial de períodos (A):** tres filas `CIERRE` (enero, febrero, marzo; usuario «Administrador», 2027-04-10 10:00, motivo «Cierre mensual»).

## Base B — cierre de marzo con la excepción «cerrar sin D-105»

Misma semilla (sin borrador ni declaración).
1. Enero y febrero cierran → 200. Cerrar marzo → **409** «Calcule y contabilice el D-105 del trimestre antes de cerrar»; prevalidación `bloqueoD105:true, puedeCerrarSinD105:true`.
2. `{"sinD105":true}` sin motivo → **400**; `{"sinD105":true,"motivo":"corto"}` → **400**: `El motivo para cerrar sin D-105 es obligatorio y debe tener entre 10 y 300 caracteres`.
3. `{"sinD105":true,"motivo":"Contador solicita cerrar marzo; el D-105 se declarara en la proxima visita"}` → **200** (`estado CERRADO`).
4. Historial (`GET …/2027/3/historial` y SQL):
   ```
   | anio | mes | accion          | usuario_nombre | fecha_hora                 | motivo                                                                     |
   | 2027 |   1 | CIERRE          | Administrador  | 2027-04-10 10:00:00.000000 | Cierre mensual                                                             |
   | 2027 |   2 | CIERRE          | Administrador  | 2027-04-10 10:00:00.000000 | Cierre mensual                                                             |
   | 2027 |   3 | CIERRE_SIN_D105 | Administrador  | 2027-04-10 10:00:00.000000 | Contador solicita cerrar marzo; el D-105 se declarara en la proxima visita |
   ```
5. Consecuencia: `POST /api/d105/declaraciones` para T1 → **409** `El último mes del trimestre (2027-03) está cerrado; la declaración ya no se puede calcular ni cambiar`.

## Desviaciones / no ejercido
- Sin fallos de la implementación; los dos ajustes de esquema (arriba) son del método de la base de prueba.
- El 403 de `sinD105` sin el permiso nuevo, los cierres de trimestres sin días SIMPLIFICADO (noviembre/diciembre 2026, cierre anual) y la hoja «D-105» del paquete contable no se ejercieron en el smoke (cubiertos por las pruebas automáticas).
- La compra tardía se registró después de cerrar marzo (variante «registrarla antes de cerrar» no necesaria: el panel de cambios se vio igual).

## Docker antes y después
Antes y después idénticos (`docker ps -a --format '{{.Names}}'`): unifi-network-application, unifi-db, redis, rabbitmq, mongo-express, mongodb, omarchy-windows, pgadmin, postgres; 8 volúmenes. `t073-mysql` y `t073-mysql-b` eliminados por su nombre exacto; app detenida; temporal propio borrado.
