/**
 * T-072 (criterio 14): panel «Declaración» del D-105 trimestral. Las funciones puras se exponen en
 * window.D105Declaracion para probarlas con node --test; la capa de DOM es delgada. Los montos llegan como cadenas y se
 * comparan/formatean en céntimos enteros (nunca con sumas en coma flotante).
 */
(function (global) {
    'use strict';

    const ETIQUETAS_ACCION = {
        CALCULAR: 'Calcular y contabilizar',
        RECALCULAR: 'Recalcular',
        ANULAR: 'Anular',
        PRESENTAR: 'Presentar',
        PAGAR: 'Pagar',
        RECTIFICAR: 'Rectificar'
    };
    const ORDEN = ['CALCULAR', 'RECALCULAR', 'PRESENTAR', 'PAGAR', 'RECTIFICAR', 'ANULAR'];
    const ESTADOS = {
        CALCULADA: { texto: 'Calculada', clase: 'bg-warning text-dark' },
        PRESENTADA: { texto: 'Presentada', clase: 'bg-info text-dark' },
        PAGADA: { texto: 'Pagada', clase: 'bg-success' },
        ANULADA: { texto: 'Anulada', clase: 'bg-secondary' }
    };
    const CUENTA_PAGO_DEFECTO = '1.1.01.001';

    /** Fecha local (no UTC) en formato yyyy-MM-dd, para los valores por defecto de los campos de fecha. */
    function hoyLocalIso(fecha) {
        const d = fecha || new Date();
        return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
    }

    function textoEstado(estado) {
        return (ESTADOS[estado] && ESTADOS[estado].texto) || (estado ? String(estado) : 'Sin declarar');
    }
    function claseEstado(estado) {
        return (ESTADOS[estado] && ESTADOS[estado].clase) || 'bg-light text-dark';
    }
    function textoTipo(tipo) {
        return tipo === 'RECTIFICATIVA' ? 'Rectificativa' : 'Original';
    }

    /** Céntimos de un monto en cadena («1234.5», «-12.345»); null si no es número. No usa coma flotante. */
    function aCentimos(valor) {
        if (valor === null || valor === undefined) return null;
        const m = /^(-?)(\d+)(?:\.(\d*))?$/.exec(String(valor).trim());
        if (!m) return null;
        const dec = ((m[3] || '') + '00').slice(0, 2);
        const resto = (m[3] || '').slice(2);
        let c = parseInt(m[2], 10) * 100 + parseInt(dec, 10);
        if (resto && resto.charAt(0) >= '5') c += 1; // solo para presentar; los montos declarados ya vienen redondeados
        return m[1] ? -c : c;
    }

    /** «₡1 234,50» desde una cadena de monto; «—» si es nulo. */
    function formatearMonto(valor) {
        const c = aCentimos(valor);
        if (c === null) return '—';
        const neg = c < 0;
        const abs = Math.abs(c);
        const ent = String(Math.floor(abs / 100)).replace(/\B(?=(\d{3})+(?!\d))/g, ' ');
        const dec = String(abs % 100).padStart(2, '0');
        return (neg ? '-' : '') + '₡' + ent + ',' + dec;
    }

    /** Acciones a mostrar: solo las del servidor, en orden fijo, y ninguna si el usuario no puede declarar. */
    function accionesVisibles(panel) {
        if (!panel || !panel.puedeDeclarar || !Array.isArray(panel.acciones)) return [];
        return ORDEN.filter(a => panel.acciones.indexOf(a) >= 0)
            .map(a => ({ codigo: a, etiqueta: ETIQUETAS_ACCION[a] }));
    }

    /**
     * Filas congelado vs hoy. difiere por fila si ambos existen y sus céntimos son distintos;
     * `difiere` global combina las filas con el indicador del servidor.
     */
    function filasTotales(vigente, hoy, diviereServidor) {
        const campos = [['totalComputable', 'Total computable'], ['cuotaIva', 'Cuota IVA'],
            ['renta', 'Renta'], ['cuotaTotal', 'Cuota total']];
        const filas = campos.map(([k, etiqueta]) => {
            const f = vigente ? vigente[k] : null;
            const h = hoy ? hoy[k] : null;
            const cf = aCentimos(f);
            const ch = aCentimos(h);
            return { campo: k, etiqueta, congelado: f === undefined ? null : f, hoy: h === undefined ? null : h,
                difiere: cf !== null && ch !== null && cf !== ch };
        });
        return { filas, difiere: !!diviereServidor || filas.some(x => x.difiere) };
    }

    /** Diferencias de una rectificativa; null si no es rectificativa o no hay diferencias. */
    function diferenciasRectificativa(dto) {
        if (!dto || dto.tipo !== 'RECTIFICATIVA') return null;
        if (dto.diferenciaIva == null && dto.diferenciaRenta == null) return null;
        return [{ etiqueta: 'Diferencia IVA', valor: dto.diferenciaIva },
            { etiqueta: 'Diferencia renta', valor: dto.diferenciaRenta }];
    }

    /**
     * Saldo a favor del trimestre: el neto (positivo) va en primer plano; iva y renta (con signo: positivo = saldo
     * deudor, negativo = aún por pagar) quedan como detalle secundario. null si no hay neto positivo.
     */
    function bloqueSaldoAFavor(saldo) {
        if (!saldo) return null;
        const c = aCentimos(saldo.neto);
        if (c === null || c <= 0) return null;
        return { neto: saldo.neto, detalle: [{ etiqueta: 'IVA', valor: saldo.iva }, { etiqueta: 'Renta', valor: saldo.renta }]
            .filter(d => aCentimos(d.valor) !== null) };
    }

    /**
     * «Total a pagar» de una declaración = totalAPagar (el neto que se paga). Si es ≤ 0 se muestra como saldo a favor
     * por el neto y no hay nada que pagar. null si el DTO no trae el dato.
     */
    function totalAPagar(dto) {
        if (!dto) return null;
        const c = aCentimos(dto.totalAPagar);
        if (c === null) return null;
        if (c > 0) return { etiqueta: 'Total a pagar', valor: dto.totalAPagar, saldoAFavor: false };
        const ent = Math.floor(Math.abs(c) / 100);
        const dec = String(Math.abs(c) % 100).padStart(2, '0');
        return { etiqueta: 'Saldo a favor de la declaración', valor: ent + '.' + dec, saldoAFavor: true };
    }

    /** Ruta del detalle del asiento; null si no hay id. */
    function enlaceAsiento(id) {
        if (id === null || id === undefined || id === '') return null;
        return '/contabilidad/asientos/' + encodeURIComponent(id);
    }

    function validarMotivo(motivo) {
        const t = (motivo === null || motivo === undefined) ? '' : String(motivo).trim();
        if (t.length < 10 || t.length > 300) return { valido: false, mensaje: 'El motivo debe tener entre 10 y 300 caracteres.' };
        return { valido: true, motivo: t };
    }

    function fechaValida(f) {
        if (typeof f !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(f)) return false;
        const d = new Date(f + 'T00:00:00Z');
        return !isNaN(d.getTime()) && d.toISOString().slice(0, 10) === f;
    }

    function validarPresentar(numeroTribu, fecha) {
        const n = (numeroTribu === null || numeroTribu === undefined) ? '' : String(numeroTribu).trim();
        if (n === '') return { valido: false, mensaje: 'El número de declaración TRIBU-CR es obligatorio.' };
        if (n.length > 50) return { valido: false, mensaje: 'El número de declaración no puede pasar de 50 caracteres.' };
        if (!fechaValida(fecha)) return { valido: false, mensaje: 'La fecha de presentación es obligatoria.' };
        return { valido: true, datos: { numeroTribu: n, fechaPresentacion: fecha } };
    }

    function validarPagar(fecha, cuenta) {
        if (!fechaValida(fecha)) return { valido: false, mensaje: 'La fecha de pago es obligatoria.' };
        const c = (cuenta === null || cuenta === undefined ? '' : String(cuenta).trim()) || CUENTA_PAGO_DEFECTO;
        if (!/^\d+(\.\d+)*$/.test(c)) return { valido: false, mensaje: 'El código de la cuenta de origen no es válido.' };
        return { valido: true, datos: { fechaPago: fecha, cuentaOrigenCodigo: c } };
    }

    /** Mensaje de un cuerpo de error del servidor ({error, message}) o uno genérico. */
    function mensajeError(cuerpo, estado) {
        if (estado === 401 || (cuerpo && cuerpo.error === 'NO_AUTENTICADO')) return 'Su sesión expiró; vuelva a iniciar sesión.';
        if (cuerpo && typeof cuerpo.message === 'string' && cuerpo.message.trim() !== '') return cuerpo.message;
        if (estado === 403) return 'No tiene permiso para esta acción.';
        return 'No se pudo completar la acción (' + (estado || 'error de red') + ').';
    }

    const TIPOS_CAMBIO = {
        NUEVA: { texto: 'Nueva', clase: 'bg-success' },
        ANULADA: { texto: 'Anulada', clase: 'bg-danger' },
        CAMBIADA: { texto: 'Cambiada', clase: 'bg-warning text-dark' }
    };

    /** Filas de «Cambios desde la presentación»; [] si no hay cambios (o null). */
    function filasCambios(cambios) {
        if (!Array.isArray(cambios)) return [];
        return cambios.map(c => {
            const t = TIPOS_CAMBIO[c.tipo] || { texto: String(c.tipo || ''), clase: 'bg-light text-dark' };
            const cxp = (c.numeroCxp ? String(c.numeroCxp) : (c.cxpId != null ? 'CxP #' + c.cxpId : '—')) +
                (c.fechaComprobante ? ' · ' + c.fechaComprobante : '');
            const antes = c.tipo === 'NUEVA' ? '—' : (c.categoriaAntes || '—');
            const hoy = c.tipo === 'ANULADA' ? '—' : (c.categoriaHoy || '—');
            return {
                tipo: c.tipo, tipoTexto: t.texto, tipoClase: t.clase, cxp, cxpId: c.cxpId, cxpLineaId: c.cxpLineaId,
                categoria: antes + ' → ' + hoy,
                monto: (c.tipo === 'NUEVA' ? '—' : formatearMonto(c.computableAntes)) + ' → ' +
                    (c.tipo === 'ANULADA' ? '—' : formatearMonto(c.computableHoy))
            };
        });
    }

    /** Diferencia por impuesto de los cambios; null si no hay dato. Montos con signo explícito. */
    function formatoDiferenciaCambios(dif) {
        if (!dif) return null;
        const con = v => {
            const c = aCentimos(v);
            if (c === null) return '—';
            return (c > 0 ? '+' : '') + formatearMonto(v);
        };
        return [{ etiqueta: 'Diferencia IVA', valor: con(dif.iva) }, { etiqueta: 'Diferencia renta', valor: con(dif.renta) }];
    }

    /** Sección de cambios: solo con cambios o diferencia; null si no hay nada que mostrar. */
    function seccionCambios(panel) {
        if (!panel) return null;
        const filas = filasCambios(panel.cambios);
        if (filas.length === 0) return null;
        return { filas, diferencia: formatoDiferenciaCambios(panel.diferenciaCambios) };
    }

    /** Aviso de recalcular (cadena no vacía) o null. */
    function avisoRecalcular(panel) {
        const a = panel && panel.avisoRecalcular;
        return (typeof a === 'string' && a.trim() !== '') ? a : null;
    }

    function textoBorradores(n) {
        return n === 1 ? 'Hay 1 borrador de compra pendiente en el trimestre'
            : 'Hay ' + n + ' borradores de compra pendientes en el trimestre';
    }

    /** ¿Debe el modal CALCULAR pedir confirmación? Solo con borradores pendientes (> 0). */
    function requisitoBorradores(panel, forzarN) {
        const n = Number(forzarN != null ? forzarN : (panel && panel.borradoresPendientes)) || 0;
        return n > 0 ? { requiere: true, cantidad: n, mensaje: textoBorradores(n) } : { requiere: false, cantidad: 0, mensaje: null };
    }

    /** Valida casilla + motivo de borradores. Sin requisito siempre es válido y no agrega datos. */
    function validarBorradores(requiere, confirmado, motivo) {
        if (!requiere) return { valido: true, datos: {} };
        if (!confirmado) return { valido: false, mensaje: 'Debe confirmar que contabiliza con borradores pendientes.' };
        const v = validarMotivo(motivo);
        if (!v.valido) return v;
        return { valido: true, datos: { confirmarBorradores: true, motivoBorradores: v.motivo } };
    }

    /** Si el 409 es CONFIRMAR_BORRADORES devuelve la cantidad; si no, null. */
    function borradoresDeError(cuerpo, estado) {
        if (estado === 409 && cuerpo && cuerpo.error === 'CONFIRMAR_BORRADORES') return Number(cuerpo.borradores) || 0;
        return null;
    }

    /** Petición (ruta y cuerpo) de cada acción. */
    function peticion(accion, panel, id, datos) {
        const base = '/api/d105/declaraciones';
        switch (accion) {
            case 'CALCULAR': return { url: base, cuerpo: Object.assign({ anio: panel.anio, trimestre: panel.trimestre }, datos || {}) };
            case 'RECALCULAR': return { url: base + '/' + id + '/recalcular', cuerpo: { motivo: datos.motivo } };
            case 'ANULAR': return { url: base + '/' + id + '/anular', cuerpo: { motivo: datos.motivo } };
            case 'PRESENTAR': return { url: base + '/' + id + '/presentar', cuerpo: datos };
            case 'PAGAR': return { url: base + '/' + id + '/pagar', cuerpo: datos };
            case 'RECTIFICAR': return { url: base + '/' + id + '/rectificar', cuerpo: {} };
            default: return null;
        }
    }

    global.D105Declaracion = {
        ETIQUETAS_ACCION, CUENTA_PAGO_DEFECTO, hoyLocalIso, textoEstado, claseEstado, textoTipo, aCentimos, formatearMonto,
        accionesVisibles, filasTotales, diferenciasRectificativa, bloqueSaldoAFavor, totalAPagar, enlaceAsiento,
        validarMotivo, validarPresentar, validarPagar, mensajeError, peticion,
        filasCambios, formatoDiferenciaCambios, seccionCambios, avisoRecalcular, requisitoBorradores, validarBorradores,
        borradoresDeError, textoBorradores
    };

    const doc = global.document;
    if (!doc || typeof doc.addEventListener !== 'function') return;
    const U = global.D105Declaracion;

    function porId(id) { return doc.getElementById(id); }
    function esc(s) {
        return String(s === null || s === undefined ? '' : s).replace(/[&<>"']/g,
            c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    }
    function cabeceras() {
        const h = { 'Content-Type': 'application/json' };
        if (global.APP_CONFIG && global.APP_CONFIG.csrf) h[global.APP_CONFIG.csrf.header] = global.APP_CONFIG.csrf.token;
        return h;
    }
    async function leer(resp) {
        let cuerpo = null;
        try { cuerpo = await resp.json(); } catch (e) { /* sin cuerpo */ }
        return cuerpo;
    }

    let panel = null;
    let raiz = null;

    function enlace(id, texto) {
        const h = U.enlaceAsiento(id);
        return h ? '<a href="' + esc(h) + '">' + esc(texto) + '</a>' : '—';
    }

    function dd(etiqueta, html) {
        return '<dt class="col-sm-4 text-muted fw-normal">' + esc(etiqueta) + '</dt><dd class="col-sm-8 mb-1">' + html + '</dd>';
    }

    function render() {
        const v = panel.vigente;
        let h = '';
        if (panel.hoyError) {
            h += '<div class="alert alert-warning py-2" id="d105DeclHoyError">' + esc(panel.hoyError) + '</div>';
        }
        const aviso = U.avisoRecalcular(panel);
        if (aviso) {
            h += '<div class="alert alert-warning py-2" id="d105DeclAvisoRecalcular"><i class="fas fa-sync-alt me-1"></i>' + esc(aviso) + '</div>';
        }
        if (!v) {
            h += '<p class="text-muted mb-2">Este trimestre no tiene declaración. ' +
                (panel.puedeDeclarar ? 'Calcule y contabilice cuando el trimestre haya terminado.' : '') + '</p>';
        } else {
            h += '<div class="mb-2"><span class="badge ' + U.claseEstado(v.estado) + '" id="d105DeclEstado">' + esc(U.textoEstado(v.estado)) +
                '</span> <span class="badge bg-light text-dark border">' + esc(U.textoTipo(v.tipo)) + '</span></div>';
            const t = U.filasTotales(v, panel.hoy, panel.difiere);
            if (t.difiere) {
                h += '<div class="alert alert-danger py-2" id="d105DeclDifiere"><i class="fas fa-exclamation-triangle me-1"></i>' +
                    'El cálculo de hoy difiere de lo congelado' +
                    (v.estado === 'CALCULADA' ? ': recalcule antes de presentar.' : ': rectifique si corresponde.') + '</div>';
            }
            h += '<div class="table-responsive"><table class="table table-sm align-middle mb-3" id="d105DeclTotales"><thead><tr>' +
                '<th></th><th class="text-end">Congelado</th><th class="text-end">Hoy</th></tr></thead><tbody>';
            t.filas.forEach(f => {
                h += '<tr' + (f.difiere ? ' class="table-danger"' : '') + '><td>' + esc(f.etiqueta) + '</td><td class="text-end">' +
                    esc(U.formatearMonto(f.congelado)) + '</td><td class="text-end">' + esc(U.formatearMonto(f.hoy)) +
                    (f.difiere ? ' <span class="badge bg-danger">difiere</span>' : '') + '</td></tr>';
            });
            h += '</tbody></table></div>';
            h += '<dl class="row mb-2">';
            (U.diferenciasRectificativa(v) || []).forEach(d => { h += dd(d.etiqueta, esc(U.formatearMonto(d.valor))); });
            const tp = U.totalAPagar(v);
            if (tp) h += dd(tp.etiqueta, '<strong id="d105DeclTotalAPagar">' + esc(U.formatearMonto(tp.valor)) + '</strong>');
            h += dd('Número TRIBU-CR', esc(v.numeroTribu || '—'));
            h += dd('Fecha de presentación', esc(v.fechaPresentacion || '—'));
            h += dd('Fecha de pago', esc(v.fechaPago || '—'));
            h += dd('Cuenta de pago', esc(v.cuentaPagoCodigo || '—'));
            h += dd('Asiento de la cuota', enlace(v.asientoCuotaId, '#' + v.asientoCuotaId));
            h += dd('Asiento del pago', enlace(v.asientoPagoId, '#' + v.asientoPagoId));
            h += dd('Calculada', esc(v.fechaCalculo ? String(v.fechaCalculo).replace('T', ' ').slice(0, 16) : '—'));
            h += dd('Redondeo', esc(v.redondeo || '—'));
            if (v.motivoBorradores) h += dd('Motivo (borradores pendientes)', '<span id="d105DeclMotivoBorradoresVista">' + esc(v.motivoBorradores) + '</span>');
            h += '</dl>';
            const sc = U.seccionCambios(panel);
            if (sc) {
                h += '<div class="mb-3" id="d105DeclCambios"><h3 class="h6">Cambios desde la presentación</h3>' +
                    '<div class="table-responsive"><table class="table table-sm align-middle mb-2"><thead><tr><th>Tipo</th><th>CxP</th>' +
                    '<th>Categoría (antes → hoy)</th><th class="text-end">Monto (antes → hoy)</th></tr></thead><tbody>';
                sc.filas.forEach(f => {
                    h += '<tr><td><span class="badge ' + f.tipoClase + '">' + esc(f.tipoTexto) + '</span></td><td>' + esc(f.cxp) +
                        '</td><td>' + esc(f.categoria) + '</td><td class="text-end">' + esc(f.monto) + '</td></tr>';
                });
                h += '</tbody></table></div>';
                if (sc.diferencia) {
                    h += '<dl class="row mb-0" id="d105DeclDiferenciaCambios">' + sc.diferencia.map(d => dd(d.etiqueta, esc(d.valor))).join('') + '</dl>';
                }
                h += '</div>';
            }
        }
        const saldo = U.bloqueSaldoAFavor(panel.saldoAFavor);
        if (saldo) {
            h += '<div class="alert alert-info py-2" id="d105DeclSaldo"><strong class="fs-5">Saldo a favor: ' + esc(U.formatearMonto(saldo.neto)) +
                '</strong> <span class="small">(sin compensación automática)</span><div class="small text-muted">' +
                saldo.detalle.map(d => esc(d.etiqueta) + ' ' + esc(U.formatearMonto(d.valor))).join(' · ') + '</div></div>';
        }
        if (panel.historial && panel.historial.length > 1) {
            h += '<details class="mb-3"><summary class="small text-muted">Historial (' + panel.historial.length + ')</summary><ul class="small mb-0 mt-1">';
            panel.historial.forEach(d => {
                h += '<li>' + esc(U.textoTipo(d.tipo)) + ' · ' + esc(U.textoEstado(d.estado)) + ' · ' +
                    esc(U.formatearMonto(d.cuotaTotal)) + (d.numeroTribu ? ' · ' + esc(d.numeroTribu) : '') + '</li>';
            });
            h += '</ul></details>';
        }
        const acciones = U.accionesVisibles(panel);
        h += '<div class="d-flex flex-wrap gap-2" id="d105DeclAcciones">';
        acciones.forEach(a => {
            const peligro = a.codigo === 'ANULAR';
            h += '<button type="button" class="btn btn-sm ' + (peligro ? 'btn-outline-danger' : 'btn-primary') +
                '" data-accion="' + a.codigo + '">' + esc(a.etiqueta) + '</button>';
        });
        h += '</div>';
        raiz.querySelector('#d105DeclCuerpo').innerHTML = h;
        raiz.querySelectorAll('[data-accion]').forEach(b => b.addEventListener('click', () => abrirAccion(b.getAttribute('data-accion'))));
    }

    function mostrarError(msg) {
        const e = porId('d105DeclError');
        if (!e) return;
        e.textContent = msg || '';
        e.classList.toggle('d-none', !msg);
    }

    async function cargar() {
        const url = '/api/d105/declaraciones?anio=' + encodeURIComponent(raiz.getAttribute('data-anio')) +
            '&trimestre=' + encodeURIComponent(raiz.getAttribute('data-trimestre'));
        try {
            const resp = await fetch(url, { headers: cabeceras(), credentials: 'same-origin' });
            const cuerpo = await leer(resp);
            if (!resp.ok) { raiz.querySelector('#d105DeclCuerpo').innerHTML = ''; mostrarError(U.mensajeError(cuerpo, resp.status)); return; }
            panel = cuerpo;
            mostrarError('');
            render();
        } catch (e) {
            mostrarError('No se pudo cargar la declaración.');
        }
    }

    async function enviar(accion, id, datos) {
        const p = U.peticion(accion, panel, id, datos);
        try {
            const resp = await fetch(p.url, { method: 'POST', headers: cabeceras(), credentials: 'same-origin', body: JSON.stringify(p.cuerpo) });
            const cuerpo = await leer(resp);
            if (!resp.ok) return { ok: false, mensaje: U.mensajeError(cuerpo, resp.status), borradores: U.borradoresDeError(cuerpo, resp.status) };
            return { ok: true };
        } catch (e) {
            return { ok: false, mensaje: 'No se pudo conectar con el servidor.' };
        }
    }

    function camposBorradores(req) {
        return '<div class="alert alert-warning mt-3 mb-0" id="d105DeclBorradores"><div class="mb-2">' + esc(req.mensaje) + '.</div>' +
            '<div class="form-check mb-2"><input class="form-check-input" type="checkbox" id="d105DeclConfirmaBorradores">' +
            '<label class="form-check-label" for="d105DeclConfirmaBorradores">Contabilizar de todos modos</label></div>' +
            '<label class="form-label small" for="d105DeclMotivoBorradores">Motivo (10 a 300 caracteres)</label>' +
            '<textarea id="d105DeclMotivoBorradores" class="form-control" rows="2" maxlength="300"></textarea></div>';
    }

    function abrirAccion(accion) {
        const v = panel.vigente;
        const id = v ? v.id : null;
        const modalEl = porId('d105DeclModal');
        const campos = porId('d105DeclCampos');
        const hoyIso = U.hoyLocalIso();
        let html = '';
        let texto = '';
        if (accion === 'RECALCULAR' || accion === 'ANULAR') {
            html = '<label class="form-label" for="d105DeclMotivo">Motivo (10 a 300 caracteres)</label>' +
                '<textarea id="d105DeclMotivo" class="form-control" rows="3" maxlength="300"></textarea>';
        } else if (accion === 'PRESENTAR') {
            html = '<label class="form-label" for="d105DeclNumero">Número de declaración TRIBU-CR</label>' +
                '<input id="d105DeclNumero" class="form-control mb-2" maxlength="50">' +
                '<label class="form-label" for="d105DeclFecha">Fecha de presentación</label>' +
                '<input id="d105DeclFecha" type="date" class="form-control" value="' + hoyIso + '">';
        } else if (accion === 'PAGAR') {
            html = '<label class="form-label" for="d105DeclFecha">Fecha de pago</label>' +
                '<input id="d105DeclFecha" type="date" class="form-control mb-2" value="' + hoyIso + '">' +
                '<label class="form-label" for="d105DeclCuenta">Cuenta de origen (código)</label>' +
                '<input id="d105DeclCuenta" class="form-control" value="' + U.CUENTA_PAGO_DEFECTO + '">' +
                '<div class="form-text">Por defecto 1.1.01.001 Caja General.</div>';
        } else if (accion === 'RECTIFICAR') {
            texto = 'Se creará una declaración rectificativa con el cálculo de hoy. Su asiento llevará solo la diferencia por impuesto.';
        } else if (accion === 'CALCULAR') {
            texto = 'Se calculará el trimestre y se registrará el asiento de la cuota.';
            if (U.requisitoBorradores(panel).requiere) html = camposBorradores(U.requisitoBorradores(panel));
        }
        let requiereBorradores = accion === 'CALCULAR' && U.requisitoBorradores(panel).requiere;
        campos.innerHTML = (texto ? '<p class="mb-0">' + esc(texto) + '</p>' : '') + html;
        porId('d105DeclModalTitulo').textContent = U.ETIQUETAS_ACCION[accion];
        porId('d105DeclModalError').classList.add('d-none');
        const confirmar = porId('d105DeclConfirmar');
        confirmar.onclick = async () => {
            let datos = {};
            let r;
            if (accion === 'RECALCULAR' || accion === 'ANULAR') {
                r = U.validarMotivo(porId('d105DeclMotivo').value); datos = { motivo: r.motivo };
            } else if (accion === 'PRESENTAR') {
                r = U.validarPresentar(porId('d105DeclNumero').value, porId('d105DeclFecha').value); datos = r.datos;
            } else if (accion === 'PAGAR') {
                r = U.validarPagar(porId('d105DeclFecha').value, porId('d105DeclCuenta').value); datos = r.datos;
            } else if (accion === 'CALCULAR') {
                const chk = porId('d105DeclConfirmaBorradores');
                const mot = porId('d105DeclMotivoBorradores');
                r = U.validarBorradores(requiereBorradores, !!(chk && chk.checked), mot ? mot.value : '');
                datos = r.datos;
            } else {
                r = { valido: true };
            }
            const err = porId('d105DeclModalError');
            if (!r.valido) { err.textContent = r.mensaje; err.classList.remove('d-none'); return; }
            confirmar.disabled = true;
            const res = await enviar(accion, id, datos);
            confirmar.disabled = false;
            if (!res.ok && accion === 'CALCULAR' && res.borradores !== null && res.borradores !== undefined && !requiereBorradores) {
                requiereBorradores = true;
                campos.insertAdjacentHTML('beforeend', camposBorradores(U.requisitoBorradores(null, res.borradores)));
            }
            if (!res.ok) { err.textContent = res.mensaje; err.classList.remove('d-none'); return; }
            const inst = global.bootstrap && global.bootstrap.Modal.getInstance(modalEl);
            if (inst) inst.hide();
            await cargar();
        };
        if (global.bootstrap) global.bootstrap.Modal.getOrCreateInstance(modalEl).show();
    }

    doc.addEventListener('DOMContentLoaded', () => {
        raiz = porId('d105Declaracion');
        if (!raiz) return; // solo en modo trimestral
        cargar();
    });
})(typeof window !== 'undefined' ? window : globalThis);
