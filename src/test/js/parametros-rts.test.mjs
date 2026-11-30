// T-070: validación del formulario de parámetros del D-105 y armado del cuerpo de la API.
//   node --test 'src/test/js/*.test.mjs'
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const CODIGO = fs.readFileSync(path.join(raiz, 'src/main/resources/static/modules/configuracion/js/parametros-rts.js'), 'utf8');

function cargar() {
    const ctx = { window: {}, document: { addEventListener() {}, getElementById: () => null } };
    ctx.window.document = ctx.document;
    vm.createContext(ctx);
    vm.runInContext(CODIGO, ctx);
    return ctx.window.ParametrosRtsUI;
}

const FACTORES = { CAT_13: '0.020', CAT_2: '0.0033', CAT_1: '0,00125', CAT_4: '0.01', EXENTAS: '0.002', PROVEEDOR_RTS: '0.003' };
const FORM = { vigenteDesde: '2027-01-01', baseConIva: 'true', factorRenta: '0.010', cuentas: '5.3.01, 5.3.02 5.3.01', factores: FACTORES, nota: 'x', confirmar: false };

test('parsearCuentas separa por coma o espacio y quita repetidos', () => {
    assert.deepEqual(Array.from(cargar().parsearCuentas('5.3.01, 5.3.02 5.3.01;5.3.03')), ['5.3.01', '5.3.02', '5.3.03']);
});

test('armarCuerpo arma el cuerpo con los seis factores y acepta coma decimal', () => {
    const r = cargar().armarCuerpo(FORM);
    assert.equal(r.error, null);
    assert.equal(r.cuerpo.baseConIva, true);
    assert.equal(r.cuerpo.factores.CAT_1, 0.00125);
    assert.deepEqual(Array.from(r.cuerpo.cuentas), ['5.3.01', '5.3.02']);
    assert.equal(Object.keys(r.cuerpo.factores).length, 6);
});

test('armarCuerpo rechaza fecha, base, renta, cuentas o un factor faltante', () => {
    const u = cargar();
    assert.match(u.armarCuerpo({ ...FORM, vigenteDesde: '' }).error, /fecha/);
    assert.match(u.armarCuerpo({ ...FORM, baseConIva: '' }).error, /base/);
    assert.match(u.armarCuerpo({ ...FORM, factorRenta: '' }).error, /renta/);
    assert.match(u.armarCuerpo({ ...FORM, cuentas: ' ' }).error, /cuenta/);
    assert.match(u.armarCuerpo({ ...FORM, factores: { ...FACTORES, EXENTAS: '' } }).error, /Exentas/);
    assert.match(u.armarCuerpo({ ...FORM, factores: { ...FACTORES, CAT_4: '-1' } }).error, /4 %/);
});
