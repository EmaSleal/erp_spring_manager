// ============================================
// PERÍODOS CONTABLES Y CIERRE MENSUAL (ADR-079)
// ============================================

let periodoSeleccionado = { anio: null, mes: null, etiqueta: '' };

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

        if (data.aptoParaCerrar) {
            const ok = document.createElement('div');
            ok.className = 'alert alert-success mb-0';
            ok.textContent = 'Todas las prevalidaciones se cumplen. Al cerrar se guardará la foto de totales y el período quedará bloqueado.';
            body.appendChild(ok);
            btn.disabled = false;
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
            btn.disabled = true;
        }
    } catch (e) {
        body.textContent = 'No se pudo prevalidar el período.';
    }
}

async function confirmarCierrePeriodo() {
    try {
        await httpPost(`/api/contabilidad/periodos/${periodoSeleccionado.anio}/${periodoSeleccionado.mes}/cerrar`, {});
        showToast('success', `Período ${periodoSeleccionado.etiqueta} cerrado exitosamente`);
        setTimeout(() => location.reload(), 900);
    } catch (e) {
        // Error ya mostrado por common.js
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
