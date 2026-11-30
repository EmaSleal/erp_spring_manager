/*
 * T-071 (ADR-077 §4): pantalla «Borradores de compra». Lista por mes y estado, detalle con la foto y acciones (completar y
 * confirmar en el formulario de compra de contado, o descartar con motivo). La lógica pura vive en window.BorradoresCompra (con
 * pruebas en node); todo se pinta con createElement y textContent. El CSRF lo agrega el fetch envuelto de common.js.
 * Requiere compra-contado.js (renderBorrador y las etiquetas de los motivos).
 */
(function (global) {
    'use strict';

    var ETIQUETAS_ESTADO = { PENDIENTE: 'Pendiente', CONFIRMADO: 'Confirmado', DESCARTADO: 'Descartado' };
    var MAX_MOTIVO = 300;

    function esVacio(v) { return v === null || v === undefined || String(v).trim() === ''; }

    function urlLista(mes, estado) {
        var q = [];
        if (!esVacio(mes)) q.push('mes=' + encodeURIComponent(mes));
        if (!esVacio(estado)) q.push('estado=' + encodeURIComponent(estado));
        return '/api/compras/borradores' + (q.length ? '?' + q.join('&') : '');
    }

    function etiquetaEstado(e) { return ETIQUETAS_ESTADO[e] || String(e || ''); }

    /** Valida el motivo del descarte (espejo del servidor); null si es válido. */
    function validarMotivo(motivo) {
        if (esVacio(motivo)) return 'El motivo del descarte es obligatorio';
        if (String(motivo).trim().length > MAX_MOTIVO) return 'El motivo admite como máximo ' + MAX_MOTIVO + ' caracteres';
        return null;
    }

    function leer(resp) {
        return Promise.resolve().then(function () { return resp.json(); }).catch(function () { return null; });
    }

    /** Descarta; resuelve { ok, error }. Nunca rechaza. */
    function descartar(fetchFn, id, motivo) {
        var err = validarMotivo(motivo);
        if (err) return Promise.resolve({ ok: false, error: err });
        return Promise.resolve().then(function () {
            return fetchFn('/api/compras/borradores/' + encodeURIComponent(id) + '/descartar', {
                method: 'POST', headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ motivo: String(motivo).trim() })
            });
        }).then(function (resp) {
            return leer(resp).then(function (j) {
                if (resp.ok) return { ok: true };
                return { ok: false, error: (j && j.message) ? String(j.message) : 'No se pudo descartar el borrador' };
            });
        }).catch(function () { return { ok: false, error: 'No se pudo descartar el borrador' }; });
    }

    function el(doc, tag, clase, texto) {
        var e = doc.createElement(tag);
        if (clase) e.className = clase;
        if (texto !== undefined && texto !== null) e.textContent = String(texto);
        return e;
    }

    /** Filas de la lista; onElegir(b) al hacer clic en una. */
    function renderLista(doc, cuerpo, lista, onElegir) {
        cuerpo.replaceChildren();
        var CC = global.CompraContado;
        (lista || []).forEach(function (b) {
            var tr = el(doc, 'tr');
            tr.setAttribute('style', 'cursor: pointer;');
            tr.appendChild(el(doc, 'td', null, b.id));
            tr.appendChild(el(doc, 'td', null, b.fechaComprobante || String(b.recibidoEn || '').substring(0, 10)));
            tr.appendChild(el(doc, 'td', null, b.nombreProveedor));
            tr.appendChild(el(doc, 'td', 'text-end', b.total));
            tr.appendChild(el(doc, 'td', null, etiquetaEstado(b.estado)));
            tr.appendChild(el(doc, 'td', 'small', (b.motivos || []).map(function (m) { return CC ? CC.etiquetaMotivo(m) : m; }).join(', ')));
            tr.addEventListener('click', function () { if (onElegir) onElegir(b); });
            cuerpo.appendChild(tr);
        });
    }

    function renderLineas(doc, cont, lineas) {
        cont.replaceChildren();
        if (!lineas || !lineas.length) {
            cont.appendChild(el(doc, 'div', 'text-muted', 'Sin líneas'));
            return;
        }
        (lineas || []).forEach(function (l) {
            cont.appendChild(el(doc, 'div', null, l.numero + '. ' + (l.descripcion || '(sin descripción)') + ' · tarifa '
                + (l.tarifaCodigo || 'sin tarifa') + ' · base ' + l.base + ' · IVA ' + l.iva + ' · total ' + l.total));
        });
    }

    global.BorradoresCompra = {
        urlLista: urlLista,
        etiquetaEstado: etiquetaEstado,
        validarMotivo: validarMotivo,
        descartar: descartar,
        renderLista: renderLista,
        renderLineas: renderLineas
    };

    // ── Cableado de la página ────────────────────────────────────────────────
    var doc = global.document;
    var pagina = doc && doc.getElementById ? doc.getElementById('bcPagina') : null;
    if (!pagina) return;
    var BC = global.BorradoresCompra;
    var CC = global.CompraContado;
    var puedeConfirmar = pagina.getAttribute('data-puede-confirmar') === 'true';

    function porId(id) { return doc.getElementById(id); }
    function mensaje(texto, clase) {
        var c = porId('bcMensajes');
        c.replaceChildren();
        if (texto) c.appendChild(el(doc, 'div', clase || 'alert alert-danger py-1 px-2 small', texto));
    }

    function mostrarDetalle(id) {
        fetch('/api/compras/borradores/' + encodeURIComponent(id))
            .then(function (r) { return r.json().then(function (j) { return { ok: r.ok, j: j }; }); })
            .then(function (r) {
                if (!r.ok || !r.j || !r.j.data) { mensaje((r.j && r.j.message) || 'No se pudo cargar el borrador'); return; }
                var b = r.j.data;
                porId('bcDetalle').style.display = '';
                CC.renderBorrador(doc, { numero: porId('bcNumero'), resumen: porId('bcResumen'), motivos: porId('bcMotivos'), foto: porId('bcFoto') }, b);
                BC.renderLineas(doc, porId('bcLineas'), b.lineas);
                var res = porId('bcResolucion');
                res.replaceChildren();
                if (b.numeroCuentaPorPagar) res.appendChild(el(doc, 'div', 'text-success', 'Confirmado como ' + b.numeroCuentaPorPagar));
                if (b.motivoDescarte) res.appendChild(el(doc, 'div', 'text-muted', 'Descartado: ' + b.motivoDescarte));
                var acc = porId('bcAcciones');
                acc.replaceChildren();
                if (b.estado !== 'PENDIENTE') return;
                if (puedeConfirmar) {
                    var a = el(doc, 'a', 'btn btn-sm btn-primary', 'Completar y confirmar');
                    a.setAttribute('href', '/compras/borradores/' + encodeURIComponent(b.id) + '/confirmar');
                    acc.appendChild(a);
                }
                var d = el(doc, 'button', 'btn btn-sm btn-outline-danger', 'Descartar');
                d.setAttribute('type', 'button');
                d.addEventListener('click', function () {
                    var motivo = global.prompt('Motivo del descarte (obligatorio):');
                    if (motivo === null) return;
                    BC.descartar(fetch.bind(global), b.id, motivo).then(function (res2) {
                        if (!res2.ok) { mensaje(res2.error); return; }
                        mensaje('Borrador descartado', 'alert alert-success py-1 px-2 small');
                        cargar();
                        mostrarDetalle(b.id);
                    });
                });
                acc.appendChild(d);
            })
            .catch(function () { mensaje('No se pudo cargar el borrador'); });
    }

    function cargar() {
        fetch(BC.urlLista(porId('bcMes').value, porId('bcEstado').value))
            .then(function (r) { return r.json().then(function (j) { return { ok: r.ok, j: j }; }); })
            .then(function (r) {
                if (!r.ok) { mensaje((r.j && r.j.message) || 'No se pudieron cargar los borradores'); return; }
                var lista = (r.j && r.j.data) || [];
                BC.renderLista(doc, porId('bcLista'), lista, function (b) { mostrarDetalle(b.id); });
                porId('bcVacio').textContent = lista.length ? '' : 'No hay borradores con ese filtro';
            })
            .catch(function () { mensaje('No se pudieron cargar los borradores'); });
    }

    porId('bcMes').value = pagina.getAttribute('data-mes') || '';
    porId('bcMes').addEventListener('change', cargar);
    porId('bcEstado').addEventListener('change', cargar);
    cargar();
})(window);
