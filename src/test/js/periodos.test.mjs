// T-073: lógica pura del cierre «Cerrar sin D-105». node --test 'src/test/js/*.test.mjs'
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const CODIGO = fs.readFileSync(path.join(raiz, 'src/main/resources/static/modules/contabilidad/js/periodos.js'), 'utf8');
const ctx = { window: {}, document: {} };
vm.createContext(ctx);
vm.runInContext(CODIGO, ctx);
const P = ctx.window.PeriodosCierre;
const plano = x => JSON.parse(JSON.stringify(x));
const D105 = 'Calcule y contabilice el D-105 del trimestre antes de cerrar';

test('sin bloqueo D-105: comportamiento previo', () => {
    assert.deepEqual(plano(P.estadoCierre({ aptoParaCerrar: true }, false, '')),
        { mostrarExcepcion: false, mensajeD105: null, habilitado: true, cuerpo: {}, error: null });
    const e = P.estadoCierre({ aptoParaCerrar: false, bloqueantes: ['x'] }, true, 'motivo suficiente');
    assert.equal(e.habilitado, false);
    assert.equal(e.mostrarExcepcion, false);
});

test('bloqueo D-105 con permiso: exige casilla y motivo válido', () => {
    const p = { aptoParaCerrar: false, bloqueoD105: true, puedeCerrarSinD105: true, bloqueantes: [D105] };
    assert.equal(P.estadoCierre(p, false, '').habilitado, false);
    assert.equal(P.estadoCierre(p, false, '').mostrarExcepcion, true);
    assert.equal(P.estadoCierre(p, true, 'corto').habilitado, false);
    assert.ok(P.estadoCierre(p, true, 'corto').error);
    const ok = P.estadoCierre(p, true, '  motivo suficiente  ');
    assert.equal(ok.habilitado, true);
    assert.deepEqual(plano(ok.cuerpo), { sinD105: true, motivo: 'motivo suficiente' });
    assert.equal(P.estadoCierre(p, true, 'x'.repeat(301)).habilitado, false);
});

test('bloqueo D-105 sin permiso u otros bloqueantes: nunca habilitado', () => {
    const sin = { bloqueoD105: true, puedeCerrarSinD105: false, bloqueantes: [D105] };
    const r = P.estadoCierre(sin, true, 'motivo suficiente');
    assert.equal(r.habilitado, false);
    assert.equal(r.mostrarExcepcion, false);
    const otros = { bloqueoD105: true, puedeCerrarSinD105: true, bloqueantes: [D105, 'Hay asientos en borrador'] };
    assert.equal(P.estadoCierre(otros, true, 'motivo suficiente').habilitado, false);
    assert.equal(P.estadoCierre(otros, true, 'motivo suficiente').mostrarExcepcion, false);
});

test('contador del motivo', () => assert.equal(P.contadorMotivo('abc'), '3/300'));
