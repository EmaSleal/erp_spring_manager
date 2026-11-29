package api.astro.whats_orders_manager.modules.contabilidad.periodo;

import api.astro.whats_orders_manager.modules.cliente.model.Cliente;
import api.astro.whats_orders_manager.modules.configuracion.model.CuentaBancaria;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.PoliticaPeriodoCerrado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.EstadoComprobante;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.electronica.event.ComprobanteNotaResueltoEvent;
import api.astro.whats_orders_manager.modules.facturacion.electronica.model.ComprobanteElectronico;
import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoPago;
import api.astro.whats_orders_manager.modules.facturacion.enums.MetodoPago;
import api.astro.whats_orders_manager.modules.facturacion.enums.ModalidadNota;
import api.astro.whats_orders_manager.modules.facturacion.model.DevolucionSaldoFavor;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.Pago;
import api.astro.whats_orders_manager.modules.facturacion.model.SaldoFavorCliente;
import api.astro.whats_orders_manager.modules.facturacion.repository.FacturaRepository;
import api.astro.whats_orders_manager.modules.facturacion.repository.NotaFacturaRepository;
import api.astro.whats_orders_manager.modules.facturacion.service.AtribucionFiscalService;
import api.astro.whats_orders_manager.modules.facturacion.service.FacturaService;
import api.astro.whats_orders_manager.modules.facturacion.service.NotaFacturaEfectos;
import api.astro.whats_orders_manager.modules.facturacion.service.SaldoFavorService;
import api.astro.whats_orders_manager.modules.facturacion.util.CalculoAplicacionSaldoFavor;
import api.astro.whats_orders_manager.modules.facturacion.util.CalculoDevolucionSaldoFavor;
import api.astro.whats_orders_manager.modules.nomina.model.DetalleNomina;
import api.astro.whats_orders_manager.modules.nomina.model.Nomina;
import api.astro.whats_orders_manager.modules.proveedores.enums.MetodoPagoProveedor;
import api.astro.whats_orders_manager.modules.proveedores.model.PagoProveedor;
import api.astro.whats_orders_manager.modules.proveedores.model.Proveedor;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Pruebas de T-064 (ADR-079, P-018, P-068): Clock en AsientoContableService, validación central en los 15 flujos,
 * política 409 vs corrimiento al primer período abierto, NotaFacturaEfectos asíncrono y fechas de reversión.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-064 — Validación central de período, 409, corrimientos y reversiones (P-068)")
class PeriodoContablePoliticaYFlujosTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);
    private static final Clock CLOCK_FIJO = Clock.fixed(HOY.atStartOfDay(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);

    @Mock private AsientoContableRepository asientoRepository;
    @Mock private DetalleAsientoRepository detalleRepository;
    @Mock private CuentaContableRepository cuentaRepository;
    @Mock private ParametroContableRepository parametroRepository;
    @Mock private PeriodoContableRepository periodoRepository;

    private ValidadorPeriodoAsiento validador;
    private AsientoContableService service;
    private CuentaContable cuentaActiva;

    @BeforeEach
    void setUp() {
        validador = new ValidadorPeriodoAsiento(periodoRepository);
        service = new AsientoContableService(
            asientoRepository, detalleRepository, cuentaRepository, parametroRepository, CLOCK_FIJO, validador);

        cuentaActiva = new CuentaContable();
        cuentaActiva.setIdCuenta(10L);
        cuentaActiva.setCodigo("1.1.01.001");
        cuentaActiva.setNombre("Caja General");
        cuentaActiva.setTipo(TipoCuenta.ACTIVO);
        cuentaActiva.setActiva(true);
        cuentaActiva.setAceptaMovimientos(true);

        lenient().when(asientoRepository.findUltimoNumeroDelAnio(anyString())).thenReturn(Optional.empty());
        lenient().when(asientoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(cuentaRepository.findById(anyLong())).thenReturn(Optional.of(cuentaActiva));
        lenient().when(cuentaRepository.countSubcuentas(anyLong())).thenReturn(0L);
        ParametroContable param = new ParametroContable();
        param.setCuentaContable(cuentaActiva);
        lenient().when(parametroRepository.findByClave(anyString())).thenReturn(Optional.of(param));
        // Octubre 2026 cerrado; noviembre y diciembre 2026 abiertos
        lenient().when(periodoRepository.existsByAnioAndMesAndEstado(2026, 10, EstadoPeriodoContable.CERRADO))
            .thenReturn(true);
    }

    // ==================== CRITERIOS 3 Y 4: CLOCK Y VALIDACIÓN CENTRAL ====================

    @Test
    @DisplayName("Criterio 3: AsientoContableService no contiene LocalDate.now() ni LocalDateTime.now()")
    void asientoContableService_sinNowDirecto() throws Exception {
        String codigo = Files.readString(Path.of(
            "src/main/java/api/astro/whats_orders_manager/modules/contabilidad/service/AsientoContableService.java"));
        assertThat(codigo).doesNotContain("LocalDate.now()");
        assertThat(codigo).doesNotContain("LocalDateTime.now()");
    }

    @Test
    @DisplayName("Criterio 4: todos los 15 flujos de escritura/contabilización/reversión pasan por validarPeriodoAsiento")
    void arquitectura_todosLos15FlujosPasanPorValidacionCentral() throws Exception {
        String codigo = Files.readString(Path.of(
            "src/main/java/api/astro/whats_orders_manager/modules/contabilidad/service/AsientoContableService.java"));

        List<String> flujosDirectos = List.of(
            "public AsientoContable crear(",
            "public AsientoContable actualizar(",
            "public AsientoContable agregarDetalle(",
            "public AsientoContable contabilizar(",
            "public void eliminar(",
            "public AsientoContable generarAsientoVenta(",
            "public AsientoContable generarAsientoNotaCredito(NotaFactura nota, AsientoContable ventaOriginal, LocalDate fecha,",
            "public AsientoContable generarAsientoPago(",
            "public AsientoContable generarAsientoAplicacionSaldoFavor(",
            "public AsientoContable generarAsientoDevolucionSaldoFavor(",
            "public AsientoContable generarAsientoReversion(AsientoContable original, String motivo, LocalDate fecha,",
            "public AsientoContable generarAsientoCompra(",
            "public AsientoContable generarAsientoPagoProveedor(PagoProveedor pago, LocalDate fechaContable,",
            "public AsientoContable generarAsientoNomina("
        );
        for (String firma : flujosDirectos) {
            int inicio = codigo.indexOf(firma);
            assertThat(inicio).as("Método presente: " + firma).isPositive();
            int fin = codigo.indexOf("\n    @Transactional", inicio + firma.length());
            String cuerpo = fin > inicio ? codigo.substring(inicio, fin) : codigo.substring(inicio);
            assertThat(cuerpo).as("Flujo valida período centralmente: " + firma)
                .contains("validarPeriodoAsiento(");
        }
        // Flujos delegantes (revertirManual y sincronizarAsientoVenta) delegan en generarAsientoReversion(..., fecha, ...)
        assertThat(codigo).contains("return generarAsientoReversion(asiento, motivo.trim(), fechaEfectiva, null);");
        assertThat(codigo).contains("generarAsientoReversion(vigente, \"Modificación de montos de la factura \" + factura.getNumeroFactura(),\n                vigente.getFecha(), null);");

        // Verificar que la validación central es una sola llamada privada
        Matcher m = Pattern.compile("private LocalDate validarPeriodoAsiento\\(").matcher(codigo);
        int definiciones = 0;
        while (m.find()) definiciones++;
        assertThat(definiciones).isEqualTo(1);
    }

    // ==================== CRITERIO 5: 409 EN PERÍODO CERRADO (UNA PRUEBA POR FLUJO) ====================

    @Test
    @DisplayName("Criterio 5a-1: asiento manual crear en mes cerrado -> 409")
    void asientoManualCrear_enMesCerrado_lanzaPeriodoCerrado() {
        assertThatThrownBy(() -> service.crear(asientoBorrador(null, LocalDate.of(2026, 10, 15))))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5a-2: asiento manual editar (desde o hacia mes cerrado) -> 409")
    void asientoManualEditar_enMesCerrado_lanzaPeriodoCerrado() {
        when(asientoRepository.findById(1L)).thenReturn(Optional.of(asientoBorrador(1L, LocalDate.of(2026, 10, 15))));
        assertThatThrownBy(() -> service.actualizar(1L, asientoBorrador(null, LocalDate.of(2026, 11, 5))))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");

        when(asientoRepository.findById(2L)).thenReturn(Optional.of(asientoBorrador(2L, LocalDate.of(2026, 11, 5))));
        assertThatThrownBy(() -> service.actualizar(2L, asientoBorrador(null, LocalDate.of(2026, 10, 20))))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5a-3: asiento manual agregarDetalle en mes cerrado -> 409")
    void asientoManualAgregarDetalle_enMesCerrado_lanzaPeriodoCerrado() {
        when(asientoRepository.findById(1L)).thenReturn(Optional.of(asientoBorrador(1L, LocalDate.of(2026, 10, 15))));
        DetalleAsiento det = new DetalleAsiento();
        det.setCuenta(cuentaActiva);
        det.setDebe(new BigDecimal("100.00"));
        assertThatThrownBy(() -> service.agregarDetalle(1L, det))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5a-4: asiento manual contabilizar en mes cerrado -> 409")
    void asientoManualContabilizar_enMesCerrado_lanzaPeriodoCerrado() {
        when(asientoRepository.findById(1L)).thenReturn(Optional.of(asientoBorrador(1L, LocalDate.of(2026, 10, 15))));
        assertThatThrownBy(() -> service.contabilizar(1L))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5a-5: asiento manual eliminar en mes cerrado -> 409")
    void asientoManualEliminar_enMesCerrado_lanzaPeriodoCerrado() {
        when(asientoRepository.findById(1L)).thenReturn(Optional.of(asientoBorrador(1L, LocalDate.of(2026, 10, 15))));
        assertThatThrownBy(() -> service.eliminar(1L))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5b-1: venta normal en mes cerrado -> PeriodoContableCerradoException")
    void venta_enMesCerrado_rechazada() {
        Factura factura = facturaBasica(100, LocalDate.of(2026, 10, 18), new BigDecimal("11300.00"));
        assertThatThrownBy(() -> service.generarAsientoVenta(factura))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5b-2 y 8: edición de factura (sincronizarAsientoVenta) en mes cerrado -> 409")
    void edicionFactura_enMesCerrado_rechazada() {
        Factura facOct = facturaBasica(502, LocalDate.of(2026, 10, 15), new BigDecimal("22600.00"));
        AsientoContable ventaOct = asientoContabilizado(92L, LocalDate.of(2026, 10, 15), TipoAsiento.AUTOMATICO_VENTA);
        when(asientoRepository.findAsientosVentaVigentes(502L)).thenReturn(List.of(ventaOct));

        assertThatThrownBy(() -> service.sincronizarAsientoVenta(facOct))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5c: cobro de cliente en mes cerrado -> PeriodoContableCerradoException")
    void cobro_enMesCerrado_rechazado() {
        Pago pago = new Pago();
        pago.setIdPago(50L);
        pago.setNumeroPago("PAG-2026-0001");
        pago.setEstado(EstadoPago.CONFIRMADO);
        pago.setMetodoPago(MetodoPago.EFECTIVO);
        pago.setFechaPago(LocalDateTime.of(2026, 10, 12, 10, 0));
        pago.setMonto(new BigDecimal("5000.00"));
        pago.setMoneda(MonedaFE.CRC);

        assertThatThrownBy(() -> service.generarAsientoPago(pago))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5d y Rev1-3: pago a proveedor independiente en mes cerrado -> PeriodoContableCerradoException")
    void pagoProveedor_enMesCerrado_rechazado() {
        CuentaPorPagar cpp = new CuentaPorPagar();
        cpp.setNumero("CXP-2026-0001");
        cpp.setMoneda(MonedaFE.CRC);
        PagoProveedor pago = new PagoProveedor();
        pago.setNumero("PP-2026-0001");
        pago.setFecha(LocalDate.of(2026, 10, 22));
        pago.setMetodoPago(MetodoPagoProveedor.EFECTIVO);
        pago.setMonto(new BigDecimal("10000.00"));
        pago.setCuentaPorPagar(cpp);

        assertThatThrownBy(() -> service.generarAsientoPagoProveedor(pago))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5e-1: aplicación de saldo a favor en mes cerrado -> PeriodoContableCerradoException")
    void aplicacionSaldoFavor_enMesCerrado_rechazada() {
        NotaFactura nota = NotaFactura.builder().id(9L).build();
        SaldoFavorCliente saldo = new SaldoFavorCliente();
        saldo.setId(3L);
        saldo.setMoneda("CRC");
        saldo.setNota(nota);
        Factura destino = facturaBasica(200, LocalDate.of(2026, 10, 20), new BigDecimal("5000.00"));
        Pago pago = new Pago();
        pago.setIdPago(70L);
        CalculoAplicacionSaldoFavor calcAp = CalculoAplicacionSaldoFavor.calcular(
            new BigDecimal("1000.00"), BigDecimal.ONE, new BigDecimal("1000.00"), BigDecimal.ONE);

        assertThatThrownBy(() -> service.generarAsientoAplicacionSaldoFavor(
                saldo, destino, pago, calcAp, LocalDate.of(2026, 10, 25)))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5e-2: devolución de saldo a favor en mes cerrado -> PeriodoContableCerradoException")
    void devolucionSaldoFavor_enMesCerrado_rechazada() {
        NotaFactura nota = NotaFactura.builder().id(9L).build();
        SaldoFavorCliente saldo = new SaldoFavorCliente();
        saldo.setId(3L);
        saldo.setMoneda("CRC");
        saldo.setNota(nota);
        DevolucionSaldoFavor dev = new DevolucionSaldoFavor();
        dev.setId(4L);
        dev.setNumeroComprobante("COMP-1");
        CuentaBancaria banco = new CuentaBancaria();
        banco.setEntidad("BCR");
        banco.setCuentaContable(cuentaActiva);
        CalculoDevolucionSaldoFavor calcDev = CalculoDevolucionSaldoFavor.calcular(
            new BigDecimal("1000.00"), BigDecimal.ONE, BigDecimal.ONE);

        assertThatThrownBy(() -> service.generarAsientoDevolucionSaldoFavor(
                dev, saldo, banco, calcDev, LocalDate.of(2026, 10, 25)))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 5f: nómina con periodoFin en mes cerrado -> PeriodoContableCerradoException")
    void nomina_enMesCerrado_rechazada() {
        DetalleNomina d = new DetalleNomina();
        d.setCcssObrero(new BigDecimal("10000.00"));
        d.setImpuestoRenta(BigDecimal.ZERO);
        d.setSolidarista(BigDecimal.ZERO);
        d.setPensionAlimentaria(BigDecimal.ZERO);
        d.setAportePatronalSolidarista(BigDecimal.ZERO);
        d.setInsRiesgosPatronal(BigDecimal.ZERO);

        Nomina nomina = Nomina.builder()
            .id(15L)
            .numero("NOM-2026-10")
            .periodoInicio(LocalDate.of(2026, 10, 1))
            .periodoFin(LocalDate.of(2026, 10, 31))
            .totalBruto(new BigDecimal("100000.00"))
            .totalNeto(new BigDecimal("90000.00"))
            .totalCcssPatronal(new BigDecimal("26000.00"))
            .build();
        nomina.setDetalles(List.of(d));

        assertThatThrownBy(() -> service.generarAsientoNomina(nomina))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    // ==================== CRITERIOS 6 Y 7: CORRIMIENTO CON TRAZABILIDAD ====================

    @Test
    @DisplayName("Criterio 6a: nota de crédito en mes cerrado se corre al día 1 del primer abierto con trazabilidad")
    void notaCredito_enMesCerrado_seCorreConTrazabilidad() {
        Factura factura = facturaBasica(300, LocalDate.of(2026, 10, 5), new BigDecimal("11300.00"));
        NotaFactura nota = NotaFactura.builder()
            .id(41L)
            .factura(factura)
            .codigoReferencia("01")
            .fechaEmision(LocalDateTime.of(2026, 10, 15, 11, 0))
            .fechaContable(LocalDate.of(2026, 10, 15))
            .subtotal(new BigDecimal("10000.00"))
            .impuesto(new BigDecimal("1300.00"))
            .total(new BigDecimal("11300.00"))
            .build();

        AsientoContable asiento = service.generarAsientoNotaCredito(
            nota, null, LocalDate.of(2026, 10, 15), new BigDecimal("11300.00"), BigDecimal.ZERO);

        assertThat(asiento.getFecha()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(asiento.getFechaOriginal()).isEqualTo(LocalDate.of(2026, 10, 15));
        assertThat(asiento.getMotivoCorrimiento()).contains("10-2026").contains("11-2026");
        assertThat(nota.getFechaEmision().toLocalDate()).isEqualTo(LocalDate.of(2026, 10, 15));
    }

    @Test
    @DisplayName("Criterio 6b: factura sustituta en mes cerrado se corre vía AtribucionFiscalService y conserva fechaEmision")
    void sustituta_enMesCerrado_seCorreConTrazabilidad() {
        AtribucionFiscalService atribucion = new AtribucionFiscalService("ORIGINAL", validador);
        LocalDate emisionCerrada = LocalDate.of(2026, 10, 20);
        LocalDate fechaContableCalculada = atribucion.fechaContable(emisionCerrada);
        assertThat(fechaContableCalculada).isEqualTo(LocalDate.of(2026, 11, 1));

        Factura original = facturaBasica(301, LocalDate.of(2026, 10, 10), new BigDecimal("11300.00"));
        Factura sustituta = facturaBasica(302, emisionCerrada, new BigDecimal("11300.00"));
        sustituta.setFacturaSustituida(original);
        sustituta.setFechaContable(fechaContableCalculada);

        AsientoContable asiento = service.generarAsientoVenta(sustituta);

        assertThat(asiento.getFecha()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(asiento.getFechaOriginal()).isEqualTo(emisionCerrada);
        assertThat(asiento.getMotivoCorrimiento()).contains("Factura sustituta").contains("10-2026");
        assertThat(sustituta.getFechaEmision()).isEqualTo(emisionCerrada);
    }

    @Test
    @DisplayName("Criterio 6c: CxP/compra con fechaEmision en mes cerrado se corre al primer abierto y conserva fechaEmision")
    void compraCxp_enMesCerrado_seCorreConTrazabilidad() {
        Proveedor prov = new Proveedor();
        prov.setNombre("Proveedor Prueba");
        CuentaPorPagarLinea linea = new CuentaPorPagarLinea();
        linea.setNumeroLinea(1);
        linea.setCuentaContable(cuentaActiva);
        linea.setBase(new BigDecimal("10000.00"));
        linea.setIvaAcreditable(BigDecimal.ZERO);
        linea.setIvaNoAcreditable(BigDecimal.ZERO);

        CuentaPorPagar cpp = new CuentaPorPagar();
        cpp.setNumero("CXP-2026-0099");
        cpp.setProveedor(prov);
        cpp.setDescripcion("Compra tardía");
        cpp.setFechaEmision(LocalDate.of(2026, 10, 14));
        cpp.setMonto(new BigDecimal("10000.00"));
        cpp.setMoneda(MonedaFE.CRC);
        cpp.setLineas(List.of(linea));

        AsientoContable asiento = service.generarAsientoCompra(cpp);

        assertThat(asiento.getFecha()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(asiento.getFechaOriginal()).isEqualTo(LocalDate.of(2026, 10, 14));
        assertThat(asiento.getMotivoCorrimiento()).contains("CXP-2026-0099").contains("10-2026");
        assertThat(cpp.getFechaEmision()).isEqualTo(LocalDate.of(2026, 10, 14));
    }

    @Test
    @DisplayName("Criterio 6d y Rev1-1/2: pago de compra de contado en mes cerrado usa fecha contable de la CxP con trazabilidad y conserva pago.fecha")
    void pagoCompraContado_enMesCerrado_seCorreConTrazabilidadYConservaFechaPago() {
        lenient().when(periodoRepository.existsByAnioAndMesAndEstado(2026, 11, EstadoPeriodoContable.CERRADO)).thenReturn(true);
        LocalDate fechaContableCxp = validador.primerDiaAbiertoDesde(LocalDate.of(2026, 10, 15));
        assertThat(fechaContableCxp).isEqualTo(LocalDate.of(2026, 12, 1));

        CuentaPorPagar cpp = new CuentaPorPagar();
        cpp.setNumero("CXP-2026-0100");
        cpp.setMoneda(MonedaFE.CRC);
        PagoProveedor pago = new PagoProveedor();
        pago.setNumero("PP-2026-0100");
        pago.setFecha(LocalDate.of(2026, 10, 15));
        pago.setMetodoPago(MetodoPagoProveedor.EFECTIVO);
        pago.setMonto(new BigDecimal("10000.00"));
        pago.setCuentaPorPagar(cpp);

        AsientoContable asiento = service.generarAsientoPagoProveedor(
            pago, fechaContableCxp, PoliticaPeriodoCerrado.CORRER_A_PRIMER_ABIERTO);

        assertThat(asiento.getFecha()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(asiento.getFechaOriginal()).isEqualTo(LocalDate.of(2026, 10, 15));
        assertThat(asiento.getMotivoCorrimiento()).contains("Compra de contado").contains("10-2026").contains("12-2026");
        assertThat(pago.getFecha()).isEqualTo(LocalDate.of(2026, 10, 15));
    }

    @Test
    @DisplayName("Criterio 7: NotaFacturaEfectos corre defensivamente al llegar ACEPTADO con mes ya cerrado y sale de EN_TRAMITE")
    void notaFacturaEfectos_aceptadoConMesYaCerrado_correYSaleDeEnTramite() {
        NotaFacturaRepository notaRepo = mock(NotaFacturaRepository.class);
        FacturaService facturaService = mock(FacturaService.class);
        FacturaRepository facturaRepo = mock(FacturaRepository.class);
        SaldoFavorService saldoFavorService = mock(SaldoFavorService.class);
        EntityManager em = mock(EntityManager.class);

        Factura factura = facturaBasica(400, LocalDate.of(2026, 10, 5), new BigDecimal("11300.00"));
        AsientoContable ventaVigente = asientoContabilizado(80L, LocalDate.of(2026, 10, 5), TipoAsiento.AUTOMATICO_VENTA);
        when(asientoRepository.findAsientosVentaVigentes(400L)).thenReturn(List.of(ventaVigente));

        NotaFactura nota = NotaFactura.builder()
            .id(77L)
            .factura(factura)
            .codigoReferencia("01")
            .razon("Anulación")
            .estado(EstadoNotaFactura.EN_TRAMITE)
            .modalidad(ModalidadNota.TOTAL)
            .fechaEmision(LocalDateTime.of(2026, 10, 28, 16, 0))
            .fechaContable(LocalDate.of(2026, 10, 28))
            .subtotal(new BigDecimal("10000.00"))
            .impuesto(new BigDecimal("1300.00"))
            .total(new BigDecimal("11300.00"))
            .build();
        ComprobanteElectronico comp = new ComprobanteElectronico();
        comp.setVigente(true);
        comp.setEstado(EstadoComprobante.ACEPTADO);
        comp.setClaveNumerica("50628102600011820087800100001030000000001123456789");
        comp.setNotaFactura(nota);

        NotaFacturaEfectos efectos = new NotaFacturaEfectos(
            notaRepo, service, facturaService, CLOCK_FIJO, facturaRepo, saldoFavorService, em);
        efectos.alResolverseComprobante(new ComprobanteNotaResueltoEvent(comp));

        assertThat(nota.getEstado()).isEqualTo(EstadoNotaFactura.APLICADA);
        assertThat(nota.getFechaContable()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(nota.getFechaEmision().toLocalDate()).isEqualTo(LocalDate.of(2026, 10, 28));
        verify(notaRepo).save(nota);
        verify(asientoRepository, atLeastOnce()).save(argThat(a ->
            a.getTipo() == TipoAsiento.AUTOMATICO_NOTA_CREDITO
                && LocalDate.of(2026, 11, 1).equals(a.getFecha())
                && LocalDate.of(2026, 10, 28).equals(a.getFechaOriginal())
                && a.getMotivoCorrimiento() != null && a.getMotivoCorrimiento().contains("10-2026")));
    }

    // ==================== CRITERIOS 8, 9, 10: REVERSIONES (P-068) ====================

    @Test
    @DisplayName("Criterio 8: sincronizarAsientoVenta en diciembre sobre factura de noviembre abierto -> reversión en noviembre; sobre octubre cerrado -> 409")
    void sincronizarAsientoVenta_usaFechaOriginalYRechazaSiCerrado() {
        // Caso 1: factura de noviembre abierto editada en diciembre (CLOCK_FIJO = 2026-12-10)
        Factura facNov = facturaBasica(501, LocalDate.of(2026, 11, 15), new BigDecimal("22600.00"));
        AsientoContable ventaNov = asientoContabilizado(91L, LocalDate.of(2026, 11, 15), TipoAsiento.AUTOMATICO_VENTA);
        when(asientoRepository.findAsientosVentaVigentes(501L)).thenReturn(List.of(ventaNov));

        List<AsientoContable> guardados = new ArrayList<>();
        when(asientoRepository.save(any())).thenAnswer(inv -> {
            AsientoContable a = inv.getArgument(0);
            guardados.add(a);
            return a;
        });

        AsientoContable nuevo = service.sincronizarAsientoVenta(facNov);

        AsientoContable reversion = guardados.stream()
            .filter(a -> a.getAsientoRevertido() != null).findFirst().orElseThrow();
        assertThat(reversion.getFecha()).isEqualTo(LocalDate.of(2026, 11, 15));
        assertThat(nuevo.getFecha()).isEqualTo(LocalDate.of(2026, 11, 15));
        assertThat(guardados).noneMatch(a -> a.getFecha().getMonthValue() == 12);

        // Caso 2: factura de octubre cerrado editada en diciembre -> 409
        Factura facOct = facturaBasica(502, LocalDate.of(2026, 10, 15), new BigDecimal("22600.00"));
        AsientoContable ventaOct = asientoContabilizado(92L, LocalDate.of(2026, 10, 15), TipoAsiento.AUTOMATICO_VENTA);
        when(asientoRepository.findAsientosVentaVigentes(502L)).thenReturn(List.of(ventaOct));

        assertThatThrownBy(() -> service.sincronizarAsientoVenta(facOct))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 9: revertirManual usa hoy vía Clock por defecto, acepta fecha válida y rechaza anterior o período cerrado")
    void revertirManual_fechaOpcionalYValidaciones() {
        AsientoContable manualNov = asientoContabilizado(60L, LocalDate.of(2026, 11, 10), TipoAsiento.MANUAL);
        when(asientoRepository.findById(60L)).thenReturn(Optional.of(manualNov));
        when(asientoRepository.existsByAsientoRevertidoIdAsiento(60L)).thenReturn(false);

        // Por defecto hoy vía Clock (2026-12-10)
        AsientoContable revHoy = service.revertirManual(60L, "Error de digitación", null);
        assertThat(revHoy.getFecha()).isEqualTo(HOY);

        // Fecha explícita válida (>= original y en período abierto)
        AsientoContable revExplicita = service.revertirManual(60L, "Ajuste de mes", LocalDate.of(2026, 11, 30));
        assertThat(revExplicita.getFecha()).isEqualTo(LocalDate.of(2026, 11, 30));

        // Anterior a fecha original -> rechazada
        assertThatThrownBy(() -> service.revertirManual(60L, "Fecha inválida", LocalDate.of(2026, 11, 9)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("anterior a la fecha del asiento original");

        // En período cerrado -> 409
        AsientoContable manualOct = asientoContabilizado(61L, LocalDate.of(2026, 10, 5), TipoAsiento.MANUAL);
        when(asientoRepository.findById(61L)).thenReturn(Optional.of(manualOct));
        assertThatThrownBy(() -> service.revertirManual(61L, "Intentar en octubre", LocalDate.of(2026, 10, 20)))
            .isInstanceOf(PeriodoContableCerradoException.class)
            .hasMessage("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 10a: anulación de factura sin FE usa fecha de hoy vía Clock")
    void anulacionFacturaSinFe_usaFechaDeHoyViaClock() {
        AsientoContable origVenta = asientoContabilizado(70L, LocalDate.of(2026, 11, 5), TipoAsiento.AUTOMATICO_VENTA);
        when(asientoRepository.findAsientosVentaVigentes(10L)).thenReturn(List.of(origVenta));
        Factura f = facturaBasica(10, LocalDate.of(2026, 11, 5), new BigDecimal("1000.00"));

        assertThat(service.revertirAsientoVenta(f, "Anulada").get(0).getFecha()).isEqualTo(HOY);
    }

    @Test
    @DisplayName("Criterio 10b: anulación de cobro usa fecha de hoy vía Clock")
    void anulacionCobro_usaFechaDeHoyViaClock() {
        AsientoContable origPago = asientoContabilizado(71L, LocalDate.of(2026, 11, 6), TipoAsiento.AUTOMATICO_PAGO);
        when(asientoRepository.findAsientosPagoVigentes(20L)).thenReturn(List.of(origPago));
        Pago p = new Pago();
        p.setIdPago(20L);

        assertThat(service.revertirAsientoPago(p, "Anulado").get(0).getFecha()).isEqualTo(HOY);
    }

    @Test
    @DisplayName("Criterio 10c: anulación de CxP usa fecha de hoy vía Clock")
    void anulacionCxp_usaFechaDeHoyViaClock() {
        AsientoContable origCompra = asientoContabilizado(72L, LocalDate.of(2026, 11, 7), TipoAsiento.AUTOMATICO_COMPRA);
        when(asientoRepository.findAsientosCompraVigentes(30L)).thenReturn(List.of(origCompra));
        CuentaPorPagar cpp = new CuentaPorPagar();
        cpp.setId(30L);

        assertThat(service.revertirAsientoCompra(cpp, "Anulada").get(0).getFecha()).isEqualTo(HOY);
    }

    @Test
    @DisplayName("Criterio 10d: anulación de pago a proveedor usa fecha de hoy vía Clock")
    void anulacionPagoProveedor_usaFechaDeHoyViaClock() {
        AsientoContable origPagoProv = asientoContabilizado(73L, LocalDate.of(2026, 11, 8), TipoAsiento.AUTOMATICO_GASTO);
        when(asientoRepository.findAsientosPagoProveedorVigentes(40L)).thenReturn(List.of(origPagoProv));
        PagoProveedor pp = new PagoProveedor();
        pp.setId(40L);

        assertThat(service.revertirAsientoPagoProveedor(pp, "Anulado").get(0).getFecha()).isEqualTo(HOY);
    }

    // ==================== HELPERS ====================

    private AsientoContable asientoBorrador(Long id, LocalDate fecha) {
        AsientoContable a = new AsientoContable();
        a.setIdAsiento(id);
        a.setNumero(id != null ? "ASI-2026-00" + id : null);
        a.setFecha(fecha);
        a.setConcepto("Asiento manual prueba");
        a.setTipo(TipoAsiento.MANUAL);
        a.setEstado(EstadoAsiento.BORRADOR);
        DetalleAsiento d1 = new DetalleAsiento(); d1.setCuenta(cuentaActiva); d1.setDebe(new BigDecimal("100.00")); d1.setHaber(BigDecimal.ZERO); d1.setAsiento(a);
        DetalleAsiento d2 = new DetalleAsiento(); d2.setCuenta(cuentaActiva); d2.setDebe(BigDecimal.ZERO); d2.setHaber(new BigDecimal("100.00")); d2.setAsiento(a);
        a.setDetalles(new ArrayList<>(List.of(d1, d2)));
        return a;
    }

    private AsientoContable asientoContabilizado(Long id, LocalDate fecha, TipoAsiento tipo) {
        AsientoContable a = asientoBorrador(id, fecha);
        a.setTipo(tipo);
        a.setEstado(EstadoAsiento.CONTABILIZADO);
        return a;
    }

    private Factura facturaBasica(int id, LocalDate fechaEmision, BigDecimal total) {
        Cliente cliente = new Cliente();
        cliente.setNombre("Cliente Prueba");
        Factura f = new Factura();
        f.setIdFactura(id);
        f.setNumeroFactura("FA-" + id);
        f.setCliente(cliente);
        f.setCreateDate(fechaEmision.atTime(10, 0));
        f.setSubtotal(total);
        f.setTotal(total);
        f.setMonedaFE(MonedaFE.CRC);
        f.setTipoCambio(BigDecimal.ONE);
        return f;
    }
}
