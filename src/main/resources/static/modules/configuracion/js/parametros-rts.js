/**
 * T-070 (ADR-075): pantalla de parámetros del D-105 (Configuración). Historial de tramos por vigencia y alta/edición de
 * tramos con los seis factores y la regla de redondeo (T-072, obligatoria y sin valor por defecto). Todo se pinta con createElement y textContent. Las funciones puras se exponen en
 * window.ParametrosRtsUI para probarlas con node --test sin DOM real.
 */
(function (global) {
    'use strict';

    const CATEGORIAS = [
        ['CAT_13', '13 %'], ['CAT_2', '2 %'], ['CAT_1', '1 %'], ['CAT_4', '4 %'],
        ['EXENTAS', 'Exentas'], ['PROVEEDOR_RTS', 'Proveedor RTS']
    ];
    const FECHA_ISO = /^\d{4}-\d{2}-\d{2}$/;
    const REDONDEOS = { COLONES: 'A colones', CENTIMOS: 'A céntimos' };

    /** Número decimal digitado («0.02» o «0,02»), o null si no es válido o es negativo. */
    function aFactor(valor) {
        const t = String(valor == null ? '' : valor).trim().replace(',', '.');
        if (!/^\d+(\.\d+)?$/.test(t)) return null;
        return t;
    }

    /** Lista de códigos raíz separados por coma o espacio; sin vacíos ni repetidos. */
    function parsearCuentas(texto) {
        const vistos = [];
        String(texto == null ? '' : texto).split(/[\s,;]+/).forEach((c) => {
            if (c && vistos.indexOf(c) < 0) vistos.push(c);
        });
        return vistos;
    }

    /**
     * Arma el cuerpo de la API desde los valores del formulario o devuelve el mensaje del primer error.
     * @returns {{error: string|null, cuerpo: object|null}}
     */
    function armarCuerpo(f) {
        if (!FECHA_ISO.test(String(f.vigenteDesde || ''))) return { error: 'Indique una fecha de inicio válida', cuerpo: null };
        if (f.baseConIva !== 'true' && f.baseConIva !== 'false') return { error: 'Indique si la base es con IVA o sin IVA', cuerpo: null };
        if (!Object.prototype.hasOwnProperty.call(REDONDEOS, f.redondeo)) {
            return { error: 'Indique la regla de redondeo (a colones o a céntimos)', cuerpo: null };
        }
        const renta = aFactor(f.factorRenta);
        if (renta === null) return { error: 'Indique el factor de renta', cuerpo: null };
        const cuentas = parsearCuentas(f.cuentas);
        if (!cuentas.length) return { error: 'Indique al menos una cuenta de compra', cuerpo: null };
        const factores = {};
        for (const [codigo, etiqueta] of CATEGORIAS) {
            const v = aFactor((f.factores || {})[codigo]);
            if (v === null) return { error: 'Indique el factor de ' + etiqueta, cuerpo: null };
            factores[codigo] = Number(v);
        }
        return {
            error: null,
            cuerpo: {
                vigenteDesde: f.vigenteDesde,
                factorRenta: Number(renta),
                baseConIva: f.baseConIva === 'true',
                redondeo: f.redondeo,
                cuentas,
                factores,
                nota: f.nota || '',
                confirmarFactorIgualCat13: !!f.confirmar
            }
        };
    }

    function estadoTramo(t) {
        return t.vigente ? 'Vigente hoy' : (t.proximo ? 'Próximo' : 'Otro');
    }

    /** Regla de redondeo del tramo; «Sin definir» en los tramos anteriores a T-072 (el cálculo no corre con ellos). */
    function textoRedondeo(t) {
        return t.redondeo && REDONDEOS[t.redondeo] ? REDONDEOS[t.redondeo] : 'Sin definir';
    }

    function textoFactores(t) {
        return CATEGORIAS.map(([c, e]) => e + ': ' + (t.factores && t.factores[c] != null ? t.factores[c] : '—')).join(' · ');
    }

    function celda(doc, texto, clase) {
        const td = doc.createElement('td');
        if (clase) td.className = clase;
        td.textContent = texto === null || texto === undefined || texto === '' ? '—' : String(texto);
        return td;
    }

    function boton(doc, icono, titulo, clase, onClick) {
        const btn = doc.createElement('button');
        btn.type = 'button';
        btn.className = 'btn btn-sm ' + clase + ' me-1';
        btn.title = titulo;
        btn.setAttribute('aria-label', titulo);
        const i = doc.createElement('i');
        i.className = icono;
        btn.appendChild(i);
        btn.addEventListener('click', onClick);
        return btn;
    }

    function pintarHistorial(cuerpo, lista, opciones, doc) {
        const d = doc || global.document;
        const op = opciones || {};
        cuerpo.replaceChildren();
        if (!lista || !lista.length) {
            const tr = d.createElement('tr');
            const td = celda(d, 'No hay parámetros del D-105 registrados: el D-105 no se calcula hasta cargar un tramo', 'text-center text-muted py-3');
            td.setAttribute('colspan', '9');
            tr.appendChild(td);
            cuerpo.appendChild(tr);
            return;
        }
        lista.forEach((t) => {
            const tr = d.createElement('tr');
            if (t.vigente) tr.className = 'table-success';
            else if (t.proximo) tr.className = 'table-warning';
            tr.appendChild(celda(d, t.vigenteDesde, 'fw-bold'));
            tr.appendChild(celda(d, estadoTramo(t)));
            tr.appendChild(celda(d, t.baseConIva ? 'Con IVA' : 'Sin IVA'));
            tr.appendChild(celda(d, textoRedondeo(t), t.redondeo ? '' : 'text-danger fw-semibold'));
            tr.appendChild(celda(d, t.factorRenta));
            tr.appendChild(celda(d, textoFactores(t), 'small'));
            tr.appendChild(celda(d, (t.cuentas || []).join(', ')));
            tr.appendChild(celda(d, t.nota, 'small'));
            const acciones = d.createElement('td');
            acciones.className = 'text-center';
            if (op.puedeGestionar && t.editable) {
                acciones.appendChild(boton(d, 'fas fa-edit', 'Editar el tramo desde ' + t.vigenteDesde, 'btn-outline-primary',
                    () => op.onEditar && op.onEditar(t)));
                acciones.appendChild(boton(d, 'fas fa-trash', 'Borrar el tramo desde ' + t.vigenteDesde, 'btn-outline-danger',
                    () => op.onEliminar && op.onEliminar(t)));
            } else if (t.bloqueo) {
                acciones.title = t.bloqueo;
                acciones.textContent = '🔒';
            }
            tr.appendChild(acciones);
            cuerpo.appendChild(tr);
        });
    }

    global.ParametrosRtsUI = { aFactor, parsearCuentas, armarCuerpo, pintarHistorial, estadoTramo, textoFactores, textoRedondeo, CATEGORIAS, REDONDEOS };

    // ── Página (solo con DOM real) ──────────────────────────────────────────────

    const doc = global.document;
    if (!doc || typeof doc.addEventListener !== 'function') return;

    let enEdicion = null;
    let puedeGestionar = false;
    let inicializado = false;

    function porId(id) { return doc.getElementById(id); }

    function cabeceras() {
        const h = { 'Content-Type': 'application/json' };
        if (global.APP_CONFIG && global.APP_CONFIG.csrf) h[global.APP_CONFIG.csrf.header] = global.APP_CONFIG.csrf.token;
        return h;
    }

    function toast(mensaje, tipo) {
        if (typeof global.mostrarToast === 'function') { global.mostrarToast(mensaje, tipo); return; }
        const c = porId('toastContainer');
        if (!c || !global.bootstrap) return;
        const t = doc.createElement('div');
        t.className = 'toast align-items-center text-bg-' + (tipo || 'primary') + ' border-0';
        t.setAttribute('role', 'alert');
        const cuerpo = doc.createElement('div');
        cuerpo.className = 'toast-body';
        cuerpo.textContent = mensaje;
        t.appendChild(cuerpo);
        c.appendChild(t);
        new global.bootstrap.Toast(t, { delay: 4000 }).show();
    }

    function vaciar() {
        enEdicion = null;
        porId('formRts').reset();
        porId('tituloFormRts').textContent = 'Agregar tramo';
        porId('rtsError').textContent = '';
    }

    function editar(t) {
        enEdicion = t.id;
        porId('rtsDesde').value = t.vigenteDesde;
        porId('rtsBase').value = String(!!t.baseConIva);
        porId('rtsRedondeo').value = t.redondeo || '';
        porId('rtsRenta').value = t.factorRenta;
        porId('rtsCuentas').value = (t.cuentas || []).join(', ');
        porId('rtsNota').value = t.nota || '';
        porId('rtsConfirmar').checked = false;
        CATEGORIAS.forEach(([c]) => { porId('rtsFactor_' + c).value = t.factores && t.factores[c] != null ? t.factores[c] : ''; });
        porId('tituloFormRts').textContent = 'Editar el tramo desde ' + t.vigenteDesde;
        porId('rtsError').textContent = '';
    }

    async function eliminar(t) {
        if (!global.confirm('¿Borrar el tramo desde ' + t.vigenteDesde + '?')) return;
        try {
            const resp = await fetch('/api/d105/parametros/' + encodeURIComponent(t.id), { method: 'DELETE', headers: cabeceras() });
            const data = await resp.json().catch(() => ({}));
            if (resp.ok && data.success) { toast(data.message || 'Tramo borrado.', 'success'); vaciar(); cargar(); }
            else toast(data.message || 'No se pudo borrar el tramo.', 'danger');
        } catch (e) {
            toast('Error de conexión. Intente nuevamente.', 'danger');
        }
    }

    async function cargar() {
        try {
            const resp = await fetch('/api/d105/parametros');
            const json = resp.ok ? await resp.json() : null;
            pintarHistorial(porId('rtsCuerpo'), (json && json.data) || [], { puedeGestionar, onEditar: editar, onEliminar: eliminar }, doc);
        } catch (e) {
            toast('Error al cargar los parámetros del D-105.', 'danger');
        }
    }

    async function guardar(evento) {
        evento.preventDefault();
        const factores = {};
        CATEGORIAS.forEach(([c]) => { factores[c] = porId('rtsFactor_' + c).value; });
        const r = armarCuerpo({
            vigenteDesde: porId('rtsDesde').value, baseConIva: porId('rtsBase').value, redondeo: porId('rtsRedondeo').value, factorRenta: porId('rtsRenta').value,
            cuentas: porId('rtsCuentas').value, factores, nota: porId('rtsNota').value, confirmar: porId('rtsConfirmar').checked
        });
        const error = porId('rtsError');
        error.textContent = '';
        if (r.error) { error.textContent = r.error; return; }
        const btn = porId('btnGuardarRts');
        btn.disabled = true;
        try {
            const editando = enEdicion !== null;
            const resp = await fetch(editando ? '/api/d105/parametros/' + encodeURIComponent(enEdicion) : '/api/d105/parametros', {
                method: editando ? 'PUT' : 'POST', headers: cabeceras(), body: JSON.stringify(r.cuerpo)
            });
            const data = await resp.json().catch(() => ({}));
            if (resp.ok && data.success) { toast(data.message || 'Guardado.', 'success'); vaciar(); cargar(); }
            else error.textContent = data.message || 'No se pudo guardar el tramo.';
        } catch (e) {
            error.textContent = 'Error de conexión. Intente nuevamente.';
        } finally {
            btn.disabled = false;
        }
    }

    function iniciarTab() {
        const tabla = porId('tablaRts');
        if (!tabla) return;
        puedeGestionar = tabla.getAttribute('data-puede-gestionar') === 'true';
        if (!inicializado) {
            const form = porId('formRts');
            if (form) {
                form.addEventListener('submit', guardar);
                const nuevo = porId('btnNuevoRts');
                if (nuevo) nuevo.addEventListener('click', vaciar);
            }
            inicializado = true;
        }
        cargar();
    }

    doc.addEventListener('DOMContentLoaded', () => {
        const tab = porId('parametros-rts-tab');
        if (tab && tab.classList && tab.classList.contains('active')) iniciarTab();
    });
    doc.addEventListener('shown.bs.tab', (event) => {
        if (event && event.target && event.target.id === 'parametros-rts-tab') iniciarTab();
    });
})(typeof window !== 'undefined' ? window : globalThis);
