// T-060: sincronización de URL (?tab=...), activación de tabs desde enlaces internos
// e inicialización diferida sin duplicación de listeners en presentaciones, régimen y tope RTS.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const leer = (rel) => fs.readFileSync(path.join(raiz, rel), 'utf8');

const CODIGO_TABS = leer('src/main/resources/static/modules/configuracion/js/configuracion-tabs.js');
const CODIGO_PRES = leer('src/main/resources/static/modules/configuracion/js/presentaciones.js');
const CODIGO_REGIMEN = leer('src/main/resources/static/modules/configuracion/js/regimen-tributario.js');
const CODIGO_TOPE = leer('src/main/resources/static/modules/configuracion/js/tope-compras-rts.js');

function crearElemento(tag, { id = '', clases = [], attrs = {} } = {}) {
    const listeners = {};
    const classSet = new Set(clases);
    const attrMap = { ...attrs };
    const el = {
        tagName: String(tag).toUpperCase(),
        id,
        children: [],
        style: {},
        value: '',
        checked: false,
        disabled: false,
        className: '',
        textContent: '',
        title: '',
        type: '',
        classList: {
            contains: (c) => classSet.has(c),
            add: (c) => classSet.add(c),
            remove: (c) => classSet.delete(c)
        },
        getAttribute: (k) => (Object.prototype.hasOwnProperty.call(attrMap, k) ? attrMap[k] : null),
        setAttribute: (k, v) => { attrMap[k] = String(v); },
        appendChild(c) { this.children.push(c); return c; },
        replaceChildren(...n) { this.children = [...n]; },
        reset() {},
        addEventListener(ev, fn) {
            (listeners[ev] ||= []).push(fn);
        },
        _listeners: listeners
    };
    Object.defineProperty(el, 'innerHTML', {
        set() { throw new Error('innerHTML no se debe usar'); },
        get() { return ''; }
    });
    return el;
}

function crearDocumento({ els = {}, queryMap = {} } = {}) {
    const docListeners = {};
    const doc = {
        getElementById: (id) => els[id] || null,
        querySelector: (sel) => queryMap[sel] || null,
        createElement: (t) => crearElemento(t),
        addEventListener(ev, fn) {
            (docListeners[ev] ||= []).push(fn);
        },
        dispatch(ev, eventObj = {}) {
            for (const fn of (docListeners[ev] || [])) {
                fn(eventObj);
            }
        },
        _listeners: docListeners
    };
    return doc;
}

// ── configuracion-tabs.js ────────────────────────────────────────────────────

test('configuracion-tabs.js nunca usa innerHTML ni insertAdjacentHTML', () => {
    assert.doesNotMatch(CODIGO_TABS, /\.innerHTML\s*=/);
    assert.doesNotMatch(CODIGO_TABS, /insertAdjacentHTML|outerHTML|document\.write/);
});

test('construirUrlConTab y sincronizarUrlTab actualizan ?tab= vía history.replaceState preservando otros params', () => {
    const replaceCalls = [];
    const doc = crearDocumento();
    const win = {
        location: { href: 'http://localhost:8080/configuracion?foo=1&tab=empresa#arriba' },
        history: {
            replaceState(state, title, url) {
                replaceCalls.push({ state, title, url });
                win.location.href = 'http://localhost:8080' + url;
            }
        },
        document: doc
    };
    const ctx = { window: win, document: doc, URL, console };
    vm.createContext(ctx);
    vm.runInContext(CODIGO_TABS, ctx);

    const api = win.ConfiguracionTabs;
    assert.equal(api.construirUrlConTab('/configuracion', 'presentaciones'), '/configuracion?tab=presentaciones');
    assert.equal(api.construirUrlConTab('/configuracion?foo=1&tab=empresa', 'regimen-tributario'), '/configuracion?foo=1&tab=regimen-tributario');
    assert.equal(api.construirUrlConTab('/configuracion', 'invalido!'), null);

    doc.dispatch('DOMContentLoaded');
    const tabBtn = crearElemento('button', { id: 'regimen-tributario-tab', attrs: { 'data-tab-slug': 'regimen-tributario' } });
    doc.dispatch('shown.bs.tab', { target: tabBtn });

    assert.equal(replaceCalls.length, 1);
    assert.equal(replaceCalls[0].url, '/configuracion?foo=1&tab=regimen-tributario#arriba');
});

test('click en enlace [data-activar-tab] muestra el tab y previene navegación cuando el botón existe', () => {
    const shown = [];
    const tabBtn = crearElemento('button', { id: 'regimen-tributario-tab', attrs: { 'data-tab-slug': 'regimen-tributario' } });
    const doc = crearDocumento({
        queryMap: {
            '#configTabs [data-tab-slug="regimen-tributario"]': tabBtn
        }
    });
    const bootstrap = {
        Tab: {
            getOrCreateInstance(el) {
                return { show() { shown.push(el.id); } };
            }
        }
    };
    const win = {
        location: { href: 'http://localhost:8080/configuracion' },
        history: { replaceState() {} },
        document: doc,
        bootstrap
    };
    const ctx = { window: win, document: doc, bootstrap, URL, console };
    vm.createContext(ctx);
    vm.runInContext(CODIGO_TABS, ctx);
    doc.dispatch('DOMContentLoaded');

    // Enlace existente -> activa tab y llama preventDefault
    let prevented = false;
    const enlace = crearElemento('a', { attrs: { 'data-activar-tab': 'regimen-tributario' } });
    doc.dispatch('click', { target: enlace, preventDefault() { prevented = true; } });
    assert.deepEqual(shown, ['regimen-tributario-tab']);
    assert.equal(prevented, true);

    // Enlace a tab inexistente en DOM (sin permiso) -> NO llama preventDefault
    let preventedInexistente = false;
    const enlaceSinPermiso = crearElemento('a', { attrs: { 'data-activar-tab': 'tope-compras-rts' } });
    doc.dispatch('click', { target: enlaceSinPermiso, preventDefault() { preventedInexistente = true; } });
    assert.equal(preventedInexistente, false);
});

// ── Inicialización diferida y sin duplicación de listeners ───────────────────

test('presentaciones.js: abrir empresa no dispara fetch; shown.bs.tab registra listeners una vez y recarga al volver', async () => {
    const fetches = [];
    const els = {
        'presentaciones-tab': crearElemento('button', { id: 'presentaciones-tab', clases: [] }),
        tablaPresentaciones: crearElemento('table', { id: 'tablaPresentaciones' }),
        presentacionesBody: crearElemento('tbody', { id: 'presentacionesBody' }),
        presentacionesError: crearElemento('div', { id: 'presentacionesError' }),
        presentacionModal: crearElemento('div', { id: 'presentacionModal' }),
        presentacionModalError: crearElemento('div', { id: 'presentacionModalError' }),
        presentacionModalTitle: crearElemento('h5', { id: 'presentacionModalTitle' }),
        presentacionId: crearElemento('input', { id: 'presentacionId' }),
        presentacionNombre: crearElemento('input', { id: 'presentacionNombre' }),
        presentacionEmpacado: crearElemento('input', { id: 'presentacionEmpacado' }),
        divUnidadFe: crearElemento('div', { id: 'divUnidadFe' }),
        presentacionUnidadFe: crearElemento('select', { id: 'presentacionUnidadFe' }),
        btnNuevaPresentacion: crearElemento('button', { id: 'btnNuevaPresentacion' }),
        btnGuardarPresentacion: crearElemento('button', { id: 'btnGuardarPresentacion' })
    };
    const doc = crearDocumento({ els });
    const ctx = {
        console,
        document: doc,
        bootstrap: { Modal: { getOrCreateInstance: () => ({ show() {}, hide() {} }) } },
        encodeURIComponent,
        fetch: async (url) => {
            fetches.push(url);
            const data = url.endsWith('/unidades-fe') ? ['Kg', 'Unid'] : [];
            return { ok: true, status: 200, json: async () => ({ success: true, data }) };
        }
    };
    vm.createContext(ctx);
    vm.runInContext(CODIGO_PRES, ctx);

    // DOMContentLoaded con empresa activa -> cero fetch y cero listeners
    doc.dispatch('DOMContentLoaded');
    assert.equal(fetches.length, 0);
    assert.equal((els.btnNuevaPresentacion._listeners.click || []).length, 0);

    // Primera apertura del tab Presentaciones
    doc.dispatch('shown.bs.tab', { target: els['presentaciones-tab'] });
    await new Promise((r) => setImmediate(r));
    assert.deepEqual(fetches, ['/api/configuracion/presentaciones/unidades-fe', '/api/configuracion/presentaciones']);
    assert.equal(els.btnNuevaPresentacion._listeners.click.length, 1);
    assert.equal(els.btnGuardarPresentacion._listeners.click.length, 1);
    assert.equal(els.presentacionEmpacado._listeners.change.length, 1);

    // Segunda apertura: recarga presentaciones pero NO duplica listeners ni vuelve a pedir unidades-fe ya cargadas
    doc.dispatch('shown.bs.tab', { target: els['presentaciones-tab'] });
    await new Promise((r) => setImmediate(r));
    assert.equal(fetches.length, 3);
    assert.equal(fetches[2], '/api/configuracion/presentaciones');
    assert.equal(els.btnNuevaPresentacion._listeners.click.length, 1);
    assert.equal(els.btnGuardarPresentacion._listeners.click.length, 1);
    assert.equal(els.presentacionEmpacado._listeners.change.length, 1);
});

test('regimen-tributario.js: carga diferida en shown.bs.tab, inmediata si viene activo y sin duplicar listeners', async () => {
    const crearEntorno = (activoInicial) => {
        const fetches = [];
        const els = {
            'regimen-tributario-tab': crearElemento('button', {
                id: 'regimen-tributario-tab',
                clases: activoInicial ? ['active'] : []
            }),
            tablaRegimen: crearElemento('table', {
                id: 'tablaRegimen',
                attrs: { 'data-puede-gestionar': 'true', 'data-hoy': '2026-11-25' }
            }),
            regimenCuerpo: crearElemento('tbody', { id: 'regimenCuerpo' }),
            formRegimen: crearElemento('form', { id: 'formRegimen' }),
            btnNuevoRegimen: crearElemento('button', { id: 'btnNuevoRegimen' }),
            btnVerificarHacienda: crearElemento('button', { id: 'btnVerificarHacienda' }),
            verificacionResultado: crearElemento('div', { id: 'verificacionResultado' })
        };
        const doc = crearDocumento({ els });
        const win = { document: doc };
        const ctx = {
            window: win,
            document: doc,
            console,
            encodeURIComponent,
            fetch: async (url) => {
                fetches.push(url);
                return { ok: true, status: 200, json: async () => ({ success: true, data: [] }) };
            }
        };
        vm.createContext(ctx);
        vm.runInContext(CODIGO_REGIMEN, ctx);
        return { doc, els, fetches };
    };

    // Caso 1: tab inactivo al cargar (empresa activa)
    const inactivo = crearEntorno(false);
    inactivo.doc.dispatch('DOMContentLoaded');
    assert.equal(inactivo.fetches.length, 0);
    assert.equal((inactivo.els.formRegimen._listeners.submit || []).length, 0);

    inactivo.doc.dispatch('shown.bs.tab', { target: inactivo.els['regimen-tributario-tab'] });
    await new Promise((r) => setImmediate(r));
    assert.deepEqual(inactivo.fetches, ['/api/regimen/verificacion', '/api/regimen-tributario']);
    assert.equal(inactivo.els.formRegimen._listeners.submit.length, 1);
    assert.equal(inactivo.els.btnNuevoRegimen._listeners.click.length, 1);
    assert.equal(inactivo.els.btnVerificarHacienda._listeners.click.length, 1);

    // Reabrir el tab: recarga datos sin duplicar listeners
    inactivo.doc.dispatch('shown.bs.tab', { target: inactivo.els['regimen-tributario-tab'] });
    await new Promise((r) => setImmediate(r));
    assert.equal(inactivo.fetches.length, 4);
    assert.equal(inactivo.els.formRegimen._listeners.submit.length, 1);
    assert.equal(inactivo.els.btnNuevoRegimen._listeners.click.length, 1);
    assert.equal(inactivo.els.btnVerificarHacienda._listeners.click.length, 1);

    // Caso 2: tab activo desde el servidor (?tab=regimen-tributario)
    const activo = crearEntorno(true);
    activo.doc.dispatch('DOMContentLoaded');
    await new Promise((r) => setImmediate(r));
    assert.deepEqual(activo.fetches, ['/api/regimen/verificacion', '/api/regimen-tributario']);
    assert.equal(activo.els.formRegimen._listeners.submit.length, 1);
});

test('tope-compras-rts.js: carga diferida en shown.bs.tab, inmediata si viene activo y sin duplicar listeners', async () => {
    const crearEntorno = (activoInicial) => {
        const fetches = [];
        const els = {
            'tope-compras-rts-tab': crearElemento('button', {
                id: 'tope-compras-rts-tab',
                clases: activoInicial ? ['active'] : []
            }),
            tablaTope: crearElemento('table', {
                id: 'tablaTope',
                attrs: { 'data-anio': '2026' }
            }),
            topeCuerpo: crearElemento('tbody', { id: 'topeCuerpo' }),
            topeEstado: crearElemento('div', { id: 'topeEstado' }),
            formTope: crearElemento('form', { id: 'formTope' }),
            btnNuevoTope: crearElemento('button', { id: 'btnNuevoTope' })
        };
        const doc = crearDocumento({ els });
        const win = { document: doc };
        const ctx = {
            window: win,
            document: doc,
            console,
            encodeURIComponent,
            fetch: async (url) => {
                fetches.push(url);
                const data = url.endsWith('/estado') ? { anio: 2026, configurado: false } : [];
                return { ok: true, status: 200, json: async () => ({ success: true, data }) };
            }
        };
        vm.createContext(ctx);
        vm.runInContext(CODIGO_TOPE, ctx);
        return { doc, els, fetches };
    };

    // Caso 1: empresa activa -> cero fetch
    const inactivo = crearEntorno(false);
    inactivo.doc.dispatch('DOMContentLoaded');
    assert.equal(inactivo.fetches.length, 0);
    assert.equal((inactivo.els.formTope._listeners.submit || []).length, 0);

    // Primera apertura del tab Tope RTS
    inactivo.doc.dispatch('shown.bs.tab', { target: inactivo.els['tope-compras-rts-tab'] });
    await new Promise((r) => setImmediate(r));
    assert.deepEqual(inactivo.fetches, ['/api/tope-compras-rts', '/api/tope-compras-rts/2026/estado']);
    assert.equal(inactivo.els.formTope._listeners.submit.length, 1);
    assert.equal(inactivo.els.btnNuevoTope._listeners.click.length, 1);

    // Reapertura -> recarga datos sin duplicar listeners
    inactivo.doc.dispatch('shown.bs.tab', { target: inactivo.els['tope-compras-rts-tab'] });
    await new Promise((r) => setImmediate(r));
    assert.equal(inactivo.fetches.length, 4);
    assert.equal(inactivo.els.formTope._listeners.submit.length, 1);
    assert.equal(inactivo.els.btnNuevoTope._listeners.click.length, 1);

    // Caso 2: activo desde servidor (?tab=tope-compras-rts)
    const activo = crearEntorno(true);
    activo.doc.dispatch('DOMContentLoaded');
    await new Promise((r) => setImmediate(r));
    assert.deepEqual(activo.fetches, ['/api/tope-compras-rts', '/api/tope-compras-rts/2026/estado']);
    assert.equal(activo.els.formTope._listeners.submit.length, 1);
});
