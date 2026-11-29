# Períodos contables y carga inicial V65 (T-064, ADR-079)

Procedimiento posterior al despliegue de la migración `V65__periodos_contables.sql`.

La migración crea las tablas `periodos_contables`, `periodos_contables_foto` y `periodos_contables_historial`, las columnas de trazabilidad en `asientos_contables` y los permisos críticos `CONTABILIDAD_PERIODO_CERRAR` y `CONTABILIDAD_PERIODO_REABRIR` para `ADMIN`. Además intenta cerrar automáticamente **setiembre 2026 (`2026-09`)** y **octubre 2026 (`2026-10`)** solo si cumplen las prevalidaciones de ADR-079 §5 y §7.

> **Importante:** si alguna prevalidación falla, Flyway **no aborta** el despliegue y la migración finaliza como aplicada, dejando los meses afectados sin cerrar. Por eso es obligatorio ejecutar la verificación de la sección 1 inmediatamente después de desplegar.

---

## 1. Verificación posterior a V65 (obligatoria)

Ejecutar sobre la base de producción tras el arranque con `V65` aplicada:

```sql
-- 1. Estado de los períodos cerrados
SELECT anio, mes, estado, cerrado_por, fecha_cierre,
       total_debe_cierre, total_haber_cierre, cantidad_asientos_cierre
FROM periodos_contables
WHERE anio = 2026 AND mes IN (9, 10)
ORDER BY anio, mes;

-- 2. Historial de cierre inicial
SELECT p.anio, p.mes, h.accion, h.usuario_nombre, h.fecha_hora, h.motivo,
       h.total_debe, h.total_haber, h.cantidad_asientos
FROM periodos_contables_historial h
JOIN periodos_contables p ON p.id = h.periodo_id
WHERE p.anio = 2026 AND p.mes IN (9, 10)
ORDER BY p.anio, p.mes, h.id;
```

### Resultado esperado

1. `periodos_contables` devuelve **2 filas**: `2026-09` y `2026-10`, ambas con `estado = 'CERRADO'` y `total_debe_cierre = total_haber_cierre`.
2. `periodos_contables_historial` devuelve **2 filas**: una para `2026-09` y otra para `2026-10`, ambas con `accion = 'CIERRE'`, `usuario_nombre = 'sistema'` y `motivo = 'Carga inicial ADR-079'`.

Si se cumple, no se requiere ninguna acción adicional (noviembre 2026 queda `ABIERTO` para cerrarse tras su declaración).

---

## 2. Diagnóstico si no se cerraron `2026-09` y/o `2026-10`

Si falta cualquiera de los dos meses en `periodos_contables` (o ambos están ausentes), ejecutar las siguientes consultas de diagnóstico para identificar exactamente qué condición de `V65` bloqueó el cierre:

### 2.1 Asientos anteriores a setiembre de 2026 (p. ej. agosto de 2026)

```sql
SELECT YEAR(fecha) AS anio, MONTH(fecha) AS mes, estado, COUNT(*) AS cantidad
FROM asientos_contables
WHERE fecha < '2026-09-01'
GROUP BY YEAR(fecha), MONTH(fecha), estado
ORDER BY anio, mes, estado;
```

**Comportamiento ante este escenario:** si existe al menos un asiento (incluso `CONTABILIZADO` y cuadrado) en agosto de 2026 o un mes anterior, la regla de cierre secuencial (ADR-079 §1b) impide que `V65` cierre setiembre (`NOT EXISTS` de asientos `< 2026-09-01`) y, en cascada, tampoco cierra octubre (que exige setiembre cerrado). **Ningún mes queda cerrado** (0 filas en `periodos_contables`, `periodos_contables_foto` y `periodos_contables_historial`), aunque las tablas y permisos sí quedan creados.

### 2.2 Asientos en estado `BORRADOR` en setiembre u octubre de 2026

```sql
SELECT id, numero, fecha, estado, concepto
FROM asientos_contables
WHERE estado = 'BORRADOR'
  AND fecha BETWEEN '2026-09-01' AND '2026-10-31'
ORDER BY fecha, id;
```

### 2.3 Notas de crédito/débito `EN_TRAMITE` en setiembre u octubre de 2026

```sql
SELECT id, codigo_referencia, estado, fecha_emision, fecha_contable
FROM nota_factura
WHERE estado = 'EN_TRAMITE'
  AND fecha_contable BETWEEN '2026-09-01' AND '2026-10-31'
ORDER BY fecha_contable, id;
```

### 2.4 Balance de comprobación descuadrado en setiembre u octubre de 2026

```sql
SELECT YEAR(a.fecha) AS anio,
       MONTH(a.fecha) AS mes,
       COALESCE(SUM(d.debe), 0.00) AS total_debe,
       COALESCE(SUM(d.haber), 0.00) AS total_haber,
       COALESCE(SUM(d.debe), 0.00) - COALESCE(SUM(d.haber), 0.00) AS diferencia
FROM detalles_asiento d
JOIN asientos_contables a ON a.id = d.asiento_id
WHERE a.estado = 'CONTABILIZADO'
  AND a.fecha BETWEEN '2026-09-01' AND '2026-10-31'
GROUP BY YEAR(a.fecha), MONTH(a.fecha)
ORDER BY anio, mes;
```

### 2.5 Facturas históricas previas a noviembre de 2026 (guardia de bases vacías)

```sql
SELECT COUNT(*) AS facturas_previas_nov_2026
FROM factura
WHERE create_date < '2026-11-01';
```

Si devuelve `0`, `V65` asumió una base nueva/de pruebas y omitió la carga inicial intencionalmente.

---

## 3. Procedimiento de resolución

No insertar filas manualmente en `periodos_contables`: el cierre debe pasar por `/contabilidad/periodos` para que se validen todas las reglas y se generen la foto de saldos y el historial de auditoría.

1. **Si hubo asientos `CONTABILIZADO` anteriores a setiembre de 2026 (p. ej. agosto 2026):**
   - Revisar con el contador o el responsable contable si esos asientos corresponden a operación real de ese mes o a una fecha digitada por error.
   - Si corresponden a operación real: ingresar con un usuario `ADMIN` (con permiso `CONTABILIDAD_PERIODO_CERRAR`) a `/contabilidad/periodos` y cerrar secuencialmente desde el mes más antiguo con asientos (p. ej. `08-2026`), luego `09-2026` y por último `10-2026`.
   - Si requieren corrección previa antes de cerrar: documentar la causa y los IDs de los asientos en la bitácora del despliegue / memoria del proyecto y no cerrar hasta resolverlos.
2. **Si hubo asientos `BORRADOR`, notas `EN_TRAMITE` o balance descuadrado:**
   - Borradores: contabilizarlos o eliminarlos según corresponda.
   - Notas `EN_TRAMITE`: esperar la resolución de Hacienda o consultar su estado desde `/facturas/notas-credito`.
   - Balance descuadrado: investigar y corregir el asiento origen antes de cerrar.
   - Una vez limpia la causa, cerrar `09-2026` y luego `10-2026` desde `/contabilidad/periodos`. Si no se puede resolver en el momento del despliegue, documentar la causa exacta (con el resultado de las consultas de la sección 2) y dejar pendiente el cierre.
3. **Confirmación final:** volver a ejecutar las consultas de la sección 1 y confirmar que `2026-09` y `2026-10` figuran `CERRADO` con su fila correspondiente en `periodos_contables_historial` y `periodos_contables_foto`.
