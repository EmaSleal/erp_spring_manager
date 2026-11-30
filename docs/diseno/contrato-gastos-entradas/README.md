# Ejemplos del contrato gastos_entradas v1

Ejemplos compartidos del contrato [`CONTRATO_INTEGRACION_GASTOS_ENTRADAS.md`](../CONTRATO_INTEGRACION_GASTOS_ENTRADAS.md)
(§6, ADR-085). El ERP los envía a `POST /api/integraciones/gastos/compras` en `CompraGastosContratoIT` y compara la respuesta;
el bot genera su JSON desde lecturas falsas y lo compara contra los mismos `*.json`.

| Ejemplo | Qué muestra | Respuesta |
|---|---|---|
| `registrada.json` | Todo completo y las sumas cuadran | 201 `REGISTRADA` |
| `borrador-sin-identificacion.json` | `proveedor.identificacion` null (sin clave) | 201 `BORRADOR` `[SIN_IDENTIFICACION]` |
| `borrador-linea-sin-tarifa.json` | Una línea con `tarifa_codigo` null | 201 `BORRADOR` `[LINEA_SIN_TARIFA]` |
| `clave-no-coincide.json` | La fecha de la clave (19-11-26) no es `comprobante.fecha` | 201 `BORRADOR` `[CLAVE_NO_COINCIDE]` |
| `borrador-regla-erp.json` | Pasa las reglas del contrato, pero la fecha (2099-11-20) es futura y el ERP no la registra | 201 `BORRADOR` `[REGLA_ERP]` |
| `invalido.json` | Versión, formatos, moneda y montos inválidos | 400 con la lista de errores |

## Formato de las respuestas esperadas (`*.respuesta.json`)

```json
{ "status": 201, "cuerpo": { "estado": "REGISTRADA", "cuenta_por_pagar": "CPP-*", "id": "*", "motivos": [] } }
```

- `status`: código HTTP esperado.
- `cuerpo`: cuerpo JSON esperado, comparado campo a campo. Un texto `"*"` acepta cualquier valor no nulo; un texto que
  termina en `*` (por ejemplo `"CPP-*"`) acepta cualquier texto con ese prefijo. Así la comparación no depende de números de
  CxP ni de ids concretos.
- Los motivos van en el orden de la lista cerrada del contrato (§5).

## Reglas que fijan los ejemplos

- Las sumas: `subtotal − descuento + iva = total` y, con líneas, Σ `base` = `subtotal − descuento`, Σ `iva` = `iva` y
  Σ `total` = `total`, con tolerancia de ±0,05. El `base` de cada línea es la base imponible, ya neta del descuento.
- La clave: posiciones 4–9 = fecha (DDMMAA), 10–21 = cédula del emisor con ceros de relleno, 22–41 = consecutivo.
- Las fechas de los ejemplos son de noviembre de 2026 (no futuras: el ERP no registra comprobantes con fecha futura), salvo
  `borrador-regla-erp.json`, que usa 2099 justamente para que una regla del ERP la rechace.
- `REGLA_ERP`: la compra cumple el contrato pero una regla del ERP la rechaza (fecha futura, tratamiento de IVA no fijado,
  régimen sin tramo...). El texto de la regla queda en la observación del borrador en el ERP y **no** viaja en la respuesta.
- Ningún `BORRADOR` responde con `motivos` vacíos.
- Un reintento con el mismo `origen_id` devuelve el mismo cuerpo con 200.
