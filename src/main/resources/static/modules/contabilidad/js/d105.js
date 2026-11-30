/**
 * T-070 (criterio 13): comparación del total del mes según gastos_entradas, que se digita a mano y no se persiste, contra
 * el total de compras incluidas del mes del D-105. Todo es del lado del navegador. Las funciones puras se exponen en
 * window.D105UI para probarlas con node --test sin DOM real. Los montos se comparan en céntimos enteros.
 */
(function (global) {
    'use strict';

    /** Céntimos de un monto digitado («1234.56» o «1.234,56»); null si no es un número válido. */
    function aCentimos(valor) {
        if (valor === null || valor === undefined) return null;
        let t = String(valor).trim().replace(/[₡\s]/g, '');
        if (t === '') return null;
        if (/,/.test(t) && /\./.test(t)) {
            t = t.lastIndexOf(',') > t.lastIndexOf('.') ? t.replace(/\./g, '').replace(',', '.') : t.replace(/,/g, '');
        } else if (/,/.test(t)) {
            t = /^-?\d{1,3}(,\d{3})+$/.test(t) ? t.replace(/,/g, '') : t.replace(',', '.');
        }
        if (!/^-?\d+(\.\d+)?$/.test(t)) return null;
        return Math.round(parseFloat(t) * 100);
    }

    /**
     * @param {string|number} gastos total del mes digitado (gastos_entradas)
     * @param {string|number} incluidas total de compras incluidas del D-105 en el mes
     * @returns {{valido: boolean, diferencia: number, diferenciaTexto: string, cuadra: boolean}}
     *   diferencia = gastos − incluidas, en colones con dos decimales
     */
    function compararGastos(gastos, incluidas) {
        const g = aCentimos(gastos);
        const i = aCentimos(incluidas);
        if (g === null || i === null) return { valido: false, diferencia: 0, diferenciaTexto: '', cuadra: false };
        const d = g - i;
        return { valido: true, diferencia: d / 100, diferenciaTexto: (d / 100).toFixed(2), cuadra: d === 0 };
    }

    global.D105UI = { aCentimos, compararGastos };

    const doc = global.document;
    if (!doc || typeof doc.addEventListener !== 'function') return;

    function porId(id) { return doc.getElementById(id); }

    function iniciar() {
        const modo = porId('d105Modo');
        if (modo) {
            const alternar = () => {
                const mensual = modo.value === 'mensual';
                porId('d105GrupoTrimestre').classList.toggle('d-none', mensual);
                porId('d105GrupoMes').classList.toggle('d-none', !mensual);
            };
            modo.addEventListener('change', alternar);
            alternar();
        }
        const entrada = porId('d105GastosEntradas');
        const total = porId('d105TotalIncluidas');
        const salida = porId('d105DiferenciaGastos');
        if (!entrada || !total || !salida) return;
        const actualizar = () => {
            const r = compararGastos(entrada.value, total.getAttribute('data-total'));
            salida.classList.remove('alert-secondary', 'alert-success', 'alert-danger');
            if (!r.valido) {
                salida.classList.add('alert-secondary');
                salida.textContent = 'Ingrese el total del mes según gastos_entradas para ver la diferencia.';
            } else if (r.cuadra) {
                salida.classList.add('alert-success');
                salida.textContent = 'Sin diferencia: el total coincide con las compras incluidas del mes.';
            } else {
                salida.classList.add('alert-danger');
                salida.textContent = 'Diferencia (gastos_entradas − compras incluidas): ₡' + r.diferenciaTexto;
            }
        };
        entrada.addEventListener('input', actualizar);
        actualizar();
    }

    doc.addEventListener('DOMContentLoaded', iniciar);
})(typeof window !== 'undefined' ? window : globalThis);
