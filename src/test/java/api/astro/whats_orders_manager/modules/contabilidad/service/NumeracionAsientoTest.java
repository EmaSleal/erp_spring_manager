package api.astro.whats_orders_manager.modules.contabilidad.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.nomina.model.DetalleNomina;
import api.astro.whats_orders_manager.modules.nomina.model.Nomina;
import api.astro.whats_orders_manager.modules.proveedores.model.Proveedor;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;

/**
 * T-066 (ADR-081 §3): el año del número de asiento es el de su fecha, el número se asigna con la fecha ya definitiva
 * (tras la validación de periodo y el corrimiento) y solo un borrador que cambia de año se renumera.
 *
 * <p>El reloj marca el 2027-01-10: un número sacado del reloj sería ASI-2027 en todos los casos.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-066 — número de asiento según su fecha definitiva")
class NumeracionAsientoTest {

    private static final LocalDate HOY = LocalDate.of(2027, 1, 10);
    private static final Clock RELOJ = Clock.fixed(HOY.atStartOfDay(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);

    @Mock private AsientoContableRepository asientoRepository;
    @Mock private DetalleAsientoRepository detalleRepository;
    @Mock private CuentaContableRepository cuentaRepository;
    @Mock private ParametroContableRepository parametroRepository;
    @Mock private PeriodoContableRepository periodoRepository;

    private AsientoContableService service;
    private CuentaContable cuenta;

    @BeforeEach
    void setUp() {
        service = new AsientoContableService(asientoRepository, detalleRepository, cuentaRepository,
            parametroRepository, RELOJ, new ValidadorPeriodoAsiento(periodoRepository), NumeracionDocumentos.enMemoria());

        cuenta = new CuentaContable();
        cuenta.setIdCuenta(10L);
        cuenta.setCodigo("1.1.01.001");
        cuenta.setNombre("Caja General");
        cuenta.setTipo(TipoCuenta.ACTIVO);
        cuenta.setActiva(true);
        cuenta.setAceptaMovimientos(true);
        ParametroContable param = new ParametroContable();
        param.setCuentaContable(cuenta);

        lenient().when(asientoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(cuentaRepository.findById(anyLong())).thenReturn(Optional.of(cuenta));
        lenient().when(cuentaRepository.countSubcuentas(anyLong())).thenReturn(0L);
        lenient().when(parametroRepository.findByClave(anyString())).thenReturn(Optional.of(param));
        lenient().when(periodoRepository.existsByAnioAndMesAndEstado(anyInt(), anyInt(), eq(EstadoPeriodoContable.CERRADO)))
            .thenReturn(false);
    }

    @Test
    @DisplayName("criterio 6: con el reloj en 2027-01-10, una nómina fechada 2026-12-31 recibe ASI-2026-####")
    void nominaDeDiciembreConRelojEnEneroUsaElAnioDeSuFecha() {
        AsientoContable asiento = service.generarAsientoNomina(nomina(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));

        assertThat(asiento.getFecha()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(asiento.getNumero()).isEqualTo("ASI-2026-0001");
    }

    @Test
    @DisplayName("criterio 7: con diciembre 2026 cerrado, una CxP del 2026-12-15 corrida al 2027-01-01 recibe ASI-2027-####")
    void cxpCorridaAEneroRecibeNumeroDelAnioNuevo() {
        cerrar(2026, 12);

        AsientoContable asiento = service.generarAsientoCompra(cxp(LocalDate.of(2026, 12, 15)));

        assertThat(asiento.getFecha()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(asiento.getFechaOriginal()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(asiento.getNumero()).isEqualTo("ASI-2027-0001");
    }

    @Test
    @DisplayName("criterio 7: el número se asigna después de validar el periodo; un rechazo no consume número")
    void rechazoPorPeriodoCerradoNoConsumeNumero() {
        cerrar(2026, 12);
        assertThatThrownBy(() -> service.generarAsientoNomina(nomina(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))))
            .isInstanceOf(api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException.class);

        AsientoContable siguiente = service.crear(borrador(LocalDate.of(2026, 11, 30)));

        assertThat(siguiente.getNumero()).isEqualTo("ASI-2026-0001");
    }

    @Test
    @DisplayName("criterio 8: un borrador manual cuya fecha cambia de año se renumera en la secuencia del año nuevo")
    void borradorQueCambiaDeAnioSeRenumera() {
        AsientoContable previo = service.crear(borrador(LocalDate.of(2027, 1, 5)));
        AsientoContable asiento = service.crear(borrador(LocalDate.of(2026, 12, 20)));
        assertThat(previo.getNumero()).isEqualTo("ASI-2027-0001");
        assertThat(asiento.getNumero()).isEqualTo("ASI-2026-0001");
        asiento.setIdAsiento(7L);
        lenient().when(asientoRepository.findById(7L)).thenReturn(Optional.of(asiento));

        // misma fecha de año: conserva el número
        service.actualizar(7L, borrador(LocalDate.of(2026, 12, 28)));
        assertThat(asiento.getNumero()).isEqualTo("ASI-2026-0001");

        // cambia a 2027: toma el siguiente de 2027
        service.actualizar(7L, borrador(LocalDate.of(2027, 1, 8)));
        assertThat(asiento.getFecha()).isEqualTo(LocalDate.of(2027, 1, 8));
        assertThat(asiento.getNumero()).isEqualTo("ASI-2027-0002");
    }

    @Test
    @DisplayName("criterio 8: un asiento CONTABILIZADO nunca cambia de número (no se edita, y contabilizar lo conserva)")
    void contabilizadoNuncaSeRenumera() {
        AsientoContable contabilizado = borrador(LocalDate.of(2026, 12, 20));
        contabilizado.setIdAsiento(8L);
        contabilizado.setNumero("ASI-2026-0040");
        contabilizado.setEstado(EstadoAsiento.CONTABILIZADO);
        lenient().when(asientoRepository.findById(8L)).thenReturn(Optional.of(contabilizado));

        assertThatThrownBy(() -> service.actualizar(8L, borrador(LocalDate.of(2027, 1, 8))))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(contabilizado.getNumero()).isEqualTo("ASI-2026-0040");
        assertThat(contabilizado.getFecha()).isEqualTo(LocalDate.of(2026, 12, 20));

        // Un borrador histórico numerado con el año del reloj (ASI-2027 con fecha 2026) se contabiliza con su número
        AsientoContable historico = borrador(LocalDate.of(2026, 12, 30));
        historico.setIdAsiento(9L);
        historico.setNumero("ASI-2027-0003");
        historico.setDetalles(new ArrayList<>(List.of(
            linea(historico, new BigDecimal("100.00"), BigDecimal.ZERO),
            linea(historico, BigDecimal.ZERO, new BigDecimal("100.00")))));
        lenient().when(asientoRepository.findById(9L)).thenReturn(Optional.of(historico));

        AsientoContable resultado = service.contabilizar(9L);

        assertThat(resultado.getEstado()).isEqualTo(EstadoAsiento.CONTABILIZADO);
        assertThat(resultado.getNumero()).isEqualTo("ASI-2027-0003");
    }

    private void cerrar(int anio, int mes) {
        lenient().when(periodoRepository.existsByAnioAndMesAndEstado(anio, mes, EstadoPeriodoContable.CERRADO))
            .thenReturn(true);
    }

    private static AsientoContable borrador(LocalDate fecha) {
        AsientoContable a = new AsientoContable();
        a.setFecha(fecha);
        a.setConcepto("Ajuste manual");
        a.setTipo(TipoAsiento.AJUSTE);
        return a;
    }

    private api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento linea(
            AsientoContable asiento, BigDecimal debe, BigDecimal haber) {
        api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento d =
            new api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento();
        d.setAsiento(asiento);
        d.setCuenta(cuenta);
        d.setDebe(debe);
        d.setHaber(haber);
        return d;
    }

    private static Nomina nomina(LocalDate inicio, LocalDate fin) {
        DetalleNomina d = new DetalleNomina();
        d.setCcssObrero(new BigDecimal("10000.00"));
        d.setImpuestoRenta(BigDecimal.ZERO);
        d.setSolidarista(BigDecimal.ZERO);
        d.setPensionAlimentaria(BigDecimal.ZERO);
        d.setAportePatronalSolidarista(BigDecimal.ZERO);
        d.setInsRiesgosPatronal(BigDecimal.ZERO);
        Nomina nomina = Nomina.builder()
            .id(15L)
            .numero("NOM-2026-12")
            .periodoInicio(inicio)
            .periodoFin(fin)
            .totalBruto(new BigDecimal("100000.00"))
            .totalNeto(new BigDecimal("90000.00"))
            .totalCcssPatronal(new BigDecimal("26000.00"))
            .build();
        nomina.setDetalles(List.of(d));
        return nomina;
    }

    private CuentaPorPagar cxp(LocalDate fechaComprobante) {
        Proveedor prov = new Proveedor();
        prov.setNombre("Proveedor Prueba");
        CuentaPorPagarLinea linea = new CuentaPorPagarLinea();
        linea.setNumeroLinea(1);
        linea.setCuentaContable(cuenta);
        linea.setBase(new BigDecimal("10000.00"));
        linea.setIvaAcreditable(BigDecimal.ZERO);
        linea.setIvaNoAcreditable(BigDecimal.ZERO);
        CuentaPorPagar cpp = new CuentaPorPagar();
        cpp.setNumero("CPP-2026-00099");
        cpp.setProveedor(prov);
        cpp.setDescripcion("Compra de diciembre");
        cpp.setFechaEmision(fechaComprobante);
        cpp.setMonto(new BigDecimal("10000.00"));
        cpp.setMoneda(MonedaFE.CRC);
        cpp.setLineas(List.of(linea));
        return cpp;
    }
}
