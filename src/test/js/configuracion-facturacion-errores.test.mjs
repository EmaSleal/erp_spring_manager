// T-077 criterio 4: configuracion-facturacion.js muestra el mensaje del servidor (p. ej. 409 CONFLICT al
// intentar retroceder la secuencia) en lugar de ocultarlo tras un texto genérico.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const CODIGO_FACTURACION = fs.readFileSync(
    path.join(raiz, 'src/main/resources/static/modules/configuracion/js/configuracion-facturacion.js'),
    'utf8'
);

function crearEntorno(putImpl, alertas) {
    const els = {};
    const el = (id) => (els[id] ||= { id, value: '', checked: false, addEventListener() {} });
    const ctx = {
        window: {},
        document: { getElementById: el, addEventListener() {} },
        Configuracion: {
            get: async () => ({ success: true, data: {} }),
            put: putImpl,
            post: putImpl,
            validarFormulario: () => true,
            mostrarAlertaEn: (cont, tipo, msg) => alertas.push({ cont, tipo, msg })
        },
        setTimeout: () => 0,
        console: { log() {}, error() {} }
    };
    vm.createContext(ctx);
    vm.runInContext(CODIGO_FACTURACION, ctx);
    el('idConfiguracionFacturacion').value = '1';
    el('serieFactura').value = 'FA';
    el('numeroInicial').value = '1';
    el('numeroActual').value = '40';
    el('formatoNumero').value = '{serie}-{numero}';
    el('moneda').value = 'CRC';
    el('simboloMoneda').value = '₡';
    el('decimales').value = '2';
    el('pdfRtsTitulo').value = 'Factura RTS';
    return ctx;
}

test('configuracion-facturacion: al recibir 409 del servidor muestra error.message', async () => {
    const alertas = [];
    const mensajeServidor = 'No se puede retroceder el número actual a 40: ya se emitieron facturas hasta el consecutivo 40';
    const ctx = crearEntorno(async () => {
        const err = new Error(mensajeServidor);
        err.status = 409;
        throw err;
    }, alertas);

    await vm.runInContext('ConfiguracionFacturacion', ctx).guardarConfiguracion();

    assert.equal(alertas.length, 1);
    assert.equal(alertas[0].cont, 'alert-facturacion-container');
    assert.equal(alertas[0].tipo, 'danger');
    assert.equal(alertas[0].msg, mensajeServidor);
});

test('configuracion-facturacion: si el error no trae mensaje usa el texto de respaldo', async () => {
    const alertas = [];
    const ctx = crearEntorno(async () => {
        throw new Error('');
    }, alertas);

    await vm.runInContext('ConfiguracionFacturacion', ctx).guardarConfiguracion();

    assert.equal(alertas.length, 1);
    assert.equal(alertas[0].msg, 'Error al guardar. Por favor intenta nuevamente.');
});
