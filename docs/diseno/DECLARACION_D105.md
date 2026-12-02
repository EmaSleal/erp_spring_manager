# Diseño: declaración D-105, cuentas y asiento de la cuota

Estado: **borrador para revisión** (2026-12-01). Concreta ADR-075 §3 sobre lo construido en T-070 (cálculo en
`modules/d105`). Resuelve el resto de P-131 y P-145. Base: informe `.project/docs/informe-P-131-reporte-d105.md` §3.

## 1. Problema que resuelve

T-070 calcula la cuota, pero no la registra: no hay pasivo, gasto ni rastro de lo presentado en TRIBU-CR. Falta:
- congelar lo que se declaró;
- reconocer el gasto y la deuda en el trimestre que corresponde (devengo, ADR-014);
- registrar el pago;
- corregir un trimestre ya presentado sin reescribir la historia (NIC 8);
- impedir que un cambio posterior de parámetros altere en silencio un trimestre declarado (P-145).

## 2. Ciclo de vida

```
            calcular+contabilizar          presentar               pagar
 (nada) ──────────────────────────► CALCULADA ─────────► PRESENTADA ─────► PAGADA
                                       │  ▲
                        recalcular     │  │ (solo con el último mes del trimestre abierto)
                        (revierte y    └──┘
                         rehace asiento)

 PRESENTADA/PAGADA ──rectificar──► nueva declaración RECTIFICATIVA (misma secuencia de estados)
```

| Acción | Qué hace | Condición |
|---|---|---|
| **Calcular y contabilizar** | Congela el resultado de `D105CalculoService` para el trimestre y genera el asiento de la cuota con fecha del último día del trimestre. | Resultado no INCOMPLETO; trimestre terminado; último mes del trimestre **abierto**; no existe otra declaración ORIGINAL activa del trimestre. |
| **Recalcular** | Revierte el asiento (reversión con motivo, ADR-079) y repite el cálculo. Para cuando entra una factura tardía antes de presentar. | Estado CALCULADA; último mes abierto. |
| **Presentar** | Registra número de declaración de TRIBU-CR y fecha de presentación. Desde aquí los totales quedan fijos. | Estado CALCULADA. Si el recálculo de hoy difiere del congelado, se exige recalcular antes. |
| **Pagar** | Registra fecha, cuenta de origen (banco o Caja General) y genera el asiento de pago. | Estado PRESENTADA; periodo de la fecha de pago abierto. |
| **Anular** | Solo CALCULADA: revierte el asiento y libera el trimestre. | Último mes abierto. |
| **Rectificar** | Crea una declaración RECTIFICATIVA ligada a la original con el cálculo de hoy y un asiento **solo por la diferencia**. | Original PRESENTADA o PAGADA. |

## 3. Integración con el cierre mensual (ADR-079) — punto clave

El asiento se fecha el último día del trimestre (31-03, 30-06, 30-09, 31-12), pero el D-105 se presenta hasta el 15 del
mes siguiente. Si marzo se cierra antes de contabilizar la cuota, el asiento ya no se puede registrar.

**Regla propuesta:** el cierre de marzo, junio, setiembre y diciembre se **bloquea** mientras no exista una declaración
del trimestre en CALCULADA o posterior, si el trimestre tuvo días en régimen SIMPLIFICADO. El mensaje dice qué hacer
(«Calcule y contabilice el D-105 del trimestre antes de cerrar»). Así el orden correcto queda impuesto por el sistema y
no por la memoria del usuario. Diciembre de 2027 cubre además el cierre anual (ADR-080).

Excepción: una casilla «cerrar sin D-105» con motivo obligatorio, auditada, para un trimestre sin compras o un caso
que el contador indique.

## 4. Asientos

Tipo nuevo `AUTOMATICO_IMPUESTO` (ampliación del ENUM como en V47). No se ofrece en el selector de asientos manuales (P-037 §3).

**Cuota** (fecha: último día del trimestre):
```
DR 5.1.03.001  cuota IVA del trimestre
DR 5.4.01.001  renta del trimestre
CR 2.1.02.003  total a pagar
```
**Redondeo:** el total del asiento es la cuota **redondeada a colones**, que es lo que se declara y se paga. La
diferencia de redondeo (< ₡1) se aplica a la línea de cuota IVA. Así el pago salda el pasivo exacto.

**Pago** (fecha del pago): `DR 2.1.02.003 / CR banco o 1.1.01.001 Caja General`.
Multas e intereses por pago tardío: fuera de alcance; asiento manual.

**Rectificativa** (fecha: la de la rectificación, primer periodo abierto): solo la diferencia, con signo.
Si la rectificativa reduce la cuota y la original ya se pagó, el saldo deudor de 2.1.02.003 queda como saldo a favor
visible en el balance; su compensación o devolución se registra a mano.

## 5. Cuentas nuevas

| Código | Nombre | Tipo | Hoja | Clave `parametros_contables` |
|---|---|---|---|---|
| 2.1.02.003 | Impuesto de tributación simplificada por pagar | PASIVO / ACREEDORA | sí | `RTS_CUOTA_POR_PAGAR` |
| 5.1.03 | Impuestos y tributos | EGRESO | no | — |
| 5.1.03.001 | Cuota del régimen simplificado (IVA) | EGRESO / DEUDORA | sí | `RTS_GASTO_CUOTA_IVA` |
| 5.4 / 5.4.01 | Impuesto sobre la renta | EGRESO | no | — |
| 5.4.01.001 | Impuesto sobre la renta (régimen simplificado) | EGRESO / DEUDORA | sí | `RTS_GASTO_RENTA` |

- Migración con `INSERT … WHERE NOT EXISTS`. **Si un código ya existe con otro nombre o tipo, la migración falla** con
  un mensaje claro: las pruebas usan `5.1.03.001` como «Servicios» y producción pudo tener cuentas creadas a mano.
  Antes de desplegar se verifica el catálogo de producción con un SELECT de solo códigos y nombres (con autorización).
- Si el contador no quiere separar la renta, las dos claves apuntan a la misma cuenta; no cambia el código.

## 6. Modelo

`declaracion_rts`: id, año, trimestre, tipo (`ORIGINAL`/`RECTIFICATIVA`), `declaracion_original_id`, estado
(`CALCULADA`/`PRESENTADA`/`PAGADA`/`ANULADA`), `parametro_rts_id` (tramo aplicado), totales congelados (computable,
cuota IVA, renta, total, total redondeado), número TRIBU-CR, fecha de presentación, fecha de pago, cuenta de pago,
`asiento_cuota_id`, `asiento_pago_id`, auditoría.
`declaracion_rts_categoria`: una fila por categoría (líneas, base, IVA, computable, factor, cuota).
`declaracion_rts_linea`: id de la línea de CxP, monto computable, categoría e inclusión, para saber después qué entró.

Índice único parcial: una sola ORIGINAL no ANULADA por año y trimestre (en MySQL, columna generada + índice único).

## 7. Bloqueos y avisos (P-145)

1. **Parámetros:** no se puede crear ni corregir un tramo de `parametro_rts` si cambiaría el tramo aplicado a un trimestre
   con declaración PRESENTADA o PAGADA (el tramo vigente en «hasta» de ese trimestre). El mensaje indica que se requiere una
   rectificativa. Trimestres en CALCULADA: se permite, y la pantalla avisa que hay que recalcular.
2. **Cambios en CxP:** `/contabilidad/d105` compara el cálculo de hoy con lo congelado y lista las líneas nuevas, anuladas o
   cambiadas desde la presentación (gracias a `declaracion_rts_linea`). Ofrece «Rectificar».
3. **Borradores:** no se puede contabilizar con borradores de compra PENDIENTES en el trimestre sin confirmar el aviso
   (casilla con motivo), porque probablemente falten compras.

## 8. Pantalla

En `/contabilidad/d105`, modo trimestral, un panel «Declaración» con el estado, las acciones válidas según §2, los
totales congelados frente a los de hoy y los enlaces a los asientos. Permiso nuevo `D105_DECLARAR` para las acciones; ver
sigue con `REPORTE_D105_VER`. El paquete contable (ADR-082) del último mes del trimestre incluye el resumen de la
declaración (opcional en la tarea, recomendado).

## 9. Fuera de alcance

Presentar en TRIBU-CR desde el ERP (no hay API pública); multas e intereses; compensación de saldos a favor; nota de
crédito de proveedor (P-135); el tope anual (ADR-072).

## 10. Preguntas abiertas

1. **Contador:** ¿la renta del D-105 se registra en una cuenta aparte (5.4.01.001) o junto con la cuota IVA?
2. **Contador:** ¿el gasto se reconoce con la cuota redondeada a colones (recomendado) o con la exacta y la diferencia aparte?
3. **Usuario:** ¿el pago sale normalmente de banco o de Caja General? (define el valor por defecto de la pantalla).
4. **Usuario:** ¿se acepta el bloqueo del cierre mensual del §3?


## Adenda 2026-12-01 — respuestas a §10 (prevalece sobre §4, §5 y §7.1 donde difieran)

**1. Renta separada, también en el pasivo.**
- La cuota de IVA del RTS es un gasto de operación (5.1.03.001). La cuota de renta es impuesto sobre la renta del periodo y se presenta después de la utilidad antes de impuestos (5.4.01.001). Juntarlas subestima la utilidad operativa y oculta cuánto se pagó de renta.
- El pasivo también se separa:

| Código | Nombre | Clave |
|---|---|---|
| 2.1.02.003 | IVA del régimen simplificado por pagar | `RTS_IVA_POR_PAGAR` |
| 2.1.02.004 | Impuesto sobre la renta del régimen simplificado por pagar | `RTS_RENTA_POR_PAGAR` |

  Asiento de la cuota: `DR 5.1.03.001 / CR 2.1.02.003` por el IVA y `DR 5.4.01.001 / CR 2.1.02.004` por la renta, en un mismo asiento. El pago (un solo movimiento de dinero) debita las dos cuentas de pasivo. Una rectificativa genera la diferencia de cada impuesto por separado.
- **Grupo 5.4:** se usa 5.4 «Impuesto sobre la renta» con 5.4.01.001 como subcuenta solo si 5.4 está libre. La tarea lo verifica en las migraciones y, con autorización, en el catálogo de producción (SELECT de código, nombre y tipo). Lo mismo para 2.1.02.004 y 5.1.03/5.1.03.001. Si alguno está ocupado, la migración falla y se elige otro código antes de seguir.
- Nota NIC 12 / sección 29 de la NIIF para PYMES: la renta del RTS se calcula sobre compras, no sobre utilidades, y un criterio estricto podría presentarla como gasto de operación. Con la cuenta separada esa decisión queda en la presentación de los estados financieros y no en el registro.

**2. El asiento registra exactamente el monto declarado y pagado.**
- El cálculo usa **precisión completa** por categoría (computable × factor) y el sistema guarda ese detalle sin redondear (`declaracion_rts_categoria`).
- Se redondea **una sola vez**, en el total de cada impuesto (cuota IVA y renta por separado), como en el formulario. Nunca por línea ni por categoría.
- **Cambio en T-070:** hoy la cuota se redondea a 2 decimales por categoría y la cuota total a colones. Se reemplaza por: cuota IVA = redondeo(Σ categorías a precisión completa); renta = redondeo(factor × computable); total = cuota IVA + renta (ya redondeadas). Los montos por línea en CRC siguen a 2 decimales (son montos de comprobante).
- La regla de redondeo es un **parámetro del tramo** (`redondeo`: `COLONES` o `CENTIMOS`), sin valor por defecto. En el primer trimestre se verifica en TRIBU-CR si el formulario acepta decimales (P-149); si los acepta, el tramo usa `CENTIMOS` y no se redondea a colones.
- La diferencia entre el cálculo exacto y el declarado no lleva asiento propio: el gasto es el monto que se paga.

**3. Pago:** cuenta de origen por defecto **1.1.01.001 Caja General**, editable (banco).

**4. Bloqueo del cierre mensual (§3):** aceptado tal como está.
