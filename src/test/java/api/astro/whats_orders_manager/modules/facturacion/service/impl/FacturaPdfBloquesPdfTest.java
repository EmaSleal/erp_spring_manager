package api.astro.whats_orders_manager.modules.facturacion.service.impl;

import api.astro.whats_orders_manager.modules.cliente.model.Cliente;
import api.astro.whats_orders_manager.modules.configuracion.model.ConfiguracionEmpresa;
import api.astro.whats_orders_manager.modules.configuracion.model.Empresa;
import api.astro.whats_orders_manager.modules.configuracion.repository.CuentaBancariaRepository;
import api.astro.whats_orders_manager.modules.configuracion.service.ConfiguracionEmpresaService;
import api.astro.whats_orders_manager.modules.configuracion.service.EmpresaService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.CondicionVentaFE;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.EstadoComprobante;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MedioPagoFE;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.TipoComprobanteElectronico;
import api.astro.whats_orders_manager.modules.facturacion.electronica.model.ComprobanteElectronico;
import api.astro.whats_orders_manager.modules.facturacion.electronica.repository.ComprobanteElectronicoRepository;
import api.astro.whats_orders_manager.modules.facturacion.model.ConfiguracionFacturacion;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.LineaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.enums.TipoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.repository.NotaFacturaRepository;
import api.astro.whats_orders_manager.modules.facturacion.service.ConfiguracionFacturacionService;
import api.astro.whats_orders_manager.modules.facturacion.service.FacturaService;
import api.astro.whats_orders_manager.modules.producto.model.ArticuloMaestro;
import api.astro.whats_orders_manager.modules.producto.model.Producto;
import api.astro.whats_orders_manager.modules.regimen.enums.Regimen;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** T-075 / ADR-091: bloques Emisor, Receptor y Datos del documento en el PDF (texto extraído). */
class FacturaPdfBloquesPdfTest {

    private final FacturaService facturaService = mock(FacturaService.class);
    private final NotaFacturaRepository notaRepo = mock(NotaFacturaRepository.class);
    private final ComprobanteElectronicoRepository comprobanteRepo = mock(ComprobanteElectronicoRepository.class);
    private final ConfiguracionFacturacionService configFacturacion = mock(ConfiguracionFacturacionService.class);

    @Test
    @DisplayName("criterios 1, 2, 3, 6, 8, 9: caso FA-00040 (sin identificación, correo ni dirección)")
    void facturaReferencia() throws Exception {
        Factura f = factura(4, "FRANCISCO ANTONIO MASIS VINDAS", 1);
        f.setCreateDate(LocalDateTime.of(2026, 11, 28, 9, 15));
        f.setCondicionVentaFE(CondicionVentaFE.CONTADO);
        f.setMedioPagoFE(MedioPagoFE.TRANSFERENCIA_DEPOSITO);
        f.setSubtotal(new BigDecimal("45000.00"));
        f.setIgv(new BigDecimal("5850.00"));
        f.setTotal(new BigDecimal("50850.00"));

        String t = pdf(f);

        int emisor = t.indexOf("Emisor");
        int receptor = t.indexOf("Receptor");
        int documento = t.indexOf("Datos del documento");
        assertThat(emisor).isGreaterThanOrEqualTo(0).isLessThan(receptor);
        assertThat(receptor).isLessThan(documento);
        assertThat(t).contains("FRANCISCO ANTONIO MASIS VINDAS").doesNotContain("C4 ").doesNotContain("Cliente:")
                .contains("Fecha de emisión: 28-11-2026 09:15").doesNotContain("Fecha:").doesNotContain("Fecha de entrega")
                .contains("Condición de venta: Contado").contains("Medio de pago: Transferencia - depósito bancario")
                .doesNotContain("Plazo").doesNotContain("Vencimiento")
                .doesNotContain("Tipo Cambio").doesNotContain("Tipo de cambio")
                .doesNotContain("Correo:").doesNotContain("Dirección:")
                .doesNotContain("Contacto:").doesNotContain("Orden Compra").doesNotContain("Observ.")
                .doesNotContain("Activ Econ.").contains("Actividad económica: 4711 Venta al por menor")
                .contains("Precio unit. sin IVA").contains("Subtotal sin IVA").contains("5,850.00").contains("50,850.00")
                .contains("45,000.00");
        assertThat(t.indexOf("Actividad económica")).isEqualTo(t.lastIndexOf("Actividad económica"));
    }

    @Test
    @DisplayName("criterio 3: la fecha de emisión es la del comprobante vigente; fecha de entrega con valor se imprime")
    void fechaDelComprobanteYEntrega() throws Exception {
        Factura f = factura(4, "Cliente", 1);
        f.setCreateDate(LocalDateTime.of(2026, 11, 20, 8, 0));
        f.setFechaEntrega(java.sql.Date.valueOf("2026-11-30"));
        f.getComprobantes().add(ComprobanteElectronico.builder().id(1L).estado(EstadoComprobante.ACEPTADO)
                .tipoComprobante(TipoComprobanteElectronico.FACTURA_ELECTRONICA).vigente(true).claveNumerica("1")
                .consecutivo("2").fechaEmision(LocalDateTime.of(2026, 11, 28, 14, 5)).build());

        assertThat(pdf(f)).contains("Fecha de emisión: 28-11-2026 14:05").contains("Fecha de entrega: 30-11-2026");
    }

    @Test
    @DisplayName("criterio 4: crédito imprime plazo y vencimiento")
    void credito() throws Exception {
        Factura f = factura(4, "Cliente", 1);
        f.setCondicionVentaFE(CondicionVentaFE.CREDITO);
        f.setPlazoCredito(30);
        f.setFechaVencimiento(java.sql.Date.valueOf("2026-12-28"));

        assertThat(pdf(f)).contains("Condición de venta: Crédito").contains("Plazo: 30 días naturales")
                .contains("Vencimiento: 28-12-2026").doesNotContain("Forma Pago");
    }

    @Test
    @DisplayName("criterio 5: cliente solo con nombre y teléfono")
    void soloNombreYTelefono() throws Exception {
        Factura f = factura(4, "Cliente", 1);
        f.getCliente().setTelefono("8888-0000");

        assertThat(pdf(f)).contains("Teléfono: 8888-0000").doesNotContain("Correo:").doesNotContain("Dirección:")
                .doesNotContain("Contacto:").doesNotContain("Orden Compra").doesNotContain("Observ.");
    }

    @Test
    @DisplayName("criterio 6: en dólares se imprime el tipo de cambio")
    void tipoCambioDolares() throws Exception {
        Factura f = factura(4, "Cliente", 1);
        f.setMonedaFE(MonedaFE.USD);
        f.setTipoCambio(new BigDecimal("512.34"));

        assertThat(pdf(f)).contains("Tipo de cambio: 512.34");
    }

    @Test
    @DisplayName("criterio 7: el RTS imprime la identificación vacía y conserva lugar, título y leyenda; sin IVA")
    void rtsIdentificacionSiempre() throws Exception {
        Factura f = factura(4, "Cliente", 1);
        f.setRegimenEmisor(Regimen.SIMPLIFICADO);
        ConfiguracionFacturacion cfg = new ConfiguracionFacturacion();
        cfg.setPdfRtsTitulo("Titulo RTS");
        cfg.setPdfRtsLeyenda("Leyenda RTS");
        when(configFacturacion.getConfiguracionActiva()).thenReturn(Optional.of(cfg));

        String t = pdf(f, "Escazú, San José");

        assertThat(t).contains("Identificación:").contains("Lugar de la venta").contains("Titulo RTS")
                .contains("Leyenda RTS").doesNotContain("%IVA").doesNotContain("IVA:");
        assertThat(ocurrencias(t, "Moneda")).isEqualTo(1);
    }

    @Test
    @DisplayName("criterio 18: «Moneda» aparece una sola vez (en Datos del documento)")
    void monedaUnaVez() throws Exception {
        String t = pdf(factura(4, "Cliente", 1));

        assertThat(ocurrencias(t, "Moneda")).isEqualTo(1);
        assertThat(t).doesNotContain("Moneda:" + " Colones\nPágina");
    }

    private static int ocurrencias(String texto, String buscado) {
        return texto.split(java.util.regex.Pattern.quote(buscado), -1).length - 1;
    }

    @Test
    @DisplayName("criterio 10: «Página X de Y» con la página real")
    void paginas() throws Exception {
        Factura f = factura(4, "Cliente", 45);

        String t = pdf(f);

        assertThat(t).contains("Página 1 de 2").contains("Página 2 de 2");
    }

    @Test
    @DisplayName("criterio 11: la nota de crédito usa los bloques, sin fecha de entrega, con Referencia")
    void notaCredito() throws Exception {
        Factura f = factura(4, "Cliente", 1);
        f.setFechaEntrega(java.sql.Date.valueOf("2026-11-30"));
        NotaFactura n = new NotaFactura();
        n.setId(5L);
        n.setFactura(f);
        n.setTipo(TipoNotaFactura.CREDITO);
        n.setFechaEmision(LocalDateTime.of(2026, 12, 1, 16, 45));
        n.setMoneda("CRC");
        n.setLineas(new ArrayList<>());
        when(notaRepo.findById(5L)).thenReturn(Optional.of(n));
        when(comprobanteRepo.findFirstByNotaFactura_IdAndVigenteTrue(5L)).thenReturn(Optional.empty());

        String t = text(service(null).generarPdfNotaCredito(5L));

        assertThat(t).contains("Emisor").contains("Receptor").contains("Datos del documento")
                .contains("Fecha de emisión: 01-12-2026 16:45").doesNotContain("Fecha de entrega").contains("Referencia");
        assertThat(ocurrencias(t, "Moneda")).isEqualTo(1);
    }

    // ─── helpers ──────────────────────────────────────────────────────────────

    private static Factura factura(int idCliente, String nombre, int numLineas) {
        Cliente c = new Cliente();
        c.setIdCliente(idCliente);
        c.setNombre(nombre);
        Factura f = new Factura();
        f.setIdFactura(40);
        f.setNumeroFactura("FA-00040");
        f.setCliente(c);
        f.setRegimenEmisor(Regimen.GENERAL);
        f.setSubtotal(new BigDecimal("100.00"));
        f.setIgv(new BigDecimal("13.00"));
        f.setTotal(new BigDecimal("113.00"));
        f.setMonedaFE(MonedaFE.CRC);
        f.setAnulada(false);
        List<LineaFactura> lineas = new ArrayList<>();
        for (int i = 1; i <= numLineas; i++) {
            ArticuloMaestro m = new ArticuloMaestro();
            m.setDescripcion("Articulo " + i);
            Producto p = new Producto();
            p.setArticuloMaestro(m);
            LineaFactura l = new LineaFactura();
            l.setNumeroLinea(i);
            l.setProducto(p);
            l.setCantidad(1);
            l.setPrecioUnitario(new BigDecimal("100.00"));
            l.setSubtotal(new BigDecimal("100.00"));
            lineas.add(l);
        }
        f.setLineas(lineas);
        return f;
    }

    private String pdf(Factura f) throws Exception {
        return pdf(f, null);
    }

    private String pdf(Factura f, String lugar) throws Exception {
        when(facturaService.findById(f.getIdFactura())).thenReturn(Optional.of(f));
        return text(service(lugar).generarPdfFactura(f.getIdFactura()));
    }

    private FacturaPdfServiceImpl service(String lugar) {
        EmpresaService empresaService = mock(EmpresaService.class);
        ConfiguracionEmpresaService configuracionService = mock(ConfiguracionEmpresaService.class);
        CuentaBancariaRepository cuentas = mock(CuentaBancariaRepository.class);
        LugarVentaResolver lugarVenta = mock(LugarVentaResolver.class);
        when(lugarVenta.lugarDe(any())).thenReturn(lugar);
        Empresa empresa = new Empresa();
        empresa.setIdEmpresa(1);
        when(empresaService.getEmpresaPrincipal()).thenReturn(empresa);
        ConfiguracionEmpresa cfg = new ConfiguracionEmpresa();
        cfg.setRazonSocial("EMANUEL SOTO LEAL");
        cfg.setNumeroIdentificacion("3101234567");
        cfg.setCodigoActividad("4711");
        cfg.setDescripcionActividad("Venta al por menor");
        when(configuracionService.obtenerOCrearConfiguracion()).thenReturn(cfg);
        when(cuentas.findByEmpresaIdEmpresaAndActivaTrue(1)).thenReturn(List.of());
        return new FacturaPdfServiceImpl(facturaService, empresaService, configuracionService, cuentas,
                mock(UsuarioService.class), notaRepo, comprobanteRepo, configFacturacion, lugarVenta);
    }

    private static String text(byte[] bytes) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (PdfDocument doc = new PdfDocument(new PdfReader(new ByteArrayInputStream(bytes)))) {
            for (int i = 1; i <= doc.getNumberOfPages(); i++) {
                sb.append(PdfTextExtractor.getTextFromPage(doc.getPage(i))).append('\n');
            }
        }
        return sb.toString();
    }
}
