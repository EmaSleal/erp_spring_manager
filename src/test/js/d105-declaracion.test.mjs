// T-072 criterio 14: panel «Declaración» del D-105 (funciones puras). node --test 'src/test/js/*.test.mjs'
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const CODIGO = fs.readFileSync(path.join(raiz, 'src/main/resources/static/modules/contabilidad/js/d105-declaracion.js'), 'utf8');

function cargar() {
    const ctx = { window: {}, document: { addEventListener() {}, getElementById: () => null } };
    ctx.window.document = ctx.document;
    vm.createContext(ctx);
    vm.runInContext(CODIGO, ctx);
    return ctx.window.D105Declaracion;
}
const U = cargar();
const plano = x => JSON.parse(JSON.stringify(x));
const cods = p => U.accionesVisibles(p).map(a => a.codigo);

test('acciones: solo las del servidor, orden fijo, etiquetas', () => {
    const p = { puedeDeclarar: true, acciones: ['ANULAR', 'PRESENTAR', 'RECALCULAR'] };
    assert.deepEqual(plano(cods(p)), ['RECALCULAR', 'PRESENTAR', 'ANULAR']);
    assert.equal(U.accionesVisibles({ puedeDeclarar: true, acciones: ['CALCULAR'] })[0].etiqueta, 'Calcular y contabilizar');
    assert.deepEqual(plano(cods({ puedeDeclarar: true, acciones: ['PAGAR', 'RECTIFICAR'] })), ['PAGAR', 'RECTIFICAR']);
});

test('acciones: sin permiso o sin lista no hay botones', () => {
    assert.deepEqual(plano(cods({ puedeDeclarar: false, acciones: ['CALCULAR', 'PAGAR'] })), []);
    assert.deepEqual(plano(cods({ puedeDeclarar: true })), []);
    assert.deepEqual(plano(cods(null)), []);
    assert.deepEqual(plano(cods({ puedeDeclarar: true, acciones: ['BORRAR'] })), []);
});

test('totales congelados frente a hoy: difiere por fila y global', () => {
    const v = { totalComputable: '1000.00', cuotaIva: '130', renta: '5.00', cuotaTotal: '135' };
    const hoy = { totalComputable: '1000.00', cuotaIva: '130.00', renta: '6.00', cuotaTotal: '136.00' };
    const t = U.filasTotales(v, hoy, false);
    assert.deepEqual(plano(t.filas.map(f => f.difiere)), [false, false, true, true]);
    assert.equal(t.difiere, true);
    const igual = U.filasTotales(v, { ...v, cuotaIva: '130.00' }, false);
    assert.equal(igual.difiere, false);
    assert.equal(U.filasTotales(v, v, true).difiere, true);
    const sinHoy = U.filasTotales(v, null, false);
    assert.equal(sinHoy.difiere, false);
    assert.equal(sinHoy.filas[0].hoy, null);
});

test('rectificativa: diferencias con signo; original no', () => {
    const r = U.diferenciasRectificativa({ tipo: 'RECTIFICATIVA', diferenciaIva: '-12.00', diferenciaRenta: '3' });
    assert.equal(r.length, 2);
    assert.equal(U.formatearMonto(r[0].valor), '-₡12,00');
    assert.equal(U.diferenciasRectificativa({ tipo: 'ORIGINAL', diferenciaIva: null }), null);
    assert.equal(U.diferenciasRectificativa(null), null);
});

test('saldo a favor: el neto positivo va en primer plano; sin neto positivo no hay bloque', () => {
    assert.equal(U.bloqueSaldoAFavor(null), null);
    assert.equal(U.bloqueSaldoAFavor({ iva: '0.00', renta: '0', neto: '0.00' }), null);
    assert.equal(U.bloqueSaldoAFavor({ iva: '5', renta: '-10', neto: '-5' }), null);
    const b = U.bloqueSaldoAFavor({ iva: '250.00', renta: '-50.00', neto: '200.00' });
    assert.equal(U.formatearMonto(b.neto), '₡200,00');
    assert.equal(b.detalle.length, 2);
    assert.equal(U.formatearMonto(b.detalle[1].valor), '-₡50,00');
});

test('total a pagar: original y rectificativa mixta (renta +10, IVA -5 -> 5.00)', () => {
    const o = U.totalAPagar({ tipo: 'ORIGINAL', cuotaIva: '130', renta: '5', totalAPagar: '135.00' });
    assert.equal(o.etiqueta, 'Total a pagar');
    assert.equal(U.formatearMonto(o.valor), '₡135,00');
    assert.equal(o.saldoAFavor, false);
    const r = U.totalAPagar({ tipo: 'RECTIFICATIVA', diferenciaIva: '-5.00', diferenciaRenta: '10.00', totalAPagar: '5.00' });
    assert.equal(U.formatearMonto(r.valor), '₡5,00');
    assert.equal(r.saldoAFavor, false);
});

test('total a pagar <= 0: saldo a favor por el neto y sin botón PAGAR', () => {
    const r = U.totalAPagar({ tipo: 'RECTIFICATIVA', diferenciaIva: '-5.00', diferenciaRenta: '-10.00', totalAPagar: '-15.00' });
    assert.equal(r.saldoAFavor, true);
    assert.equal(U.formatearMonto(r.valor), '₡15,00');
    assert.equal(U.totalAPagar({ totalAPagar: '0.00' }).saldoAFavor, true);
    assert.equal(U.totalAPagar({}), null);
    assert.equal(U.totalAPagar(null), null);
    // el servidor no ofrece PAGAR con neto <= 0; el panel solo muestra lo que llega
    assert.deepEqual(plano(cods({ puedeDeclarar: true, acciones: ['RECTIFICAR'] })), ['RECTIFICAR']);
});

test('401: sesión expirada', () => {
    assert.equal(U.mensajeError({ error: 'NO_AUTENTICADO', message: 'x' }, 401), 'Su sesión expiró; vuelva a iniciar sesión.');
    assert.equal(U.mensajeError(null, 401), 'Su sesión expiró; vuelva a iniciar sesión.');
});

test('formato de montos sin coma flotante', () => {
    assert.equal(U.formatearMonto('1234567.5'), '₡1 234 567,50');
    assert.equal(U.formatearMonto('0.1'), '₡0,10');
    assert.equal(U.formatearMonto(null), '—');
    assert.equal(U.formatearMonto('abc'), '—');
    assert.equal(U.aCentimos('0.30'), 30);
});

test('enlaces a asientos', () => {
    assert.equal(U.enlaceAsiento(10), '/contabilidad/asientos/10');
    assert.equal(U.enlaceAsiento(null), null);
    assert.equal(U.enlaceAsiento(undefined), null);
});

test('texto de estado y tipo', () => {
    assert.equal(U.textoEstado('CALCULADA'), 'Calculada');
    assert.equal(U.textoEstado('PAGADA'), 'Pagada');
    assert.equal(U.textoEstado(null), 'Sin declarar');
    assert.equal(U.textoTipo('RECTIFICATIVA'), 'Rectificativa');
    assert.equal(U.textoTipo('ORIGINAL'), 'Original');
});

test('validar motivo 10 a 300', () => {
    assert.equal(U.validarMotivo('corto').valido, false);
    assert.equal(U.validarMotivo('         x         ').valido, false);
    assert.equal(U.validarMotivo(null).valido, false);
    assert.equal(U.validarMotivo('x'.repeat(301)).valido, false);
    const ok = U.validarMotivo('  compra tardía  ');
    assert.equal(ok.valido, true);
    assert.equal(ok.motivo, 'compra tardía');
    assert.equal(U.validarMotivo('x'.repeat(300)).valido, true);
});

test('validar presentar', () => {
    assert.equal(U.validarPresentar('', '2027-04-10').valido, false);
    assert.equal(U.validarPresentar('  ', '2027-04-10').valido, false);
    assert.equal(U.validarPresentar('X'.repeat(51), '2027-04-10').valido, false);
    assert.equal(U.validarPresentar('123', '').valido, false);
    assert.equal(U.validarPresentar('123', '2027-02-30').valido, false);
    const ok = U.validarPresentar(' 123 ', '2027-04-10');
    assert.deepEqual(plano(ok.datos), { numeroTribu: '123', fechaPresentacion: '2027-04-10' });
});

test('validar pagar: cuenta por defecto Caja General y editable', () => {
    assert.equal(U.validarPagar('', '1.1.01.001').valido, false);
    assert.deepEqual(plano(U.validarPagar('2027-04-12', '').datos), { fechaPago: '2027-04-12', cuentaOrigenCodigo: '1.1.01.001' });
    assert.equal(U.validarPagar('2027-04-12', '1.1.02.001').datos.cuentaOrigenCodigo, '1.1.02.001');
    assert.equal(U.validarPagar('2027-04-12', 'caja').valido, false);
});

test('mensaje de error del servidor', () => {
    assert.equal(U.mensajeError({ error: 'CONFLICTO', message: 'El trimestre no ha terminado' }, 409), 'El trimestre no ha terminado');
    assert.equal(U.mensajeError(null, 403), 'No tiene permiso para esta acción.');
    assert.match(U.mensajeError({}, 500), /500/);
});

test('peticiones por acción', () => {
    const panel = { anio: 2027, trimestre: 1 };
    assert.deepEqual(plano(U.peticion('CALCULAR', panel, null), {}), { url: '/api/d105/declaraciones', cuerpo: { anio: 2027, trimestre: 1 } });
    assert.equal(U.peticion('ANULAR', panel, 7, { motivo: 'm' }).url, '/api/d105/declaraciones/7/anular');
    assert.deepEqual(plano(U.peticion('RECTIFICAR', panel, 7), {}).cuerpo, {});
    assert.equal(U.peticion('X', panel, 7, {}), null);
});

test('hoyLocalIso usa la fecha local: 22:30 del 2027-04-10 sigue siendo 2027-04-10', () => {
    assert.equal(U.hoyLocalIso(new Date(2027, 3, 10, 22, 30)), '2027-04-10');
    assert.equal(U.hoyLocalIso(new Date(2027, 0, 5, 0, 5)), '2027-01-05');
    assert.match(U.hoyLocalIso(), /^\d{4}-\d{2}-\d{2}$/);
});

// ---- T-073: cambios desde la presentación, aviso y borradores ----
test('cambios: filas por tipo con categoría y monto antes → hoy', () => {
    const f = U.filasCambios([
        { tipo: 'NUEVA', cxpId: 1, cxpLineaId: 2, numeroCxp: 'F-1', fechaComprobante: '2027-03-30', categoriaHoy: 'SERVICIOS', computableHoy: '1000.00' },
        { tipo: 'ANULADA', cxpId: 3, cxpLineaId: 4, categoriaAntes: 'BIENES', computableAntes: '500.50' },
        { tipo: 'CAMBIADA', cxpId: 5, cxpLineaId: 6, categoriaAntes: 'A', categoriaHoy: 'B', computableAntes: '10.00', computableHoy: '20.00' }]);
    assert.equal(f[0].tipoTexto, 'Nueva');
    assert.equal(f[0].cxp, 'F-1 · 2027-03-30');
    assert.equal(f[0].categoria, '— → SERVICIOS');
    assert.equal(f[0].monto, '— → ₡1 000,00');
    assert.equal(f[1].tipoTexto, 'Anulada');
    assert.equal(f[1].cxp, 'CxP #3');
    assert.equal(f[1].monto, '₡500,50 → —');
    assert.equal(f[2].categoria, 'A → B');
    assert.equal(f[2].monto, '₡10,00 → ₡20,00');
    assert.deepEqual(plano(U.filasCambios(null)), []);
});

test('cambios: diferencia por impuesto con signo y sección solo con cambios', () => {
    const d = U.formatoDiferenciaCambios({ iva: '130.00', renta: '-5.50' });
    assert.equal(d[0].valor, '+₡130,00');
    assert.equal(d[1].valor, '-₡5,50');
    assert.equal(U.formatoDiferenciaCambios(null), null);
    assert.equal(U.seccionCambios({ cambios: [] }), null);
    assert.equal(U.seccionCambios({ cambios: null, diferenciaCambios: { iva: '1', renta: '1' } }), null);
    const s = U.seccionCambios({ cambios: [{ tipo: 'NUEVA', cxpId: 1 }], diferenciaCambios: { iva: '1.00', renta: '0.00' } });
    assert.equal(s.filas.length, 1);
    assert.equal(s.diferencia[1].valor, '₡0,00');
});

test('aviso de recalcular: solo con texto', () => {
    assert.equal(U.avisoRecalcular({ avisoRecalcular: 'Recalcule' }), 'Recalcule');
    assert.equal(U.avisoRecalcular({ avisoRecalcular: null }), null);
    assert.equal(U.avisoRecalcular({ avisoRecalcular: '  ' }), null);
    assert.equal(U.avisoRecalcular(null), null);
});

test('borradores: requisito, validación y cuerpo de CALCULAR', () => {
    assert.equal(U.requisitoBorradores({ borradoresPendientes: 0 }).requiere, false);
    const r = U.requisitoBorradores({ borradoresPendientes: 3 });
    assert.equal(r.requiere, true);
    assert.equal(r.mensaje, 'Hay 3 borradores de compra pendientes en el trimestre');
    assert.equal(U.textoBorradores(1), 'Hay 1 borrador de compra pendiente en el trimestre');
    assert.deepEqual(plano(U.validarBorradores(false, true, 'x')), { valido: true, datos: {} });
    assert.equal(U.validarBorradores(true, false, 'motivo largo valido').valido, false);
    assert.equal(U.validarBorradores(true, true, 'corto').valido, false);
    const ok = U.validarBorradores(true, true, '  motivo suficiente  ');
    assert.deepEqual(plano(ok.datos), { confirmarBorradores: true, motivoBorradores: 'motivo suficiente' });
    const panel = { anio: 2027, trimestre: 1 };
    assert.deepEqual(plano(U.peticion('CALCULAR', panel, null, {}).cuerpo), { anio: 2027, trimestre: 1 });
    assert.deepEqual(plano(U.peticion('CALCULAR', panel, null, ok.datos).cuerpo),
        { anio: 2027, trimestre: 1, confirmarBorradores: true, motivoBorradores: 'motivo suficiente' });
});

test('borradores: 409 CONFIRMAR_BORRADORES revela la confirmación', () => {
    assert.equal(U.borradoresDeError({ error: 'CONFIRMAR_BORRADORES', borradores: 2 }, 409), 2);
    assert.equal(U.borradoresDeError({ error: 'OTRO' }, 409), null);
    assert.equal(U.borradoresDeError({ error: 'CONFIRMAR_BORRADORES' }, 400), null);
    assert.equal(U.requisitoBorradores(null, 2).requiere, true);
});
