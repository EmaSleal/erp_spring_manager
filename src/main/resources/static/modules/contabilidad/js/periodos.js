// ============================================
// PERÍODOS CONTABLES Y CIERRE MENSUAL (ADR-079)
// ============================================

// ============================================
// LÓGICA PURA DEL CIERRE (T-073: excepción «Cerrar sin D-105»), expuesta en window.PeriodosCierre
// ============================================
(function (global) {
    'use strict';
    const MENSAJE_D105 = 'Calcule y contabilice el D-105 del trimestre antes de cerrar';

    function validarMotivo(motivo) {
        const t = (motivo === null || motivo === undefined) ? '' : String(motivo).trim();
        if (t.length < 10 || t.length > 300) return { valido: false, mensaje: 'El motivo es obligatorio y debe tener entre 10 y 300 caracteres.' };
        return { valido: true, motivo: t };
    }

    /**
     * Estado del botón «Confirmar cierre» y cuerpo de la petición. Con bloqueoD105 el cierre solo se habilita si el
     * usuario puede (puedeCerrarSinD105), marcó la casilla y dio un motivo válido; el cuerpo es {sinD105:true, motivo}.
     * Los demás bloqueantes mantienen el comportamiento previo (aptoParaCerrar). Los demás casos envían {}.
     */
    function estadoCierre(prevalidacion, sinD105, motivo) {
        const p = prevalidacion || {};
        const bloqueo = p.bloqueoD105 === true;
        const otros = (p.bloqueantes || []).filter(m => String(m).indexOf('D-105') < 0);
        const aptoSinD105 = bloqueo ? otros.length === 0 : p.aptoParaCerrar === true;
        const puede = p.puedeCerrarSinD105 === true;
        const base = {
            mostrarExcepcion: bloqueo && puede && otros.length === 0,
            mensajeD105: bloqueo ? MENSAJE_D105 : null
        };
        if (!bloqueo) {
            return Object.assign(base, { habilitado: p.aptoParaCerrar === true, cuerpo: {}, error: null });
        }
        if (!aptoSinD105 || !puede) {
            return Object.assign(base, { habilitado: false, cuerpo: null, error: null });
        }
        if (!sinD105) {
            return Object.assign(base, { habilitado: false, cuerpo: null, error: null });
        }
        const v = validarMotivo(motivo);
        if (!v.valido) return Object.assign(base, { habilitado: false, cuerpo: null, error: v.mensaje });
        return Object.assign(base, { habilitado: true, cuerpo: { sinD105: true, motivo: v.motivo }, error: null });
    }

    function contadorMotivo(motivo) {
        const n = (motivo === null || motivo === undefined) ? 0 : String(motivo).length;
        return n + '/300';
    }

    global.PeriodosCierre = { MENSAJE_D105, validarMotivo, estadoCierre, contadorMotivo };
})(typeof window !== 'undefined' ? window : globalThis);

let periodoSeleccionado = { anio: null, mes: null, etiqueta: '' };
let prevalidacionActual = null;

function simboloMonedaPeriodos() {
    const tabla = document.getElementById('tablaPeriodos');
    return tabla?.dataset?.simbolo || '₡';
}

function formatearMontoPeriodo(valor) {
    const num = Number(valor || 0);
    return simboloMonedaPeriodos() + num.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

async function abrirModalCerrar(anio, mes, etiqueta) {
    periodoSeleccionado = { anio: Number(anio), mes: Number(mes), etiqueta };
    document.getElementById('cerrarEtiqueta').textContent = etiqueta;
    const body = document.getElementById('cerrarContenido');
    const btn = document.getElementById('btnConfirmarCierre');
    btn.disabled = true;
    body.textContent = 'Validando período...';

    const modal = bootstrap.Modal.getOrCreateInstance(document.getElementById('modalCerrarPeriodo'));
    modal.show();

    try {
        const resp = await httpGet(`/api/contabilidad/periodos/${periodoSeleccionado.anio}/${periodoSeleccionado.mes}/prevalidacion`, {
            showLoading: false
        });
        const data = resp?.data || resp;
        body.innerHTML = '';

        const resumen = document.createElement('div');
        resumen.className = 'mb-3 small';
        resumen.textContent = `Asientos contabilizados: ${data.cantidadAsientosContabilizados} | Debe: ${formatearMontoPeriodo(data.totalDebe)} | Haber: ${formatearMontoPeriodo(data.totalHaber)}`;
        body.appendChild(resumen);

        prevalidacionActual = data;
        if (data.bloqueoD105) {
            const aviso = document.createElement('div');
            aviso.className = 'alert alert-warning';
            aviso.id = 'cerrarAvisoD105';
            aviso.textContent = PeriodosCierre.MENSAJE_D105;
            body.appendChild(aviso);
        }
        if (data.aptoParaCerrar) {
            const ok = document.createElement('div');
            ok.className = 'alert alert-success mb-0';
            ok.textContent = 'Todas las prevalidaciones se cumplen. Al cerrar se guardará la foto de totales y el período quedará bloqueado.';
            body.appendChild(ok);
        } else {
            const alerta = document.createElement('div');
            alerta.className = 'alert alert-danger mb-0';
            const titulo = document.createElement('strong');
            titulo.textContent = 'No se puede cerrar el período:';
            alerta.appendChild(titulo);
            const ul = document.createElement('ul');
            ul.className = 'mb-0 mt-2';
            (data.bloqueantes || []).forEach(msg => {
                const li = document.createElement('li');
                li.textContent = msg;
                ul.appendChild(li);
            });
            alerta.appendChild(ul);
            body.appendChild(alerta);
        }
        if (PeriodosCierre.estadoCierre(data, false, '').mostrarExcepcion) {
            body.appendChild(crearBloqueExcepcionD105());
        }
        actualizarEstadoCierre();
    } catch (e) {
        body.textContent = 'No se pudo prevalidar el período.';
    }
}

function crearBloqueExcepcionD105() {
    const cont = document.createElement('div');
    cont.className = 'mt-3 border rounded p-3';
    cont.id = 'bloqueExcepcionD105';
    cont.innerHTML = '<div class="form-check mb-2">' +
        '<input class="form-check-input" type="checkbox" id="chkSinD105">' +
        '<label class="form-check-label fw-semibold" for="chkSinD105">Cerrar sin D-105</label></div>' +
        '<div id="grupoMotivoSinD105" style="display:none">' +
        '<label class="form-label small" for="txtMotivoSinD105">Motivo (10 a 300 caracteres, queda en el historial del período)</label>' +
        '<textarea id="txtMotivoSinD105" class="form-control" rows="3" maxlength="300"></textarea>' +
        '<div class="d-flex justify-content-between small"><span class="text-danger" id="errorMotivoSinD105"></span>' +
        '<span class="text-muted" id="contadorMotivoSinD105">0/300</span></div></div>';
    cont.querySelector('#chkSinD105').addEventListener('change', actualizarEstadoCierre);
    cont.querySelector('#txtMotivoSinD105').addEventListener('input', actualizarEstadoCierre);
    return cont;
}

function actualizarEstadoCierre() {
    const chk = document.getElementById('chkSinD105');
    const txt = document.getElementById('txtMotivoSinD105');
    const marcado = !!(chk && chk.checked);
    const motivo = txt ? txt.value : '';
    const est = PeriodosCierre.estadoCierre(prevalidacionActual, marcado, motivo);
    const grupo = document.getElementById('grupoMotivoSinD105');
    if (grupo) grupo.style.display = marcado ? 'block' : 'none';
    const contador = document.getElementById('contadorMotivoSinD105');
    if (contador) contador.textContent = PeriodosCierre.contadorMotivo(motivo);
    const err = document.getElementById('errorMotivoSinD105');
    if (err) err.textContent = (marcado && motivo.trim() !== '') ? (est.error || '') : '';
    document.getElementById('btnConfirmarCierre').disabled = !est.habilitado;
}

function mostrarErrorCierre(mensaje) {
    const body = document.getElementById('cerrarContenido');
    let el = document.getElementById('errorCierrePeriodo');
    if (!el) {
        el = document.createElement('div');
        el.className = 'alert alert-danger mt-3 mb-0';
        el.id = 'errorCierrePeriodo';
        body.appendChild(el);
    }
    el.textContent = mensaje;
}

async function confirmarCierrePeriodo() {
    const chk = document.getElementById('chkSinD105');
    const txt = document.getElementById('txtMotivoSinD105');
    const est = PeriodosCierre.estadoCierre(prevalidacionActual, !!(chk && chk.checked), txt ? txt.value : '');
    if (!est.habilitado) return;
    try {
        await httpPost(`/api/contabilidad/periodos/${periodoSeleccionado.anio}/${periodoSeleccionado.mes}/cerrar`, est.cuerpo);
        showToast('success', `Período ${periodoSeleccionado.etiqueta} cerrado exitosamente`);
        setTimeout(() => location.reload(), 900);
    } catch (e) {
        // Toast ya mostrado por common.js (409 D-105 pendiente, 400 motivo, 403 sin permiso); se repite en el modal
        if (e && e.message) mostrarErrorCierre(e.message);
    }
}

function abrirModalReabrir(anio, mes, etiqueta) {
    periodoSeleccionado = { anio: Number(anio), mes: Number(mes), etiqueta };
    document.getElementById('reabrirEtiqueta').textContent = etiqueta;
    document.getElementById('txtMotivoReapertura').value = '';
    const err = document.getElementById('errorMotivoReapertura');
    err.textContent = '';
    err.style.display = 'none';
    bootstrap.Modal.getOrCreateInstance(document.getElementById('modalReabrirPeriodo')).show();
}

async function confirmarReaperturaPeriodo() {
    const motivo = (document.getElementById('txtMotivoReapertura').value || '').trim();
    const err = document.getElementById('errorMotivoReapertura');
    if (motivo.length < 10 || motivo.length > 300) {
        err.textContent = 'El motivo es obligatorio y debe tener entre 10 y 300 caracteres.';
        err.style.display = 'block';
        return;
    }
    err.textContent = '';
    err.style.display = 'none';
    try {
        await httpPost(`/api/contabilidad/periodos/${periodoSeleccionado.anio}/${periodoSeleccionado.mes}/reabrir`, { motivo });
        showToast('success', `Período ${periodoSeleccionado.etiqueta} reabierto exitosamente`);
        setTimeout(() => location.reload(), 900);
    } catch (e) {
        // Error ya mostrado por common.js
    }
}

async function verFotoPeriodo(anio, mes, etiqueta) {
    document.getElementById('fotoEtiqueta').textContent = etiqueta;
    const cont = document.getElementById('fotoContenido');
    cont.textContent = 'Cargando foto...';
    bootstrap.Modal.getOrCreateInstance(document.getElementById('modalFotoPeriodo')).show();

    try {
        const resp = await httpGet(`/api/contabilidad/periodos/${Number(anio)}/${Number(mes)}/foto`, { showLoading: false });
        const filas = resp?.data || resp || [];
        cont.innerHTML = '';
        if (!filas.length) {
            cont.textContent = 'No hay foto registrada para este período.';
            return;
        }
        const table = document.createElement('table');
        table.className = 'table table-sm table-hover align-middle mb-0';
        const thead = document.createElement('thead');
        thead.className = 'table-light';
        thead.innerHTML = '<tr><th>Código</th><th>Cuenta</th><th class="text-end">Debe</th><th class="text-end">Haber</th><th class="text-end">Saldo Deudor</th><th class="text-end">Saldo Acreedor</th></tr>';
        table.appendChild(thead);

        const tbody = document.createElement('tbody');
        filas.forEach(f => {
            const tr = document.createElement('tr');
            if (f.esTotalGeneral) tr.className = 'table-light fw-bold';
            const celdas = [
                f.esTotalGeneral ? '' : (f.cuentaCodigo || ''),
                f.cuentaNombre || '',
                formatearMontoPeriodo(f.totalDebe),
                formatearMontoPeriodo(f.totalHaber),
                formatearMontoPeriodo(f.saldoDeudor),
                formatearMontoPeriodo(f.saldoAcreedor)
            ];
            celdas.forEach((txt, idx) => {
                const td = document.createElement('td');
                if (idx >= 2) td.className = 'text-end';
                td.textContent = txt;
                tr.appendChild(td);
            });
            tbody.appendChild(tr);
        });
        table.appendChild(tbody);
        cont.appendChild(table);
    } catch (e) {
        cont.textContent = 'No se pudo cargar la foto del período.';
    }
}

// ============================================
// CIERRE ANUAL (ADR-080 §5)
// ============================================

let anioCierreSeleccionado = null;

async function confirmarCierreAnual(anio) {
    const anioNum = Number(anio);
    const { isConfirmed } = await Swal.fire({
        title: `¿Ejecutar cierre anual ${anioNum}?`,
        text: `Se contabilizarán el asiento de cierre al 31-12-${anioNum} y el traslado al 01-01-${anioNum + 1}.`,
        icon: 'warning',
        showCancelButton: true,
        confirmButtonText: 'Sí, cerrar año',
        cancelButtonText: 'Cancelar'
    });
    if (!isConfirmed) return;
    try {
        await httpPost(`/api/contabilidad/cierre-anual/${anioNum}/cerrar`, {});
        showToast('success', `Cierre anual ${anioNum} ejecutado exitosamente`);
        setTimeout(() => location.reload(), 900);
    } catch (e) {
        // Error ya mostrado por common.js
    }
}

function abrirModalRevertirCierreAnual(anio) {
    anioCierreSeleccionado = Number(anio);
    document.getElementById('revertirAnualEtiqueta').textContent = String(anioCierreSeleccionado);
    document.getElementById('txtMotivoReversionAnual').value = '';
    const err = document.getElementById('errorMotivoReversionAnual');
    err.textContent = '';
    err.style.display = 'none';
    bootstrap.Modal.getOrCreateInstance(document.getElementById('modalRevertirCierreAnual')).show();
}

async function confirmarReversionCierreAnual() {
    const motivo = (document.getElementById('txtMotivoReversionAnual').value || '').trim();
    const err = document.getElementById('errorMotivoReversionAnual');
    if (motivo.length < 10 || motivo.length > 300) {
        err.textContent = 'El motivo es obligatorio y debe tener entre 10 y 300 caracteres.';
        err.style.display = 'block';
        return;
    }
    err.textContent = '';
    err.style.display = 'none';
    try {
        await httpPost(`/api/contabilidad/cierre-anual/${anioCierreSeleccionado}/revertir`, { motivo });
        showToast('success', `Cierre anual ${anioCierreSeleccionado} revertido exitosamente`);
        setTimeout(() => location.reload(), 900);
    } catch (e) {
        // Error ya mostrado por common.js
    }
}
