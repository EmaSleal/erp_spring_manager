/*
 * T-071 (ADR-077 §3, ADR-086): tokens de integración. Lista, genera (el valor en claro solo vive en el campo de solo lectura
 * hasta que se recarga la página) y desactiva. Todo se pinta con createElement y textContent. El CSRF lo agrega common.js.
 */
(function () {
    'use strict';

    function porId(id) { return document.getElementById(id); }

    function mensaje(texto, clase) {
        var c = porId('tiMensajes');
        c.replaceChildren();
        if (!texto) return;
        var d = document.createElement('div');
        d.className = clase || 'alert alert-danger py-1 px-2 small';
        d.textContent = texto;
        c.appendChild(d);
    }

    function fecha(v) { return v ? String(v).replace('T', ' ').substring(0, 16) : '—'; }

    function celda(fila, texto) {
        var td = document.createElement('td');
        td.textContent = texto;
        fila.appendChild(td);
        return td;
    }

    function pintar(lista) {
        var cuerpo = porId('tiLista');
        cuerpo.replaceChildren();
        (lista || []).forEach(function (t) {
            var tr = document.createElement('tr');
            celda(tr, t.nombre);
            celda(tr, t.activo ? 'Activo' : 'Desactivado ' + fecha(t.desactivadoEn));
            celda(tr, fecha(t.creadoEn));
            celda(tr, fecha(t.ultimoUso));
            var acciones = celda(tr, '');
            if (t.activo) {
                var b = document.createElement('button');
                b.type = 'button';
                b.className = 'btn btn-sm btn-outline-danger';
                b.textContent = 'Desactivar';
                b.addEventListener('click', function () { desactivar(t.id, t.nombre); });
                acciones.appendChild(b);
            }
            cuerpo.appendChild(tr);
        });
    }

    function cargar() {
        fetch('/api/admin/integraciones/tokens')
            .then(function (r) { return r.json(); })
            .then(function (j) { pintar(j && j.data); })
            .catch(function () { mensaje('No se pudieron cargar los tokens'); });
    }

    function desactivar(id, nombre) {
        if (!window.confirm('¿Desactivar el token «' + nombre + '»? El bot dejará de poder enviar compras con él.')) return;
        fetch('/api/admin/integraciones/tokens/' + encodeURIComponent(id) + '/desactivar', { method: 'POST' })
            .then(function (r) { return r.json().then(function (j) { return { ok: r.ok, j: j }; }); })
            .then(function (r) {
                mensaje(r.j && r.j.message, r.ok ? 'alert alert-success py-1 px-2 small' : null);
                cargar();
            })
            .catch(function () { mensaje('No se pudo desactivar el token'); });
    }

    porId('formToken').addEventListener('submit', function (e) {
        e.preventDefault();
        var nombre = porId('tiNombre').value.trim();
        if (!nombre) { mensaje('El nombre es obligatorio'); return; }
        porId('tiBtnGenerar').disabled = true;
        fetch('/api/admin/integraciones/tokens', {
            method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ nombre: nombre })
        })
            .then(function (r) { return r.json().then(function (j) { return { ok: r.ok, j: j }; }); })
            .then(function (r) {
                porId('tiBtnGenerar').disabled = false;
                if (!r.ok || !r.j || !r.j.data) { mensaje((r.j && r.j.message) || 'No se pudo generar el token'); return; }
                mensaje(r.j.message, 'alert alert-success py-1 px-2 small');
                porId('tiTokenValor').value = r.j.data.token;
                porId('tiTokenNuevo').style.display = '';
                porId('tiNombre').value = '';
                cargar();
            })
            .catch(function () { porId('tiBtnGenerar').disabled = false; mensaje('No se pudo generar el token'); });
    });

    porId('tiBtnCopiar').addEventListener('click', function () {
        var campo = porId('tiTokenValor');
        campo.select();
        if (navigator.clipboard) navigator.clipboard.writeText(campo.value);
    });

    cargar();
})();
