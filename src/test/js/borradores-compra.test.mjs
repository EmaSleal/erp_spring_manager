// T-071 (ADR-077 §4): borradores de compra del bot gastos_entradas. Formulario de compra de contado precargado con un borrador
// (estadoDesdeBorrador), envío a la URL de confirmación, encabezado del borrador con motivos y foto, y la pantalla de lista
// (URL con filtros, descarte con motivo, filas). Todo pintado con textContent y sin innerHTML.
//   node --test src/test/js/*.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const ESTATICO = path.join(raiz, 'src/main/resources/static/modules');
const LINEAS = path.join(ESTATICO, 'contabilidad/js/cxp-lineas.js');
const COMPRA = path.join(ESTATICO, 'proveedores/js/compra-contado.js');
const BORRADORES = path.join(ESTATICO, 'proveedores/js/borradores-compra.js');
const MAL = '<img src=x onerror=alert(1)>';

function cargar() {
    const ctx = { window: {}, console, Number, Math, Date, String, Array, Object, Promise, JSON, encodeURIComponent, parseInt, parseFloat, isNaN };
    vm.createContext(ctx);
    vm.runInContext(fs.readFileSync(LINEAS, 'utf8'), ctx);
    vm.runInContext(fs.readFileSync(COMPRA, 'utf8'), ctx);
    vm.runInContext(fs.readFileSync(BORRADORES, 'utf8'), ctx);
    return { c: ctx.window.CompraContado, b: ctx.window.BorradoresCompra };
}

function crear(tag) {
    const e = {
        tag, hijos: [], attrs: {}, className: '', listeners: {}, _texto: '', value: '', disabled: false, style: {},
        appendChild(h) { this.hijos.push(h); return h; },
        setAttribute(k, v) { this.attrs[k] = String(v); },
        getAttribute(k) { return this.attrs[k] ?? null; },
        addEventListener(ev, fn) { this.listeners[ev] = fn; },
        replaceChildren() { this.hijos = []; this._texto = ''; },
        get textContent() { return this._texto; },
        set textContent(v) { this._texto = String(v); this.hijos = []; }
    };
    for (const prop of ['innerHTML', 'outerHTML', 'insertAdjacentHTML']) {
        Object.defineProperty(e, prop, { set() { throw new Error(prop + ' asignado'); }, get() { return ''; } });
    }
    return e;
}
const textoDe = (e) => e._texto + e.hijos.map(textoDe).join('|');
const documento = () => ({ createElement: crear });
const CUENTAS = [{ id: 42, codigo: '5.3.01.001', nombre: 'Compras de mercadería' }];
const REGLA_RTS = { regimen: 'SIMPLIFICADO', tratamientoFijo: 'NO_ACREDITABLE', ivaTrasladadoCero: false };
const respuesta = (ok, status, cuerpo) => Promise.resolve({ ok, status, json: () => Promise.resolve(cuerpo) });

const BORRADOR = {
    id: 9, estado: 'PENDIENTE', recibidoEn: '2026-11-20T14:32:10', identificacion: '3101234567', nombreProveedor: MAL,
    proveedor: { id: 5, nombre: 'Distribuidora', cedula: '3101234567', regimenHacienda: 'GENERAL' },
    claveComprobante: '50620112600310123456700100001010000000103100000001', consecutivo: null, fechaComprobante: '2026-11-20',
    moneda: 'CRC', subtotal: 69103.15, descuento: 0, iva: 6691.03, total: 75794.18, motivos: ['LINEA_SIN_TARIFA'],
    observacion: null, tieneFoto: true,
    lineas: [
        { numero: 1, descripcion: 'Azúcar', tarifaCodigo: '08', base: 50000, iva: 6500, total: 56500 },
        { numero: 2, descripcion: null, tarifaCodigo: null, base: 19103.15, iva: 191.03, total: 19294.18 }
    ]
};

test('estadoDesdeBorrador: proveedor encontrado, consecutivo desde la clave, fecha, líneas con 5.3.01.001 y tarifa general si falta', () => {
    const { c } = cargar();
    const e = c.estadoDesdeBorrador(BORRADOR, '2026-11-30', CUENTAS, REGLA_RTS);
    assert.equal(e.proveedor.id, 5);
    assert.equal(e.numero, '00100001010000000103');
    assert.equal(e.clave, BORRADOR.claveComprobante);
    assert.equal(e.fecha, '2026-11-20');
    assert.equal(e.metodoPago, 'EFECTIVO');
    assert.equal(e.lineas.length, 2);
    assert.equal(e.lineas[0].cuentaId, 42);
    assert.equal(e.lineas[0].codigoTarifa, '08');
    assert.equal(e.lineas[1].codigoTarifa, '08');
    assert.equal(e.lineas[1].base, '19103.15');
    assert.equal(e.lineas[0].tratamiento, 'NO_ACREDITABLE');
});

test('estadoDesdeBorrador: sin proveedor, sin fecha y sin líneas → proveedor null, hoy y una línea vacía', () => {
    const { c } = cargar();
    const e = c.estadoDesdeBorrador({ id: 1, consecutivo: '00100001010000000102', lineas: [] }, '2026-11-30', CUENTAS, null);
    assert.equal(e.proveedor, null);
    assert.equal(e.numero, '00100001010000000102');
    assert.equal(e.fecha, '2026-11-30');
    assert.equal(e.lineas.length, 1);
});

test('registrar con opc.url envía a la confirmación del borrador, sin adjunto', async () => {
    const { c } = cargar();
    const e = c.estadoDesdeBorrador(BORRADOR, '2026-11-30', CUENTAS, REGLA_RTS);
    let llamada = null;
    class FD { constructor() { this.partes = []; } append(k, v) { this.partes.push(k); } }
    class B { constructor(p) { this.p = p; } }
    const r = await c.registrar((url, op) => { llamada = { url, op }; return respuesta(true, 200, { data: { numeroCuentaPorPagar: 'CPP-2026-0001' } }); },
        e, { regla: REGLA_RTS, hoy: '2026-11-30', FormData: FD, Blob: B, url: c.urlConfirmarBorrador(9) });
    assert.equal(r.ok, true);
    assert.equal(llamada.url, '/api/compras/borradores/9/confirmar');
    assert.deepEqual(llamada.op.body.partes, ['datos']);
});

test('renderBorrador: datos del bot con textContent, motivos con etiqueta y foto servida por el ERP', () => {
    const { c } = cargar();
    const doc = documento();
    const cont = { numero: crear('span'), resumen: crear('div'), motivos: crear('div'), foto: crear('div') };
    c.renderBorrador(doc, cont, BORRADOR);
    assert.match(textoDe(cont.resumen), /<img src=x onerror=alert\(1\)>/);
    assert.match(textoDe(cont.motivos), /Línea sin tarifa de IVA/);
    assert.equal(cont.foto.hijos[0].tag, 'img');
    assert.equal(cont.foto.hijos[0].attrs.src, '/api/compras/borradores/9/foto');
    c.renderBorrador(doc, cont, { ...BORRADOR, tieneFoto: false, motivos: ['REGLA_ERP'], observacion: 'La fecha no puede ser futura' });
    assert.match(textoDe(cont.foto), /Sin foto/);
    assert.match(textoDe(cont.motivos), /Una regla del ERP la rechazó/);
    assert.match(textoDe(cont.motivos), /futura/);
});

test('las diez etiquetas de motivos del contrato v1', () => {
    const { c } = cargar();
    assert.deepEqual(Object.keys(c.ETIQUETAS_MOTIVO), ['SIN_IDENTIFICACION', 'PROVEEDOR_NO_ENCONTRADO', 'SIN_FECHA', 'SIN_COMPROBANTE',
        'SIN_LINEAS', 'LINEA_SIN_TARIFA', 'SUMA_NO_CUADRA', 'CLAVE_NO_COINCIDE', 'PERIODO_CERRADO', 'REGLA_ERP']);
});

test('lista: URL con mes y estado; estado vacío = todos', () => {
    const { b } = cargar();
    assert.equal(b.urlLista('2026-11', 'PENDIENTE'), '/api/compras/borradores?mes=2026-11&estado=PENDIENTE');
    assert.equal(b.urlLista('2026-11', ''), '/api/compras/borradores?mes=2026-11');
    assert.equal(b.etiquetaEstado('DESCARTADO'), 'Descartado');
});

test('descartar: motivo obligatorio (≤300) antes de llamar; error del servidor se muestra', async () => {
    const { b } = cargar();
    let llamadas = 0;
    const f = () => { llamadas++; return respuesta(false, 409, { message: 'El borrador ya fue confirmado o descartado y no se puede modificar' }); };
    assert.deepEqual({ ...(await b.descartar(f, 1, '  ')) }, { ok: false, error: 'El motivo del descarte es obligatorio' });
    assert.equal((await b.descartar(f, 1, 'x'.repeat(301))).ok, false);
    assert.equal(llamadas, 0);
    const r = await b.descartar(f, 1, 'repetida');
    assert.equal(r.error, 'El borrador ya fue confirmado o descartado y no se puede modificar');
    let cuerpo = null;
    const ok = await b.descartar((url, op) => { cuerpo = JSON.parse(op.body); return respuesta(true, 200, {}); }, 3, ' repetida ');
    assert.equal(ok.ok, true);
    assert.equal(cuerpo.motivo, 'repetida');
});

test('renderLista: filas con textContent y motivos con etiqueta; clic elige el borrador', () => {
    const { b } = cargar();
    const cuerpo = crear('tbody');
    let elegido = null;
    b.renderLista(documento(), cuerpo, [BORRADOR], (x) => { elegido = x; });
    assert.equal(cuerpo.hijos.length, 1);
    assert.match(textoDe(cuerpo), /<img src=x onerror/);
    assert.match(textoDe(cuerpo), /Línea sin tarifa de IVA/);
    cuerpo.hijos[0].listeners.click();
    assert.equal(elegido.id, 9);
});

test('las páginas no usan innerHTML', () => {
    for (const f of [BORRADORES, COMPRA, path.join(ESTATICO, 'proveedores/js/compra-contado-pagina.js'), path.join(ESTATICO, 'integraciones/js/tokens.js')]) {
        assert.doesNotMatch(fs.readFileSync(f, 'utf8'), /innerHTML|insertAdjacentHTML|outerHTML/);
    }
});
