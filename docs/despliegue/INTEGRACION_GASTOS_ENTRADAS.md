# Integración gastos_entradas → ERP: puesta en marcha

Endpoint del bot de WhatsApp gastos_entradas (T-071; ADR-077 §3-4, ADR-085, ADR-086). El contrato está en
[`docs/diseno/CONTRATO_INTEGRACION_GASTOS_ENTRADAS.md`](../diseno/CONTRATO_INTEGRACION_GASTOS_ENTRADAS.md) y los ejemplos en
[`docs/diseno/contrato-gastos-entradas/`](../diseno/contrato-gastos-entradas/README.md). Este documento no contiene secretos:
los valores entre `<>` se reemplazan en el momento y nunca se guardan en repositorios, memoria, tickets ni logs.

## 1. Qué protege la ruta

`POST /api/integraciones/gastos/compras` tiene dos barreras independientes:

1. **Cloudflare Access** (borde, ADR-086): una aplicación de Access limitada a esa ruta con una política *Service Auth* que solo
   admite el token de servicio del bot. Cloudflare rechaza cualquier otra petición antes de que llegue al ERP.
2. **Token Bearer del ERP**: el ERP guarda solo el SHA-256 del token, ligado al usuario técnico
   `integracion.gastos@erp.invalid` (rol `INTEGRACION_GASTOS`, único permiso `INTEGRACION_GASTOS_COMPRAS_CREAR`). Ese usuario
   no tiene contraseña ni puede iniciar sesión web. El token solo sirve en `/api/integraciones/gastos/**`: la cadena de seguridad
   de esa ruta es propia, sin sesión (STATELESS) y sin CSRF; ninguna otra ruta lo acepta.

## 2. Generar el token del ERP

1. Desplegar la versión con la migración V69 (crea las tablas, el permiso y el rol).
2. Entrar al ERP como ADMIN → menú **Administración → Integraciones** (`/admin/integraciones`).
3. Escribir un nombre (por ejemplo «gastos_entradas producción») y pulsar **Generar**.
4. El token (`erpg_…`) se muestra **una sola vez**. Copiarlo directamente a `ERP_GASTOS_TOKEN` en `/srv/gastos/gastos-bot.env`
   del servidor del bot. No pegarlo en chats, tickets ni notas.
5. Al recargar la página ya no se ve: el ERP solo tiene su hash. Si se pierde, se genera otro y se desactiva el anterior.

La primera generación crea el usuario técnico si no existe. La pantalla muestra creación, último uso y estado de cada token.

**Rotación o fuga:** generar uno nuevo, actualizar `ERP_GASTOS_TOKEN` en el bot, reiniciar el bot, comprobar un envío y pulsar
**Desactivar** en el anterior (efecto inmediato: 401). Rotar a la vez el token de servicio de Cloudflare (sección 3).

## 3. Cloudflare Access (configuración manual)

En el panel de Cloudflare Zero Trust de la cuenta que sirve el dominio del ERP:

1. **Access → Service Auth → Service Tokens → Create Service Token.** Nombre: `gastos-entradas-bot`. Duración: la que se
   decida para la rotación (por ejemplo 1 año). Cloudflare muestra el *Client ID* y el *Client Secret* una sola vez: copiarlos a
   `ERP_CF_ACCESS_CLIENT_ID` y `ERP_CF_ACCESS_CLIENT_SECRET` en `/srv/gastos/gastos-bot.env`.
2. **Access → Applications → Add an application → Self-hosted.**
   - Application domain: el hostname público del ERP; **Path:** `api/integraciones/gastos/*`.
   - Session duration: la mínima; no se usa navegador.
   - Identity providers: ninguno obligatorio (la política es solo de servicio).
3. **Policy** de la aplicación: *Action* **Service Auth**; *Include* → *Service Token* → `gastos-entradas-bot`. Ninguna otra
   regla *Allow* en esta aplicación.
4. No agregar reglas por IP (ADR-086 §5): la IP pública del bot puede cambiar.
5. Comprobar desde cualquier máquina sin las cabeceras de servicio: la petición debe quedarse en Cloudflare (403 o redirección
   a la pantalla de Access) y no aparecer en los logs del ERP.

El resto del ERP (pantallas y demás API) no pasa por esta aplicación de Access.

## 4. Prueba con curl desde el servidor del bot

Con las variables ya cargadas en el entorno (no escribir los valores en la línea de comandos para que no queden en el
historial):

```bash
set -a; . /srv/gastos/gastos-bot.env; set +a
curl -sS -X POST "$ERP_BASE_URL/api/integraciones/gastos/compras" \
  -H "Authorization: Bearer $ERP_GASTOS_TOKEN" \
  -H "CF-Access-Client-Id: $ERP_CF_ACCESS_CLIENT_ID" \
  -H "CF-Access-Client-Secret: $ERP_CF_ACCESS_CLIENT_SECRET" \
  -F 'datos=@borrador-sin-identificacion.json;type=application/json' \
  -F 'archivo=@factura.jpg'
```

Respuesta esperada: `201 {"estado":"BORRADOR","id":…,"motivos":["SIN_IDENTIFICACION"]}`; repetirla devuelve `200` con el mismo
cuerpo. Después, descartar ese borrador de prueba en **Proveedores → Borradores de compra** con el motivo «prueba de puesta en
marcha».

## 5. Qué responde el ERP

| Código | Cuándo | Cuerpo |
|---|---|---|
| 201 | Compra registrada o borrador creado | `{estado, cuenta_por_pagar, id, motivos}` / `{estado, id, motivos}` |
| 200 | Reintento con el mismo `origen_id` | El mismo cuerpo del 201 original |
| 400 | Esquema inválido o petición no multipart | `{"errores":[…]}` (campo y regla, sin eco de valores) |
| 401 | Sin token, token inválido o desactivado | `{"error":"no_autorizado"}` |
| 403 | Token válido sin el permiso | `{"error":"prohibido"}` |
| 409 | Clave, o proveedor + consecutivo, ya en una CxP de otro origen | `{"cuenta_por_pagar":"CPP-…"}` |
| 413 / 415 | Foto de más de 10 MB / que no es JPEG, PNG ni WebP (se mira el contenido) | `{"error":"…"}` |
| 500 | Error inesperado (el bot reintenta) | `{"error":"error_interno"}` |

REGISTRADA crea la CxP y su pago en efectivo desde Caja General con `CompraContadoService` (cuenta 5.3.01.001 en cada línea,
tratamiento de IVA según la política y el régimen del proveedor). Si la compra no puede registrarse por una regla del ERP que no
es otro motivo del contrato (por ejemplo, fecha futura, tratamiento de IVA no fijado o régimen sin tramo), queda como BORRADOR con
el motivo `REGLA_ERP`; el texto de la regla se ve en la pantalla de borradores y no viaja al bot. Si `/fe/ae` no responde al buscar un proveedor nuevo, el resultado es BORRADOR con
`PROVEEDOR_NO_ENCONTRADO`, nunca un 5xx.

## 6. Borradores en el ERP

- **Proveedores → Borradores de compra** (`/compras/borradores`, permiso `CUENTA_PAGAR_BORRADORES_GESTIONAR`): lista por mes y
  estado, detalle con la foto, **Completar y confirmar** (abre el formulario de compra de contado precargado; exige además crear
  CxP y registrar pagos) y **Descartar** con motivo. Confirmado o descartado ya no se modifica.
- Los borradores PENDIENTES no generan asiento, CxP, tope ni D-105; el aviso de `/contabilidad/d105` muestra cuántos hay en el
  rango (por fecha del comprobante o, si no la tienen, de recepción).

## 7. Datos y respaldo

- Fotos: `<uploads>/borradores-compra/<id>/<UUID>.<ext>` y, al confirmar o registrar, `<uploads>/cxp/<id>/<UUID>.<ext>`. El nombre
  lo genera el servidor; el tipo sale del contenido. Contienen datos personales: el directorio de uploads debe estar en el
  respaldo (conservación de 5 años, ADR-077 §2) y no se copia a otros lugares.
- Los logs registran el rechazo de una petición (método y ruta) y el número de la CxP o el id del borrador; nunca el token, su
  hash ni las cabeceras de Cloudflare.

## 8. Activación en el bot

Según el contrato §7: con el endpoint desplegado y la prueba de la sección 4 en verde, activar el envío en el bot
(`erp.enabled=true`) y hacer una prueba de punta a punta con una factura real de MONRACHEM.
