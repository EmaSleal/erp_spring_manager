# T-072 — Smoke test (criterios 16 y 22, incluye Review 1)

Resultado: **todos los pasos pasaron**; sin errores de implementación. Protocolo de CLAUDE.md «Protocolo de verificación (smoke tests)».

## Entorno
- Código: copia `git archive` del árbol escrito con `git write-tree` (`fbea6dddd8bf8c68c3342edceddcdcf6781c5997`, rama `t-072-d-105-declaracion-trimestral-cuentas-del`, correcciones de Review 1 en el índice, sin commit), sin `.env`. Jar con `./mvnw -q -DskipTests package`. Línea base de esquema: copia `git archive prod` (V69).
- MySQL `t072-mysql` (`mysql:8.0`, `--tmpfs /var/lib/mysql`, `--default-time-zone=America/Costa_Rica`, solo 127.0.0.1), eliminado al final.
- App: `env -i`, `TZ=America/Costa_Rica`, `APP_SCHEDULING_ENABLED=false`, `TIPO_CAMBIO_SYNC_ENABLED=false`, `-Djdk.net.hosts.file` solo localhost, `SPRING_PROFILES_ACTIVE=smoke`, `APP_CLOCK_FIXED=2027-04-10T10:00:00`, directorios en un temporal propio, clave Hacienda aleatoria.
- Esquema: (1) jar de `prod` con `SPRING_FLYWAY_ENABLED=false` + `SPRING_JPA_HIBERNATE_DDL_AUTO=create` genera V69; (2) se siembra el catálogo mínimo; (3) jar de la rama con baseline 69 y `ddl-auto=validate`. V70 (Java) y V71 (SQL) se aplicaron y la validación de Hibernate pasó («Successfully applied 2 migrations … now at version v71»). V70 creó 2.1.02.003, 2.1.02.004, 5.1.03, 5.1.03.001, 5.4, 5.4.01, 5.4.01.001.

```
+---------+-------------------------+----------+---------+
| version | description             | type     | success |
+---------+-------------------------+----------+---------+
| 69      | << Flyway Baseline >>   | BASELINE |       1 |
| 70      | cuentas declaracion rts | JDBC     |       1 |
| 71      | declaracion rts         | SQL      |       1 |
+---------+-------------------------+----------+---------+
```

## Datos sembrados
- SQL (el esquema de Hibernate no trae semillas): catálogo 1, 1.1, 1.1.01, 1.1.01.001 Caja General, 1.1.03(.001), 2, 2.1, 2.1.01(.001), 2.1.02, 5, 5.1, 5.3, 5.3.01, 5.3.01.001; claves CPP_*. Admin de bootstrap (variables BOOTSTRAP_ADMIN_*) con todos los permisos (REPORTE_D105_VER, D105_DECLARAR); `require_cambio_password` en 0 por SQL. Nota: el DataInitializer del jar de `prod` crea un usuario ADMIN por defecto; se borró antes de que el bootstrap creara el del smoke.
- API: régimen SIMPLIFICADO desde 2027-01-01; tramo de parámetros 2027-01-01 con **redondeo COLONES**, factorRenta 0.015, baseConIva, cuenta 5.3.01, factores CAT_13 0.035, CAT_2 0.02, CAT_1 0.01, CAT_4 y PROVEEDOR_RTS 0.035, **EXENTAS 0** (solo suma renta). Valores desechables.
- Compras por `POST /api/cuentas-pagar` (NO_ACREDITABLE, cuenta 5.3.01.001), cada una con su asiento de compra:

| CxP | Fecha | Tarifa (categoría) | Base | IVA | Cuota IVA exacta |
|---|---|---|---|---|---|
| CPP-2027-00001 | 2027-01-15 | 08 (CAT_13) | 10100 | 1313 | 399.455 |
| CPP-2027-00002 | 2027-02-10 | 02 (CAT_1) | 4000 | 40 | 40.40 |
| CPP-2027-00003 | 2027-03-05 | 03 (CAT_2) | 2000 | 40 | 40.80 |
| CPP-2027-00004 (tardía) | 2027-03-20 | 08 (CAT_13) | 2000 | 260 | 79.10 |
| CPP-2027-00005 (exenta, paso 9) | 2027-03-25 | 01 (EXENTAS, factor 0) | 50000 | 0 | 0 |

## Redondeo (COLONES)
Por categoría: 399 + 40 + 41 = **480**. Una vez por impuesto (aplicado): round(480.655) = **481**. Renta: round(17493 × 0.015 = 262.395) = **262**. Se aplica una sola vez sobre el total de cada impuesto (ADR-087).

## Resumen de la cadena
| Decl. | Tipo | Cuota IVA | Renta | Dif. IVA | Dif. renta | totalAPagar | Estado final |
|---|---|---|---|---|---|---|---|
| 1 | ORIGINAL | 481 | 262 | — | — | 743 | PAGADA (asiento cuota 4, pago 5) |
| 2 | RECTIFICATIVA | 560 | 296 | +79 | +34 | 113 | PAGADA (cuota 7, pago 8) |
| 3 | RECTIFICATIVA | 160 | 875 | **−400** | **+579** | **179** | PAGADA (cuota 11, pago 12) |
| 4 | RECTIFICATIVA | 160 | 125 | 0 | **−750** | **−750** | PRESENTADA; Pagar → 409; saldo a favor 750 |

## Pasos
### 0. Sin sesión (criterio 21)
```
GET /api/d105/declaraciones?anio=2027&trimestre=1 (sin sesión)
{"status":401,"error":"Unauthorized","message":"Sesión no iniciada o vencida; inicie sesión de nuevo"}
HTTP 401
POST /api/d105/declaraciones (sin sesión, sin CSRF)
{"status":403,"error":"Forbidden","message":"Sesión vencida o token de seguridad inválido; recargue la página"}
HTTP 403
```
GET sin sesión → **401** JSON (no 409). El POST sin sesión ni CSRF lo corta antes el filtro CSRF (403), como en el resto de la API; el 401 del controlador sin usuario se cubre con prueba.

### 1. Panel T1 2027 (HTTP 200 en `/contabilidad/d105`)
```
{"anio":2027,"trimestre":1,"desde":"2027-01-01","hasta":"2027-03-31","puedeDeclarar":true,"vigente":null,"historial":[],"hoy":{"estado":"COMPLETO","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00"},"hoyError":null,"difiere":false,"saldoAFavor":null,"acciones":["CALCULAR"]}
HTTP 200
```

### 2. Calcular y contabilizar → CALCULADA
```
POST calcular
{"id":1,"tipo":"ORIGINAL","declaracionOriginalId":null,"estado":"CALCULADA","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00","diferenciaIva":null,"diferenciaRenta":null,"totalAPagar":"743.00","numeroTribu":null,"fechaPresentacion":null,"fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":4,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 201
```
Asiento 4 (AUTOMATICO_IMPUESTO, 2027-03-31): DR 5.1.03.001 481 / CR 2.1.02.003 481; DR 5.4.01.001 262 / CR 2.1.02.004 262 (enteros = montos declarados).
```
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
| id | numero        | fecha      | tipo                | estado        | codigo     | debe   | haber  |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.1.03.001 | 481.00 |   0.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 |   0.00 | 481.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.4.01.001 | 262.00 |   0.00 |
|  4 | ASI-2027-0004 | 2027-03-31 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 |   0.00 | 262.00 |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
```

### 3. Reversión manual desde Contabilidad → rechazada
```
POST revertir asiento 4
{"error":"Asiento de la declaración D-105: revierta o rectifique desde Contabilidad › D-105"}
HTTP 400
```

### 4. Presentar → PRESENTADA (repetir → 409)
```
POST presentar
{"id":1,"tipo":"ORIGINAL","declaracionOriginalId":null,"estado":"PRESENTADA","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00","diferenciaIva":null,"diferenciaRenta":null,"totalAPagar":"743.00","numeroTribu":"SMOKE-0001","fechaPresentacion":"2027-04-10","fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":4,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
POST presentar (otra vez)
{"error":"CONFLICTO","message":"Solo se puede presentar una declaración CALCULADA; la declaración #1 está PRESENTADA"}
HTTP 409
```

### 5. Pagar desde 1.1.01.001 → PAGADA (presentar sobre PAGADA → 409)
```
POST pagar
{"id":1,"tipo":"ORIGINAL","declaracionOriginalId":null,"estado":"PAGADA","totalComputable":"17493.00","cuotaIva":"481.00","renta":"262.00","cuotaTotal":"743.00","diferenciaIva":null,"diferenciaRenta":null,"totalAPagar":"743.00","numeroTribu":"SMOKE-0001","fechaPresentacion":"2027-04-10","fechaPago":"2027-04-10","cuentaPagoCodigo":"1.1.01.001","asientoCuotaId":4,"asientoPagoId":5,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
POST presentar sobre PAGADA
{"error":"CONFLICTO","message":"Solo se puede presentar una declaración CALCULADA; la declaración #1 está PAGADA"}
HTTP 409
```
Asiento 5: DR 2.1.02.003 481 + DR 2.1.02.004 262 / CR 1.1.01.001 743. Saldos de 2.1.02.003 y 2.1.02.004 = 0.00:
```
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
"numero":"CPP-2027-00004"
HTTP 200
```
Panel: difiere=true, acciones=["RECTIFICAR"], hoy IVA 560 / renta 296 / total 856.

### 7. Rectificativa 1 (diferencias del mismo signo)
```
POST rectificar #1
{"id":2,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"CALCULADA","totalComputable":"19753.00","cuotaIva":"560.00","renta":"296.00","cuotaTotal":"856.00","diferenciaIva":"79.00","diferenciaRenta":"34.00","totalAPagar":"113.00","numeroTribu":null,"fechaPresentacion":null,"fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":7,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 201
POST pagar sobre CALCULADA
{"error":"CONFLICTO","message":"Solo se puede pagar una declaración PRESENTADA; la declaración #2 está CALCULADA"}
HTTP 409
POST presentar R1
{"id":2,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"PRESENTADA","totalComputable":"19753.00","cuotaIva":"560.00","renta":"296.00","cuotaTotal":"856.00","diferenciaIva":"79.00","diferenciaRenta":"34.00","totalAPagar":"113.00","numeroTribu":"SMOKE-0002","fechaPresentacion":"2027-04-10","fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":7,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
POST pagar R1
{"id":2,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"PAGADA","totalComputable":"19753.00","cuotaIva":"560.00","renta":"296.00","cuotaTotal":"856.00","diferenciaIva":"79.00","diferenciaRenta":"34.00","totalAPagar":"113.00","numeroTribu":"SMOKE-0002","fechaPresentacion":"2027-04-10","fechaPago":"2027-04-10","cuentaPagoCodigo":"1.1.01.001","asientoCuotaId":7,"asientoPagoId":8,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
```
Asiento 7 (cuota, solo diferencia, 2027-04-10): DR 5.1.03.001 79 / CR 2.1.02.003 79; DR 5.4.01.001 34 / CR 2.1.02.004 34. Asiento 8 (pago): DR 2.1.02.003 79 / DR 2.1.02.004 34 / CR 1.1.01.001 113. Saldos:
```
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

### 8. Rectificativa 2 con diferencias de signo contrario (Review 1, criterios 18–19)
Se anula CPP-2027-00001 (13 %, API de CxP) y se registra la compra exenta CPP-2027-00005 de 50 000. IVA baja 560 → 160 y renta sube 296 → 875.
```
POST /api/cuentas-pagar/1/anular (SMK-001, 13 %)
{"success":true,"message":"Cuenta por pagar CPP-2027-00001 anulada","data":null}
HTTP 200
POST /api/cuentas-pagar SMK-005 2027-03-25 tarifa 01 (exenta) base 50000 iva 0
"numero":"CPP-2027-00005"
HTTP 200
```
Panel antes: hoy total 58340 / IVA 160 / renta 875, difiere=true, acciones=["RECTIFICAR"].
```
POST rectificar #2 (signos opuestos)
{"id":3,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"CALCULADA","totalComputable":"58340.00","cuotaIva":"160.00","renta":"875.00","cuotaTotal":"1035.00","diferenciaIva":"-400.00","diferenciaRenta":"579.00","totalAPagar":"179.00","numeroTribu":null,"fechaPresentacion":null,"fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":11,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 201
POST presentar R2
{"id":3,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"PRESENTADA","totalComputable":"58340.00","cuotaIva":"160.00","renta":"875.00","cuotaTotal":"1035.00","diferenciaIva":"-400.00","diferenciaRenta":"579.00","totalAPagar":"179.00","numeroTribu":"SMOKE-0003","fechaPresentacion":"2027-04-10","fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":11,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
GET panel (R2 PRESENTADA)
{"difiere": false, "acciones": ["PAGAR"], "saldoAFavor": null} {"id": 3, "tipo": "RECTIFICATIVA", "declaracionOriginalId": 1, "estado": "PRESENTADA", "totalComputable": "58340.00", "cuotaIva": "160.00", "renta": "875.00", "cuotaTotal": "1035.00", "diferenciaIva": "-400.00", "diferenciaRenta": "579.00", "totalAPagar": "179.00", "numeroTribu": "SMOKE-0003", "fechaPresentacion": "2027-04-10", "fechaPago": null, "cuentaPagoCodigo": null, "asientoCuotaId": 11, "asientoPagoId": null, "fechaCalculo": "2027-04-10T10:00:00", "redondeo": "COLONES", "motivoAnulacion": null}
POST pagar R2
{"id":3,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"PAGADA","totalComputable":"58340.00","cuotaIva":"160.00","renta":"875.00","cuotaTotal":"1035.00","diferenciaIva":"-400.00","diferenciaRenta":"579.00","totalAPagar":"179.00","numeroTribu":"SMOKE-0003","fechaPresentacion":"2027-04-10","fechaPago":"2027-04-10","cuentaPagoCodigo":"1.1.01.001","asientoCuotaId":11,"asientoPagoId":12,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 200
```
- diferenciaIva **−400**, diferenciaRenta **+579**, **totalAPagar = 179** (neto).
- Asiento 11 (cuota, diferencia): DR 2.1.02.003 400 / CR 5.1.03.001 400; DR 5.4.01.001 579 / CR 2.1.02.004 579.
- Asiento 12 (pago): **DR 2.1.02.004 579 / CR 2.1.02.003 400 / CR 1.1.01.001 179** (a caja solo el neto).
```
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
| id | numero        | fecha      | tipo                | estado        | codigo     | debe   | haber  |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
| 11 | ASI-2027-0011 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 | 400.00 |   0.00 |
| 11 | ASI-2027-0011 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.1.03.001 |   0.00 | 400.00 |
| 11 | ASI-2027-0011 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 5.4.01.001 | 579.00 |   0.00 |
| 11 | ASI-2027-0011 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 |   0.00 | 579.00 |
| 12 | ASI-2027-0012 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.003 |   0.00 | 400.00 |
| 12 | ASI-2027-0012 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 2.1.02.004 | 579.00 |   0.00 |
| 12 | ASI-2027-0012 | 2027-04-10 | AUTOMATICO_IMPUESTO | CONTABILIZADO | 1.1.01.001 |   0.00 | 179.00 |
+----+---------------+------------+---------------------+---------------+------------+--------+--------+
```
Saldos tras la declaración 3 (2.1.02.003 y 2.1.02.004 = 0.00; caja −1035 = 743 + 113 + 179):
```
+------------+--------+---------+--------------+
| codigo     | debe   | haber   | saldo_deudor |
+------------+--------+---------+--------------+
| 1.1.01.001 |   0.00 | 1035.00 |     -1035.00 |
| 2.1.02.003 | 960.00 |  960.00 |         0.00 |
| 2.1.02.004 | 875.00 |  875.00 |         0.00 |
| 5.1.03.001 | 560.00 |  400.00 |       160.00 |
| 5.4.01.001 | 875.00 |    0.00 |       875.00 |
+------------+--------+---------+--------------+
```

### 9. Rectificativa 3 con neto ≤ 0 (criterio 18/19)
Se anula la compra exenta (CPP-2027-00005): renta 875 → 125, IVA sin cambio.
```
POST /api/cuentas-pagar/5/anular (SMK-005, la exenta)
{"success":true,"message":"Cuenta por pagar CPP-2027-00005 anulada","data":null}
HTTP 200
POST rectificar #3 (neto negativo)
{"id":4,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"CALCULADA","totalComputable":"8340.00","cuotaIva":"160.00","renta":"125.00","cuotaTotal":"285.00","diferenciaIva":"0.00","diferenciaRenta":"-750.00","totalAPagar":"-750.00","numeroTribu":null,"fechaPresentacion":null,"fechaPago":null,"cuentaPagoCodigo":null,"asientoCuotaId":14,"asientoPagoId":null,"fechaCalculo":"2027-04-10T10:00:00","redondeo":"COLONES","motivoAnulacion":null}
HTTP 201
POST presentar R3
{"id":4,"tipo":"RECTIFICATIVA","declaracionOriginalId":1,"estado":"PRESENTADA","
HTTP 200
GET panel
{"difiere": false, "acciones": [], "saldoAFavor": {"iva": "0.00", "renta": "750.00", "neto": "750.00"}} {"id": 4, "tipo": "RECTIFICATIVA", "declaracionOriginalId": 1, "estado": "PRESENTADA", "totalComputable": "8340.00", "cuotaIva": "160.00", "renta": "125.00", "cuotaTotal": "285.00", "diferenciaIva": "0.00", "diferenciaRenta": "-750.00", "totalAPagar": "-750.00", "numeroTribu": "SMOKE-0004", "fechaPresentacion": "2027-04-10", "fechaPago": null, "cuentaPagoCodigo": null, "asientoCuotaId": 14, "asientoPagoId": null, "fechaCalculo": "2027-04-10T10:00:00", "redondeo": "COLONES", "motivoAnulacion": null}
POST pagar R3 (409 esperado)
{"error":"CONFLICTO","message":"La declaración no tiene monto por pagar (el total neto es cero o a favor); el saldo a favor se compensa fuera del ERP"}
HTTP 409
```
Asiento 14 (cuota): DR 2.1.02.004 750 / CR 5.4.01.001 750. Pagar → **409** «La declaración no tiene monto por pagar…»; queda PRESENTADA; el panel muestra `saldoAFavor = {iva 0.00, renta 750.00, neto 750.00}` y sin acciones. El saldo deudor de 750 queda en 2.1.02.004 (sin compensación automática):
```
+------------+---------+---------+--------------+
| codigo     | debe    | haber   | saldo_deudor |
+------------+---------+---------+--------------+
| 1.1.01.001 |    0.00 | 1035.00 |     -1035.00 |
| 2.1.02.003 |  960.00 |  960.00 |         0.00 |
| 2.1.02.004 | 1625.00 |  875.00 |       750.00 |
| 5.1.03.001 |  560.00 |  400.00 |       160.00 |
| 5.4.01.001 |  875.00 |  750.00 |       125.00 |
+------------+---------+---------+--------------+
```

### 10. Reportes
```
Reportes
GET /contabilidad/reportes/estado-resultados?fechaInicio=2027-01-01&fechaFin=2027-04-30 200
5.1.03.001 Cuota del régimen simplificado (IVA) ₡160.00
5.4.01.001 Impuesto sobre la renta (régimen simplificado) ₡125.00
GET /contabilidad/d105 200
```
El Estado de Resultados refleja el neto acumulado final (IVA 160 = 481+79−400; renta 125 = 262+34+579−750).

## Desviaciones / observaciones
- Ningún fallo de la implementación. Diferencias de procedimiento: usuario ADMIN por defecto del jar de `prod` (borrado, ver arriba).
- No se ejercieron en el smoke: recalcular, anular declaración, modo CENTIMOS (cubiertos por pruebas automáticas).

## Docker antes y después

Antes y después idénticos (`docker ps -a --format '{{.Names}}'` y `docker volume ls -q`):
```
unifi-network-application unifi-db redis rabbitmq mongo-express mongodb omarchy-windows pgadmin postgres 
42b8c43865d78962043e6d669da50d13ec39806c1a3ef6bc0436ea446abb4df5 api_redis-data e42349ab7383632e700a07da9350f1853699a7da410da8f1161a97e3b8d421a6 mongodb_mongodb_data postgres_pgadmin_data postgres_postgres_data rabbitmq_rabbitmq_data redis_redis_data 
```
Contenedor `t072-mysql` eliminado por su nombre exacto; app detenida; temporal propio borrado.
