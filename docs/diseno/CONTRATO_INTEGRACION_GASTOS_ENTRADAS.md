# Contrato de integración: bot gastos_entradas → ERP (compras de contado)

Versión del contrato: **1** (borrador, 2026-11-30). Concreta ADR-077 §3–4 y P-133.
Fuente de verdad del contrato: este archivo. El proyecto gastos_entradas lo referencia por ruta
(`/home/mano-pc/Projects/erp_spring_manager/docs/diseno/CONTRATO_INTEGRACION_GASTOS_ENTRADAS.md`) y no mantiene copia.
Cualquier cambio de campos sube la versión y se acuerda en los dos proyectos.

## 1. Alcance

- Solo el grupo **MONRACHEM** (cuenta 2). El bot nunca envía al ERP lo del grupo CASA.
- Solo facturas de **compra** confirmadas por el autor con «Guardar» (ADR-009 de gastos_entradas).
- Solo **CRC** en la versión 1. Las facturas en USD siguen rechazándose en el bot.
- El txt/xlsx de gastos_entradas se sigue escribiendo igual; el envío al ERP es adicional.

## 2. Transporte y autenticación

- `POST {ERP_BASE_URL}/api/integraciones/gastos/compras`, `multipart/form-data` con dos partes:
  - `datos`: JSON (sección 3), `Content-Type: application/json`;
  - `archivo`: la foto de la factura (JPEG/PNG/WebP, máx. 10 MB). Se guarda junto a la CxP o al borrador (conservación de 5 años, ADR-077 §2).
- Cabecera `Authorization: Bearer <token>`.
  - El ERP guarda solo el hash (SHA-256) del token, ligado a un usuario técnico con el único permiso `INTEGRACION_GASTOS_COMPRAS_CREAR`.
  - El token es válido solo en esta ruta; la ruta queda fuera de CSRF y de la sesión web.
  - El token vive solo en variables de entorno: `ERP_GASTOS_TOKEN` en el bot (`/srv/gastos/gastos-bot.env`) y su hash en la configuración del ERP. Nunca en repositorios, logs ni memoria.
- Restricción de origen: ver P-146 (el ERP está detrás de Cloudflare; la IP de origen llega en `CF-Connecting-IP` y la del servidor del bot puede no ser fija).
- Tiempo de espera del cliente: 30 s.

## 3. Cuerpo `datos` (versión 1)

```json
{
  "version": 1,
  "origen_id": "3EB0A1B2C3D4E5F6",
  "recibido_en": "2027-01-08T14:32:10-06:00",
  "comprobante": {
    "clave": "50608012700310123456700100001010000012345110000001",
    "consecutivo": "00100001010000012345",
    "fecha": "2027-01-08",
    "moneda": "CRC"
  },
  "proveedor": {
    "identificacion": "3101234567",
    "nombre": "Distribuidora Ejemplo S.A."
  },
  "totales": { "subtotal": "69103.15", "descuento": "0.00", "iva": "8983.41", "total": "78086.55" },
  "lineas": [
    { "descripcion": "Azúcar 2 kg", "tarifa_codigo": "08", "base": "50000.00", "iva": "6500.00", "total": "56500.00" },
    { "descripcion": "Arroz 99 %", "tarifa_codigo": "02", "base": "19103.15", "iva": "191.03", "total": "19294.18" }
  ],
  "lectura": {
    "modelo": "gpt-4.1-mini",
    "suma_verificada": true,
    "lineas_verificadas": false,
    "identificacion_desde_clave": true
  }
}
```

Reglas de formato:
- Montos como **cadenas decimales** con punto y 2 decimales (nunca float).
- `fecha`: ISO `YYYY-MM-DD` o `null`. `recibido_en`: **obligatorio**, ISO-8601 con desplazamiento (hora en que el bot recibió
  el mensaje; sin él → 400).
- `origen_id`: id del mensaje de WhatsApp; obligatorio.
- `clave`: 50 dígitos o `null`; `consecutivo`: 20 dígitos o `null`.
- `proveedor.identificacion`: solo dígitos, sin ceros a la izquierda de relleno, o `null`. `proveedor.nombre`: obligatorio.
- `lineas`: puede venir vacía. `tarifa_codigo`: CodigoTarifaIVA v4.4 (`01`…`11`) o `null`.
- `lectura.*`: lo que el bot verificó; el ERP no confía en estas marcas, recalcula.

## 4. Comportamiento del ERP

Validación propia (no se confía en el bot):
1. Esquema: campos obligatorios, formatos, `version` soportada. Si falla → **400** (error definitivo).
2. Si llegan `clave` e `identificacion`, la cédula de la clave (posiciones 10–21, sin ceros de relleno) debe coincidir; la fecha de la clave (posiciones 4–9, DDMMAA) debe coincidir con `fecha`.
3. Suma: `subtotal − descuento + iva = total` (±0,05) y, si hay líneas, Σ líneas = totales (±0,05).

Resultado:
- **REGISTRADA**: hay identificación, el proveedor existe o se crea con /fe/ae, hay fecha, hay clave o consecutivo, todas las líneas tienen `tarifa_codigo`, las sumas cuadran, la fecha cae en un periodo abierto y no hay conflicto en la regla 2. Se crea CxP + pago desde Caja General por `CompraContadoService`, cuenta 5.3.01.001 por defecto en cada línea.
- **BORRADOR**: cualquier otra cosa que pase la validación de esquema. No genera asiento ni cuenta para el tope ni para el D-105 hasta confirmarse en el ERP (ADR-077 §4). La respuesta lista los motivos y nunca viene vacía: si la compra cumple todo lo anterior pero una regla del ERP la rechaza (fecha futura, tratamiento de IVA no fijado, régimen sin tramo...), el motivo es `REGLA_ERP`; el texto de esa regla queda en el borrador dentro del ERP y no viaja en la respuesta.

Idempotencia: índice único (`origen_externo`=`gastos_entradas`, `origen_externo_id`=`origen_id`). Un reintento con el mismo `origen_id` devuelve el mismo resultado con **200**.

Duplicado de comprobante: si la `clave` (o proveedor + consecutivo) ya existe en una CxP con otro origen → **409** con el número de la CxP existente.

## 5. Respuestas

| Código | Significado | Qué hace el bot |
|---|---|---|
| 201 | Creada (`REGISTRADA` o `BORRADOR`) | Responde en el grupo y marca enviado |
| 200 | Reintento del mismo `origen_id` | Igual que 201 |
| 400 | Datos inválidos | No reintenta; avisa «no se pudo enviar al ERP» y registra el error |
| 401 / 403 | Token o permiso | No reintenta; alerta al administrador |
| 409 | Comprobante ya registrado | No reintenta; responde «ya está en el ERP (CPP-…)» |
| 413 / 415 | Archivo | No reintenta; reenvía sin archivo una sola vez |
| 429 / 5xx / red | Transitorio | Reintenta con espera exponencial hasta 24 h |

Cuerpo de 200/201:
```json
{ "estado": "REGISTRADA", "cuenta_por_pagar": "CPP-2027-0012", "id": 123, "motivos": [] }
{ "estado": "BORRADOR", "id": 124, "motivos": ["SIN_IDENTIFICACION", "LINEA_SIN_TARIFA"] }
```
Motivos (lista cerrada en v1): `SIN_IDENTIFICACION`, `PROVEEDOR_NO_ENCONTRADO`, `SIN_FECHA`, `SIN_COMPROBANTE`, `SIN_LINEAS`, `LINEA_SIN_TARIFA`, `SUMA_NO_CUADRA`, `CLAVE_NO_COINCIDE`, `PERIODO_CERRADO`, `REGLA_ERP` (una regla del ERP rechazó la compra; el detalle solo se ve en el ERP). Un `BORRADOR` lleva al menos un motivo.

## 6. Pruebas compartidas

- Ejemplos de contrato en `docs/diseno/contrato-gastos-entradas/` del ERP: `registrada.json`, `borrador-sin-identificacion.json`, `borrador-linea-sin-tarifa.json`, `clave-no-coincide.json`, `invalido.json`, con su respuesta esperada.
- El ERP los usa en pruebas de integración del endpoint; el bot genera su JSON desde lecturas falsas y lo compara contra los mismos ejemplos.

## 7. Puesta en marcha

1. ERP: endpoint desplegado con el token configurado; prueba con `curl` desde el servidor del bot.
2. Bot: envío detrás de `erp.enabled=false` hasta pasar el punto 1; después se activa.
3. Prueba de punta a punta con una factura real en MONRACHEM: REGISTRADA o BORRADOR visible en el ERP y en la vista mensual del D-105.

## 8. Fuera de la versión 1

USD; PDF y XML (el XML del proveedor, P-118, entrará por el mismo servicio y es la fuente exacta de tarifas); notas de crédito de proveedores (P-135); compras a crédito; gastos no comerciales (ADR-077 §8).


## Adenda 2026-11-30 — estado y acceso (ADR-085, ADR-086)

- El contrato v1 quedó **aceptado** (ADR-085).
- Sustituye la «restricción de origen» de la sección 2: la ruta `/api/integraciones/gastos/*` se protege con **Cloudflare Access** (política Service Auth con un token de servicio dedicado al bot). Cada petición del bot lleva, además de `Authorization: Bearer`, las cabeceras `CF-Access-Client-Id` y `CF-Access-Client-Secret`, tomadas de `ERP_CF_ACCESS_CLIENT_ID` y `ERP_CF_ACCESS_CLIENT_SECRET` en `/srv/gastos/gastos-bot.env`. No se restringe por IP.
- Si Cloudflare rechaza la petición (normalmente 403 con página HTML, o una redirección a la pantalla de login de Access), el bot la trata como 401/403: no reintenta y alerta al administrador.
- Revisión de T-071 (2026-11-30), dentro de la versión 1 porque el contrato aún no está en uso: se agrega el motivo `REGLA_ERP` (§4, §5; ningún `BORRADOR` responde con motivos vacíos) y se explicita que `recibido_en` es obligatorio (§3).
