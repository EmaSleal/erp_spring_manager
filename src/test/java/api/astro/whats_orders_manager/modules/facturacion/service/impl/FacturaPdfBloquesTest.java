package api.astro.whats_orders_manager.modules.facturacion.service.impl;

import api.astro.whats_orders_manager.modules.facturacion.service.impl.FacturaPdfBloques.Campo;
import api.astro.whats_orders_manager.modules.facturacion.service.impl.FacturaPdfBloques.DatosDocumento;
import api.astro.whats_orders_manager.modules.facturacion.service.impl.FacturaPdfBloques.DatosReceptor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** ADR-091: regla de campos vacíos y excepción de la identificación en el comprobante del RTS. */
class FacturaPdfBloquesTest {

    private static List<String> etiquetas(List<Campo> campos) {
        return campos.stream().map(Campo::etiqueta).toList();
    }

    @Test
    @DisplayName("receptor solo con nombre y teléfono: no salen identificación, correo ni dirección")
    void receptorOmiteVacios() {
        DatosReceptor r = new DatosReceptor("FRANCISCO", "", null, "8888-0000", "  ");

        assertThat(etiquetas(FacturaPdfBloques.camposReceptor(r, false))).containsExactly("Nombre", "Teléfono");
    }

    @Test
    @DisplayName("RTS: la identificación del receptor sale siempre, aunque esté vacía; el resto sigue omitiéndose")
    void rtsImprimeIdentificacionVacia() {
        DatosReceptor r = new DatosReceptor("FRANCISCO", null, null, null, null);

        List<Campo> campos = FacturaPdfBloques.camposReceptor(r, true);

        assertThat(etiquetas(campos)).containsExactly("Nombre", "Identificación");
        assertThat(campos.get(1).valor()).isEmpty();
    }

    @Test
    @DisplayName("receptor completo: todos los campos, en orden")
    void receptorCompleto() {
        DatosReceptor r = new DatosReceptor("A", "1", "a@b.c", "2", "Calle");

        assertThat(etiquetas(FacturaPdfBloques.camposReceptor(r, false)))
                .containsExactly("Nombre", "Identificación", "Correo", "Teléfono", "Dirección");
    }

    @Test
    @DisplayName("documento al contado en colones: sin plazo, vencimiento, tipo de cambio, orden de compra ni observaciones")
    void documentoContadoColones() {
        DatosDocumento d = new DatosDocumento("28-11-2026 10:30", null, "Contado", null, false, "30 días", "28-12-2026",
                "Colones", true, "500", "Ana", null, "");

        assertThat(etiquetas(FacturaPdfBloques.camposDocumento(d)))
                .containsExactly("Fecha de emisión", "Condición de venta", "Moneda", "Vendedor");
    }

    @Test
    @DisplayName("documento a crédito en dólares: plazo, vencimiento y tipo de cambio")
    void documentoCreditoDolares() {
        DatosDocumento d = new DatosDocumento("28-11-2026 10:30", "30-11-2026", "Crédito", "Transferencia", true,
                "30 días naturales", "28-12-2026", "Dólares", false, "512.5", "Ana", "OC-1", "Nota");

        assertThat(etiquetas(FacturaPdfBloques.camposDocumento(d))).containsExactly("Fecha de emisión",
                "Fecha de entrega", "Condición de venta", "Medio de pago", "Plazo", "Vencimiento", "Moneda",
                "Tipo de cambio", "Vendedor", "Orden de compra", "Observaciones");
    }

    @Test
    @DisplayName("emisor: nombre e identificación siempre; dirección, teléfono, correo y actividad solo con valor")
    void emisor() {
        var e = new FacturaPdfBloques.DatosEmisor("Monrachem", "Cédula Jurídica", "3101", null, "", null, "");

        assertThat(etiquetas(FacturaPdfBloques.camposEmisor(e))).containsExactly(null, "Cédula Jurídica");
    }
}
