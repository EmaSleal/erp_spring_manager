// T-070 criterio 13: comparación del total del mes según gastos_entradas (no se persiste) con las compras incluidas.
//   node --test 'src/test/js/*.test.mjs'
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const CODIGO = fs.readFileSync(path.join(raiz, 'src/main/resources/static/modules/contabilidad/js/d105.js'), 'utf8');

function cargar() {
    const ctx = { window: {}, document: { addEventListener() {}, getElementById: () => null } };
    ctx.window.document = ctx.document;
    vm.createContext(ctx);
    vm.runInContext(CODIGO, ctx);
    return ctx.window.D105UI;
}

test('aCentimos acepta punto, coma decimal y separadores de miles; rechaza lo que no es número', () => {
    const u = cargar();
    assert.equal(u.aCentimos('1234.56'), 123456);
    assert.equal(u.aCentimos('1.234,56'), 123456);
    assert.equal(u.aCentimos('1,234.56'), 123456);
    assert.equal(u.aCentimos('₡ 2 765 000'), 276500000);
    assert.equal(u.aCentimos('12,5'), 1250);
    assert.equal(u.aCentimos(''), null);
    assert.equal(u.aCentimos('abc'), null);
    assert.equal(u.aCentimos(null), null);
});

test('compararGastos: diferencia cero cuadra; distinta de cero no cuadra y se resalta', () => {
    const u = cargar();
    const igual = u.compararGastos('2765000.00', '2765000.00');
    assert.equal(igual.valido, true);
    assert.equal(igual.cuadra, true);
    assert.equal(igual.diferenciaTexto, '0.00');
    const mas = u.compararGastos('2800000', '2765000.00');
    assert.equal(mas.cuadra, false);
    assert.equal(mas.diferenciaTexto, '35000.00');
    const menos = u.compararGastos('2764999.99', '2765000.00');
    assert.equal(menos.cuadra, false);
    assert.equal(menos.diferenciaTexto, '-0.01');
});

test('compararGastos sin valor digitado no es válido', () => {
    const u = cargar();
    assert.equal(u.compararGastos('', '100.00').valido, false);
    assert.equal(u.compararGastos('100', 'x').valido, false);
});
