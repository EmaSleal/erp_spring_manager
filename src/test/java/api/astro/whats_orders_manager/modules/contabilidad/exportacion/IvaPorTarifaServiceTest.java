package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.configuracion.service.ParametroSistemaService;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TratamientoIvaCompra;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.IvaMes;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaPorPagarRepository;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.enums.TipoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.LineaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.LineaNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.repository.NotaFacturaRepository;
import api.astro.whats_orders_manager.modules.facturacion.service.CalculadoraImpuestoService;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import api.astro.whats_orders_manager.modules.producto.model.Producto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * T-068 (ADR-082 §2, ADR-050): IVA por tarifa de un mes general: las ventas recalculadas con la calculadora existente, las
 * notas de crédito aplicadas en su mes de atribución y las compras por código de tarifa y tratamiento.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-068 — IVA por tarifa: ventas recalculadas, notas por mes de atribución y compras por tratamiento")
class IvaPorTarifaServiceTest {

    private static final YearMonth NOV = YearMonth.of(2026, 11);
    private static final LocalDate DESDE = LocalDate.of(2026, 11, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 11, 30);

    @Mock private PoliticaRegimenReporte regimen;
    @Mock private AsientoContableRepository asientos;
    @Mock private ParametroSistemaService parametros;
    @Mock private NotaFacturaRepository notas;
    @Mock private CuentaPorPagarRepository compras;

    private IvaPorTarifaService servicio;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(parametros.obtenerValorDecimal(any(), any())).thenReturn(new BigDecimal("13"));
        servicio = new IvaPorTarifaService(regimen, asientos, new CalculadoraImpuestoService(parametros), notas, compras);
        org.mockito.Mockito.lenient().when(regimen.mesesGenerales(DESDE, HASTA)).thenReturn(List.of(NOV));
    }

    @Test
    @DisplayName("sin meses generales no hay reporte de IVA (null)")
    void sinMesesGenerales() {
        when(regimen.mesesGenerales(DESDE, HASTA)).thenReturn(List.of());
        assertThat(servicio.calcular(DESDE, HASTA)).isNull();
    }

    @Test
    @DisplayName("las ventas se desglosan por tarifa con la calculadora y el IVA recalculado iguala al registrado")
    void ventasPorTarifa() {
        when(asientos.findFacturasConVentaVigente(DESDE, HASTA)).thenReturn(List.of(factura("134.00")));
        IvaMes mes = servicio.calcular(DESDE, HASTA).meses().get(0);

        assertThat(mes.ventas()).hasSize(3);
        assertThat(mes.ventas()).extracting(v -> v.tarifa().toPlainString()).containsExactly("0", "4", "13");
        assertThat(mes.ventas().get(0).base()).isEqualByComparingTo("200.00");
        assertThat(mes.ventas().get(1).iva()).isEqualByComparingTo("4.00");
        assertThat(mes.ventas().get(2).base()).isEqualByComparingTo("1000.00");
        assertThat(mes.ventas().get(2).iva()).isEqualByComparingTo("130.00");
        assertThat(mes.ivaVentasRecalculado()).isEqualByComparingTo("134.00").isEqualByComparingTo(mes.ivaVentasRegistrado());
    }

    @Test
    @DisplayName("si el IVA registrado en la factura no coincide con el recalculado, las dos sumas difieren")
    void ivaRegistradoDistinto() {
        when(asientos.findFacturasConVentaVigente(DESDE, HASTA)).thenReturn(List.of(factura("150.00")));
        IvaMes mes = servicio.calcular(DESDE, HASTA).meses().get(0);
        assertThat(mes.ivaVentasRecalculado()).isEqualByComparingTo("134.00");
        assertThat(mes.ivaVentasRegistrado()).isEqualByComparingTo("150.00");
    }

    @Test
    @DisplayName("una factura en dólares se convierte a colones con su tipo de cambio")
    void facturaEnDolares() {
        Factura f = factura("134.00");
        f.setMonedaFE(MonedaFE.USD);
        f.setTipoCambio(new BigDecimal("500"));
        when(asientos.findFacturasConVentaVigente(DESDE, HASTA)).thenReturn(List.of(f));
        IvaMes mes = servicio.calcular(DESDE, HASTA).meses().get(0);
        assertThat(mes.ivaVentasRecalculado()).isEqualByComparingTo("67000.00");
        assertThat(mes.ventas().get(2).iva()).isEqualByComparingTo("65000.00");
    }

    @Test
    @DisplayName("las notas de crédito aplicadas se toman del mes de atribución y se agrupan por tarifa")
    void notasEnSuMesDeAtribucion() {
        NotaFactura nota = new NotaFactura();
        nota.setMoneda("CRC");
        LineaNotaFactura l = new LineaNotaFactura();
        l.setTarifaIva(new BigDecimal("13.00"));
        l.setSubtotal(new BigDecimal("100.00"));
        l.setMontoIva(new BigDecimal("13.00"));
        nota.setLineas(new ArrayList<>(List.of(l)));
        when(notas.findByTipoAndEstadoAndPeriodoFiscalAtribucion(TipoNotaFactura.CREDITO, EstadoNotaFactura.APLICADA, "2026-11"))
            .thenReturn(List.of(nota));
        IvaMes mes = servicio.calcular(DESDE, HASTA).meses().get(0);
        assertThat(mes.notasCredito()).singleElement().satisfies(n -> {
            assertThat(n.tarifa()).isEqualByComparingTo("13");
            assertThat(n.base()).isEqualByComparingTo("100.00");
            assertThat(n.iva()).isEqualByComparingTo("13.00");
        });
    }

    @Test
    @DisplayName("las compras no anuladas se agrupan por código de tarifa y tratamiento con IVA acreditable y no acreditable")
    void comprasPorTarifaYTratamiento() {
        CuentaPorPagar cxp = new CuentaPorPagar();
        cxp.setMoneda(MonedaFE.CRC);
        cxp.setLineas(new ArrayList<>(List.of(
            lineaCompra("08", TratamientoIvaCompra.PLENO, "1000", "130", "130", "0"),
            lineaCompra("08", TratamientoIvaCompra.PLENO, "500", "65", "65", "0"),
            lineaCompra("08", TratamientoIvaCompra.NO_ACREDITABLE, "100", "13", "0", "13"))));
        when(compras.findParaIvaPorTarifa(DESDE, HASTA, EstadoCuentaPorPagar.ANULADA)).thenReturn(List.of(cxp));
        IvaMes mes = servicio.calcular(DESDE, HASTA).meses().get(0);
        assertThat(mes.compras()).hasSize(2);
        assertThat(mes.compras().get(0).tratamiento()).isEqualTo("NO_ACREDITABLE");
        assertThat(mes.compras().get(0).ivaNoAcreditable()).isEqualByComparingTo("13");
        assertThat(mes.compras().get(1).tratamiento()).isEqualTo("PLENO");
        assertThat(mes.compras().get(1).base()).isEqualByComparingTo("1500");
        assertThat(mes.compras().get(1).ivaAcreditable()).isEqualByComparingTo("195");
    }

    private static CuentaPorPagarLinea lineaCompra(String tarifa, TratamientoIvaCompra t, String base, String iva,
                                                   String acreditable, String noAcreditable) {
        return CuentaPorPagarLinea.builder().codigoTarifa(tarifa).tratamiento(t).base(new BigDecimal(base))
            .iva(new BigDecimal(iva)).ivaAcreditable(new BigDecimal(acreditable))
            .ivaNoAcreditable(new BigDecimal(noAcreditable)).build();
    }

    /** Factura con tres líneas: 13 % con IVA incluido (1130), exenta (200) y 4 % sin IVA incluido (100). */
    private static Factura factura(String igvRegistrado) {
        Factura f = new Factura();
        f.setMonedaFE(MonedaFE.CRC);
        f.setIgv(new BigDecimal(igvRegistrado));
        f.setLineas(new ArrayList<>(List.of(
            linea(f, "1130.00", true, null, true),
            linea(f, "200.00", false, null, true),
            linea(f, "100.00", true, new BigDecimal("4"), false))));
        return f;
    }

    @SuppressWarnings("deprecation")
    private static LineaFactura linea(Factura f, String subtotal, boolean gravado, BigDecimal porcentaje, boolean incluyeIva) {
        Producto p = new Producto();
        p.setGravado(gravado);
        p.setPorcentajeImpuesto(porcentaje);
        p.setPrecioIncluyeIva(incluyeIva);
        LineaFactura l = new LineaFactura();
        l.setFactura(f);
        l.setProducto(p);
        l.setSubtotal(new BigDecimal(subtotal));
        return l;
    }
}
