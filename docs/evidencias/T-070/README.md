# T-070 — Evidencia del smoke (criterio 18)

Verificación de la pantalla `/contabilidad/d105`, la pantalla de parámetros y las exportaciones del D-105, siguiendo el
«Protocolo de verificación» de `CLAUDE.md`.

## Entorno (aislado)

- Copia sin secretos: `git archive HEAD | tar -x` en un directorio temporal, más solo los archivos de la tarea
  (`git status --porcelain`, sin `docs/referencias/` ni `.env*`). Jar construido con `./mvnw -q -DskipTests package`.
- MySQL: contenedor `t070-mysql` (`mysql:8`), `--tmpfs /var/lib/mysql`, `--default-time-zone=America/Costa_Rica`,
  `127.0.0.1:33370`. Eliminado al terminar con `docker rm -f t070-mysql`; la lista de contenedores y volúmenes quedó igual a la inicial.
- App: `env -i`, `TZ=America/Costa_Rica`, `APP_SCHEDULING_ENABLED=false`, `TIPO_CAMBIO_SYNC_ENABLED=false`,
  `-Djdk.net.hosts.file` con solo localhost, directorios temporales propios, `HACIENDA_CRYPTO_KEY` aleatoria,
  `SPRING_PROFILES_ACTIVE=smoke` y `APP_CLOCK_FIXED=2027-02-15T12:00:00` (reloj fijo solo del smoke).
- Esquema: no hay volcado en el repositorio y las migraciones no parten de una base vacía. Se generó el esquema base con
  Hibernate (`ddl-auto=create`, Flyway apagado), se borraron las tablas `parametro_rts*` y se arrancó con
  `SPRING_FLYWAY_BASELINE_VERSION=67`: Flyway aplicó **V68 sobre MySQL** («Successfully applied 1 migration … now at version v68»).
  La V68 no inserta ningún tramo ni factor. Los permisos `REPORTE_D105_VER` y `REGIMEN_PARAMETROS_RTS_GESTIONAR` quedaron asignados al rol ADMIN.
- Datos mínimos por SQL en la base desechable: cuentas 1.1.01.001, 1.1.05.001, 2.1.01.001, 5.3.01.001, 5.3.01.002, 5.1.01.001, los tres
  parámetros contables de CxP y la fila de configuración de facturación. Admin de bootstrap por variables de entorno (valores desechables).

## Pasos

1. Sin parámetros: `GET /contabilidad/d105?modo=trimestral&anio=2026&trimestre=4` (y el mensual de febrero 2027) muestra
   «Faltan los parámetros del D-105 para este período», enlace a `/configuracion?tab=parametros-rts` y ninguna cifra; la exportación responde 409
   (`sin-parametros.txt`).
2. Régimen: `POST /api/regimen-tributario` tramo SIMPLIFICADO desde 2027-01-01. Prorrata del IVA 2027 = 100 % (`POST /api/prorrata-iva`).
3. Parámetros por la API de la pantalla (`POST /api/d105/parametros`): desde 2027-01-01, base con IVA, cuenta raíz 5.3.01, renta 0,010,
   CAT_13 0,020; CAT_2 0,0033; CAT_1 0,00125; CAT_4 0,0100; EXENTAS 0,0020; PROVEEDOR_RTS 0,0030 (valores de referencia/prueba, no semilla).
   Reglas observadas: sin un factor responde 400 («Falta el factor de la categoría CAT_4»); CAT_4 igual a CAT_13 sin confirmar, 400; repetir `vigenteDesde`,
   409; editar o borrar el tramo que ya empezó, 409 («Un tramo que ya empezó no se edita ni se borra; se corrige con uno nuevo»).
4. Proveedor (`POST /api/proveedores`) y cuatro compras de contado por `POST /api/compras/contado` (el endpoint del formulario; efectivo,
   IVA NO_ACREDITABLE como exige el régimen simplificado):

   | CxP | Fecha comprobante | Cuenta | Tarifa | Base | IVA |
   |---|---|---|---|---|---|
   | CPP-2027-00001 | 2027-02-10 | 5.3.01.001 | 08 (13 %) | 100.000,00 | 13.000,00 |
   | CPP-2027-00002 | 2027-02-12 | 5.3.01.002 | 02 (1 %) | 50.000,00 | 500,00 |
   | CPP-2027-00003 | 2027-01-20 | 5.3.01.001 | 08 (13 %) | 200.000,00 | 26.000,00 |
   | CPP-2027-00004 | 2027-02-14 | 5.1.01.001 | 08 (13 %) | 10.000,00 | 1.300,00 |

   Las dos primeras son las del mes (febrero); la tercera solo entra en el trimestre; la cuarta va a una cuenta fuera de 5.3.01.
5. Un asiento MANUAL contabilizado (SQL, 2027-02-20) con débito de 5.000,00 a 5.3.01.001, para ver la conciliación con diferencia.
6. `GET /contabilidad/d105?modo=mensual&anio=2027&mes=2` (`mensual.txt`), `GET /contabilidad/d105?modo=trimestral&anio=2027&trimestre=1`
   (`trimestral.txt`; sin parámetros el trimestre es el del reloj, el mismo) y las exportaciones
   `GET /contabilidad/d105/exportar/{excel|csv|pdf}` con los mismos parámetros (`mensual.*`, `trimestral.*`).

## Resultados

Mensual (febrero 2027), 163.500,00 computable:

| Categoría | Líneas | Monto computable | Factor | Cuota |
|---|---|---|---|---|
| 13 % | 1 | 113.000,00 | 0,020000 | 2.260,00 |
| 1 % | 1 | 50.500,00 | 0,001250 | 63,13 |
| Otras (2 %, 4 %, exentas, RTS) | 0 | 0,00 | — | 0,00 |

Cuota de IVA 2.323,13; renta (0,010 × 163.500,00) 1.635,00; cuota total 3.958,13; **redondeada 3.958**. La línea de la CxP 4 (cuenta 5.1.01.001) sale
«Excluida: Cuenta fuera de las cuentas de compra». Estado COMPLETO, 0 días excluidos, 0 borradores, recordatorio P-133/P-135 presente.

Trimestral (T1 2027), 389.500,00 computable: 13 % = 339.000,00 (2 líneas) → 6.780,00; 1 % = 50.500,00 → 63,13; cuota de IVA 6.843,13;
renta 3.895,00; cuota total 10.738,13; **redondeada 10.738**.

Conciliación (ambas vistas): el detalle incluido cuadra con el resumen por categoría (diferencia 0,00 en las seis categorías). Detalle por cuenta
frente a débitos del mayor: 5.3.01.001 → detalle 113.000,00 (mensual) y mayor 118.000,00, diferencia 5.000,00; 5.3.01.002 → 50.500,00 y 50.500,00. La diferencia
queda explicada en la lista «Asientos que no son de compra automática»: ASI-2027-0100, MANUAL, 2027-02-20, 5.000,00. La pantalla indica qué monto se compara
(monto computable en colones de las líneas incluidas) y la nota de fechas por corrimiento al primer período abierto (ADR-079).

Exportaciones: el Excel tiene las hojas «Resumen» y «Detalle»; el CSV (columnas fijas, `TIPO` = RESUMEN/TOTAL/DETALLE) trae los mismos totales que la pantalla
(`CUOTA_REDONDEADA` 3958.00 mensual); el PDF es válido. Una línea excluida sale con el monto computable vacío. Un trimestre inválido responde 400 y un formato
desconocido 404.

La comparación con `gastos_entradas` (modo mensual) es solo del navegador; su lógica está cubierta por `src/test/js/d105.test.mjs`. El navegador
no se usó en este smoke: se verificó el HTML servido (presencia de la tarjeta, del campo y del total de compras incluidas, 163.500,00, en `data-total`).

## Notas

- El nombre de la cuenta 5.3.01.001 se cargó por SQL sin cuidar el juego de caracteres; el texto de las evidencias lo normaliza.
- Los asientos de pago de las compras de contado no tocan las cuentas 5.3.01 ni 5.1.01.
