# T-072 — Smoke test (criterio 16)

Resultado: **todos los pasos pasaron** (sin errores de implementación detectados). Protocolo de CLAUDE.md «Protocolo de verificación (smoke tests)».

## Entorno

- Código: copia `git archive` del árbol escrito con `git write-tree` (`3aabdd914540daa3aa670f320e2ae73542a452b5`, rama `t-072-d-105-declaracion-trimestral-cuentas-del`, cambios en el índice sin commit). Sin `.env`/`.env.local`. Jar construido con `./mvnw -q -DskipTests package` en la copia. Línea base de esquema: copia `git archive prod` (V69).
- MySQL: contenedor `t072-mysql` (imagen `mysql:8.0`, `--tmpfs /var/lib/mysql`, `--default-time-zone=America/Costa_Rica`, puerto 127.0.0.1:33072); eliminado al final.
- App: `TZ=America/Costa_Rica`, `APP_SCHEDULING_ENABLED=false`, `TIPO_CAMBIO_SYNC_ENABLED=false`, `-Djdk.net.hosts.file` (solo localhost), `SPRING_PROFILES_ACTIVE=smoke`, `APP_CLOCK_FIXED=2027-04-10T10:00:00`, directorios en un temporal propio, `HACIENDA_CRYPTO_KEY` aleatoria, `env -i`.
- Esquema (la migración no corre desde cero sobre una base vacía): (1) jar de `prod` con `SPRING_FLYWAY_ENABLED=false` y `SPRING_JPA_HIBERNATE_DDL_AUTO=create` genera el esquema V69; (2) jar de la rama con `SPRING_FLYWAY_BASELINE_ON_MIGRATE=true SPRING_FLYWAY_BASELINE_VERSION=69` y `ddl-auto=validate`.
- Primer arranque de la rama: V70 abortó con «falta la cuenta padre «2.1.02» del plan de cuentas» (comportamiento correcto de la guarda de la migración sobre un catálogo vacío). Se sembró el catálogo mínimo (abajo), se borró la fila fallida de `flyway_schema_history` y se rearrancó.
- Resultado del rearranque (`flyway_schema_history`): V70 (Java) y V71 (SQL) aplicados con éxito; el arranque con `ddl-auto=validate` pasó (Hibernate valida las entidades nuevas); «Successfully applied 2 migrations … now at version v71».

```
+---------+-------------------------+----------+---------+
| version | description             | type     | success |
+---------+-------------------------+----------+---------+
| 69      | << Flyway Baseline >>   | BASELINE |       1 |
| 70      | cuentas declaracion rts | JDBC     |       1 |
| 71      | declaracion rts         | SQL      |       1 |
+---------+-------------------------+----------+---------+
```

V70 creó (log): 2.1.02.003, 2.1.02.004, 5.1.03, 5.1.03.001, 5.4, 5.4.01, 5.4.01.001 (más las claves RTS_* de parametros_contables).

## Datos sembrados

Por SQL (el esquema generado por Hibernate no trae semillas): catálogo mínimo 1, 1.1, 1.1.01, **1.1.01.001 Caja General**, 1.1.03, 1.1.03.001, 2, 2.1, 2.1.01, 2.1.01.001, 2.1.02, 5, 5.1, 5.3, 5.3.01, **5.3.01.001 Compras**; claves CPP_CUENTA_POR_PAGAR, CPP_IVA_CREDITO_FISCAL, CPP_CUENTA_COMPRAS, CPP_BANCO_EFECTIVO. Admin de bootstrap (variables BOOTSTRAP_ADMIN_*; `require_cambio_password` puesto en 0 por SQL para poder usar el API) con todos los permisos (incluye REPORTE_D105_VER y D105_DECLARAR, ya concedidos por DataInitializer/V71).

Por API (autenticado con login de formulario + CSRF):

- `POST /api/regimen-tributario {"regimen":"SIMPLIFICADO","vigenteDesde":"2027-01-01"}` → 200.
- `POST /api/d105/parametros` tramo 2027-01-01: factorRenta 0.015, baseConIva true, cuentas `["5.3.01"]`, **redondeo COLONES**, factores CAT_13 0.035, CAT_2 0.02, CAT_1 0.01, CAT_4/EXENTAS/PROVEEDOR_RTS 0.035 (con confirmarFactorIgualCat13). Valores desechables, no son los del contador. → 200.
- `POST /api/proveedores` (Proveedor Smoke SA, NACIONAL) → 200.
- Compras del trimestre por `POST /api/cuentas-pagar` (líneas con cuenta 5.3.01.001, tratamiento NO_ACREDITABLE), cada una con su asiento de compra:

| CxP | Fecha | Tarifa (categoría) | Base | IVA | Total línea | Cuota IVA exacta |
|---|---|---|---|---|---|---|
| CPP-2027-00001 (SMK-001) | 2027-01-15 | 08 (CAT_13, 0.035) | 10100 | 1313 | 11413 | 399.455 |
| CPP-2027-00002 (SMK-002) | 2027-02-10 | 02 (CAT_1, 0.01) | 4000 | 40 | 4040 | 40.40 |
| CPP-2027-00003 (SMK-003) | 2027-03-05 | 03 (CAT_2, 0.02) | 2000 | 40 | 2040 | 40.80 |
| CPP-2027-00004 (SMK-004, tardía) | 2027-03-20 | 08 (CAT_13) | 2000 | 260 | 2260 | 79.10 |

## Comparación de redondeo (COLONES)

| | Redondeo por categoría (no aplicado) | Redondeo una vez por impuesto (aplicado) |
|---|---|---|
| Original (compras 1–3) | 399 + 40 + 41 = **480** | round(399.455 + 40.40 + 40.80 = 480.655) = **481** |
| Con la compra tardía | 399 + 40 + 41 + 79 = 559 | round(559.755) = **560** |
| Renta original | — | round(17493 × 0.015 = 262.395) = **262** |
| Renta con la tardía | — | round(19753 × 0.015 = 296.295) = **296** |

La diferencia entre ambos métodos (480 vs 481) confirma que el redondeo se aplica una sola vez sobre el total de cada impuesto (ADR-087).

## Pasos

### 1. Pantalla y panel (trimestre 2027-T1)

```
GET /contabilidad/d105?anio=2027&trimestre=1 -> 200
GET /api/d105/declaraciones?anio=2027&trimestre=1
{"anio":2027,"trimestre":1,"desde":"2027-01-01","hasta":"2027-03-31","puedeDeclarar":true,"vigente":null,"historial":[],"hoy":{"estado":"COMPLETO","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00"},"hoyError":null,"difiere":false,"saldoAFavor":null,"acciones":["CALCULAR"]}
HTTP 200
```

Acciones = `["CALCULAR"]`. El cálculo de hoy coincide con la previsión: IVA 481, renta 262, total 743.

### 2. Calcular y contabilizar → CALCULADA

`POST /api/d105/declaraciones {"anio":2027,"trimestre":1}`

```
{"id":1,"tipo":"ORIGINAL","declaracionOriginalId":null,"estado":"CALCULADA","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00","diferenciaIva":null,"diferenciaRenta":null,"numeroTribu":null,"fechaPresentacion":null,"fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":4,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 201
```

Asiento de la cuota (id 4, tipo AUTOMATICO_IMPUESTO, fecha 2027-03-31) y saldos:

```
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
| id | numero        | fecha      | tipo                | estado        | codigo     | debe   | haber  |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.1.03.001 | 481.00 |   0.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 |   0.00 | 481.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.4.01.001 | 262.00 |   0.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 |   0.00 | 262.00 |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
+------------+--------+--------+--------------+
| codigo     | debe   | haber  | saldo_deudor |
+------------+--------+--------+--------------+
| 2.1.02.003 |   0.00 | 481.00 |      -481.00 |
| 2.1.02.004 |   0.00 | 262.00 |      -262.00 |
| 5.1.03.001 | 481.00 |   0.00 |       481.00 |
| 5.4.01.001 | 262.00 |   0.00 |       262.00 |
+------------+--------+--------+--------------+
```

Los montos del asiento (481 / 262) son iguales a los declarados redondeados (enteros).

### 3. Reversión manual desde Contabilidad: rechazada

```
POST /contabilidad/asientos/api/4/revertir {"motivo":"Intento de reversion manual desde Contabilidad"}
{"error":"Asiento de la declaración D-105: revierta o rectifique desde Contabilidad › D-105"}
HTTP 400
```

Rechazo con el mensaje D-105 (el endpoint existente de Contabilidad responde 400 con ese mensaje).

### 4. Presentar → PRESENTADA (y transición inválida → 409)

```
POST presentar
{"id":1,"tipo":"ORIGINAL","declaracionOriginalId":null,"estado":"PRESENTADA","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00","diferenciaIva":null,"diferenciaRenta":null,"numeroTribu":"SMOKE-0001","fechaPresentacion":"2027-04-10","fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":4,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
POST presentar again (invalid transition)
{"error":"CONFLICTO","message":"Solo se puede presentar una declaración CALCULADA; la declaración #1 está PRESENTADA"}
HTTP 409
```

### 5. Pagar desde Caja General → PAGADA

`POST /api/d105/declaraciones/1/pagar {"fechaPago":"2027-04-10","cuentaOrigenCodigo":"1.1.01.001"}`

```
POST pagar
{"id":1,"tipo":"ORIGINAL","declaracionOriginalId":null,"estado":"PAGADA","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00","diferenciaIva":null,"diferenciaRenta":null,"numeroTribu":"SMOKE-0001","fechaPresentacion":"2027-04-10","fechaPago":"2027-04-10","cuentaPagoCodigo":"1.1.01.001","asientoCuotaId":4,"asientoPagoId":5,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
POST presentar on PAGADA (409 expected)
{"error":"CONFLICTO","message":"Solo se puede presentar una declaración CALCULADA; la declaración #1 está PAGADA"}
HTTP 409
```

Asientos y saldos tras el pago (el asiento 5 es el de pago; **2.1.02.003 y 2.1.02.004 quedan en 0.00 exacto**):

```
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
| id | numero        | fecha      | tipo                | estado        | codigo     | debe   | haber  |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.1.03.001 | 481.00 |   0.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 |   0.00 | 481.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.4.01.001 | 262.00 |   0.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 |   0.00 | 262.00 |
|  5 | ASI-2027-0005 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 | 481.00 |   0.00 |
|  5 | ASI-2027-0005 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 | 262.00 |   0.00 |
|  5 | ASI-2027-0005 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 1.1.01.001 |   0.00 | 743.00 |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
+------------+--------+--------+--------------+
| codigo     | debe   | haber  | saldo_deudor |
+------------+--------+--------+--------------+
| 1.1.01.001 |   0.00 | 743.00 |      -743.00 |
| 2.1.02.003 | 481.00 | 481.00 |         0.00 |
| 2.1.02.004 | 262.00 | 262.00 |         0.00 |
| 5.1.03.001 | 481.00 |   0.00 |       481.00 |
| 5.4.01.001 | 262.00 |   0.00 |       262.00 |
+------------+--------+--------+--------------+
```

### 6. Compra tardía

```
POST /api/cuentas-pagar CxP tardia SMK-004 2027-03-20 tarifa 08 base 2000 iva 260
"numero":"CPP-2027-00004"
HTTP 200
```

Marzo estaba abierto, por lo que la compra entró con asiento de compra en marzo (asiento 6). Panel después de la compra:

```
{"anio":2027,"trimestre":1,"desde":"2027-01-01","hasta":"2027-03-31","puedeDeclarar":true,"vigente":{"id":1,"tipo":"ORIGINAL","declaracionOriginalId":null,"estado":"PAGADA","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00","diferenciaIva":null,"diferenciaRenta":null,"numeroTribu":"SMOKE-0001","fechaPresentacion":"2027-04-10","fechaPago":"2027-04-10","cuentaPagoCodigo":"1.1.01.001","asientoCuotaId":4,"asientoPagoId":5,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null},"historial":[{"id":1,"tipo":"ORIGINAL","declaracionOriginalId":null,"estado":"PAGADA","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00","diferenciaIva":null,"diferenciaRenta":null,"numeroTribu":"SMOKE-0001","fechaPresentacion":"2027-04-10","fechaPago":"2027-04-10","cuentaPagoCodigo":"1.1.01.001","asientoCuotaId":4,"asientoPagoId":5,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}],"hoy":{"estado":"COMPLETO","totalComputable":"19753.00","cuotaIva":"560.00","renta":"296.00","cuotaTotal":"856.00"},"hoyError":null,"difiere":true,"saldoAFavor":null,"acciones":["RECTIFICAR"]}
HTTP 200
```

`difiere: true`, acciones = `["RECTIFICAR"]`, hoy: IVA 560, renta 296, total 856.

### 7. Rectificar → RECTIFICATIVA; presentar y pagar

`POST /api/d105/declaraciones/1/rectificar {}`

```
POST rectificar {}
{"id":2,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"CALCULADA","totalComputable":"19753.00","cuotaIva":"560.00","renta":"296.00","cuotaTotal":"856.00","diferenciaIva":"79.00","diferenciaRenta":"34.00","numeroTribu":null,"fechaPresentacion":null,"fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":7,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 201
```

Asientos tras rectificar (el 7 es solo la diferencia: IVA +79, renta +34; fechado el 2027-04-10, la fecha del reloj) y saldos:

```
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
| id | numero        | fecha      | tipo                | estado        | codigo     | debe   | haber  |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
|  7 | ASI-2027-0007 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.1.03.001 |  79.00 |   0.00 |
|  7 | ASI-2027-0007 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 |   0.00 |  79.00 |
|  7 | ASI-2027-0007 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.4.01.001 |  34.00 |   0.00 |
|  7 | ASI-2027-0007 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 |   0.00 |  34.00 |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
+------------+--------+--------+--------------+
| codigo     | debe   | haber  | saldo_deudor |
+------------+--------+--------+--------------+
| 1.1.01.001 |   0.00 | 743.00 |      -743.00 |
| 2.1.02.003 | 481.00 | 560.00 |       -79.00 |
| 2.1.02.004 | 262.00 | 296.00 |       -34.00 |
| 5.1.03.001 | 560.00 |   0.00 |       560.00 |
| 5.4.01.001 | 296.00 |   0.00 |       296.00 |
+------------+--------+--------+--------------+
```

Transiciones de la rectificativa:

```
POST pagar on CALCULADA rectificativa (409 expected)
{"error":"CONFLICTO","message":"Solo se puede pagar una declaración PRESENTADA; la declaración #2 está CALCULADA"}
HTTP 409
POST presentar rectificativa
{"id":2,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"PRESENTADA","totalComputable":"19753.00","cuotaIva":"560.00","renta":"296.00","cuotaTotal":"856.00","diferenciaIva":"79.00","diferenciaRenta":"34.00","numeroTribu":"SMOKE-0002","fechaPresentacion":"2027-04-10","fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":7,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
POST pagar rectificativa
{"id":2,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"PAGADA","totalComputable":"19753.00","cuotaIva":"560.00","renta":"296.00","cuotaTotal":"856.00","diferenciaIva":"79.00","diferenciaRenta":"34.00","numeroTribu":"SMOKE-0002","fechaPresentacion":"2027-04-10","fechaPago":"2027-04-10","cuentaPagoCodigo":"1.1.01.001","asientoCuotaId":7,"asientoPagoId":8,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
```

Asientos y saldos finales (asiento 8 = pago de la diferencia: DR 2.1.02.003 79 / DR 2.1.02.004 34 / CR 1.1.01.001 113). **Saldos finales de 2.1.02.003 y 2.1.02.004 = 0.00**:

```
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
| id | numero        | fecha      | tipo                | estado        | codigo     | debe   | haber  |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.1.03.001 | 481.00 |   0.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 |   0.00 | 481.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.4.01.001 | 262.00 |   0.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 |   0.00 | 262.00 |
|  5 | ASI-2027-0005 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 | 481.00 |   0.00 |
|  5 | ASI-2027-0005 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 | 262.00 |   0.00 |
|  5 | ASI-2027-0005 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 1.1.01.001 |   0.00 | 743.00 |
|  7 | ASI-2027-0007 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.1.03.001 |  79.00 |   0.00 |
|  7 | ASI-2027-0007 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 |   0.00 |  79.00 |
|  7 | ASI-2027-0007 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.4.01.001 |  34.00 |   0.00 |
|  7 | ASI-2027-0007 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 |   0.00 |  34.00 |
|  8 | ASI-2027-0008 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 |  79.00 |   0.00 |
|  8 | ASI-2027-0008 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 |  34.00 |   0.00 |
|  8 | ASI-2027-0008 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 1.1.01.001 |   0.00 | 113.00 |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
+------------+--------+--------+--------------+
| codigo     | debe   | haber  | saldo_deudor |
+------------+--------+--------+--------------+
| 1.1.01.001 |   0.00 | 856.00 |      -856.00 |
| 2.1.02.003 | 560.00 | 560.00 |         0.00 |
| 2.1.02.004 | 296.00 | 296.00 |         0.00 |
| 5.1.03.001 | 560.00 |   0.00 |       560.00 |
| 5.4.01.001 | 296.00 |   0.00 |       296.00 |
+------------+--------+--------+--------------+
```

Panel final: `difiere:false`, `acciones:[]`, `saldoAFavor:null`, historial (1 ORIGINAL PAGADA, 2 RECTIFICATIVA PAGADA).

### 8. Otras transiciones inválidas (409)

```
POST rectificar again (no difference -> 409 expected)
{"error":"CONFLICTO","message":"No hay diferencia que rectificar"}
HTTP 409
GET /contabilidad/d105 200
GET /contabilidad/asientos 200
```

Ya vistos: presentar sobre PRESENTADA y sobre PAGADA → 409; pagar sobre CALCULADA → 409.

### 9. Reportes

```
GET /contabilidad/reportes/estado-resultados?fechaInicio=2027-01-01&fechaFin=2027-04-30 200
5.1.03.001 Cuota del régimen simplificado (IVA) ₡560.00
5.4.01.001 Impuesto sobre la renta (régimen simplificado) ₡296.00
GET /contabilidad/reportes/balance-general?fecha=2027-04-30 200
```

El Estado de Resultados muestra 5.1.03.001 y 5.4.01.001 con sus acumulados (560 y 296). El Balance General (2027-04-30) responde 200; las cuentas 2.1.02.003/004 tienen saldo cero y no aparecen.

## Desviaciones / observaciones

- Ningún error de la implementación. La única falla (V70 sobre catálogo vacío) es la guarda esperada de la migración; se resolvió sembrando el catálogo.
- La reversión manual de un asiento AUTOMATICO_IMPUESTO se rechaza con HTTP 400 (el controlador de Contabilidad mapea la excepción de validación a 400), con el mensaje exigido.
- No se ejercieron en el smoke: recalcular, anular, saldo a favor ni modo CENTIMOS (cubiertos por pruebas automáticas).

## Docker antes y después

Antes (`docker ps -a --format '{{.Names}}'`): unifi-network-application, unifi-db, redis, rabbitmq, mongo-express, mongodb, omarchy-windows, pgadmin, postgres. Volúmenes: 42b8c438…, api_redis-data, e42349ab…, mongodb_mongodb_data, postgres_pgadmin_data, postgres_postgres_data, rabbitmq_rabbitmq_data, redis_redis_data.

Después: ver el final de este archivo (se completa tras `docker rm -f t072-mysql`).

```
docker ps -a --format '{{.Names}}':
unifi-network-application unifi-db redis rabbitmq mongo-express mongodb omarchy-windows pgadmin postgres 
docker volume ls -q:
42b8c43865d78962043e6d669da50d13ec39806c1a3ef6bc0436ea446abb4df5 api_redis-data e42349ab7383632e700a07da9350f1853699a7da410da8f1161a97e3b8d421a6 mongodb_mongodb_data postgres_pgadmin_data postgres_postgres_data rabbitmq_rabbitmq_data redis_redis_data 
```

Idéntico al inicial; `t072-mysql` eliminado por su nombre exacto, app detenida, directorio temporal propio borrado.
