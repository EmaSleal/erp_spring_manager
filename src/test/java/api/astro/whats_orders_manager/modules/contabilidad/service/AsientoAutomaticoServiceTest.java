package api.astro.whats_orders_manager.modules.contabilidad.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.PoliticaPeriodoCerrado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.Pago;
import api.astro.whats_orders_manager.modules.nomina.model.Nomina;
import api.astro.whats_orders_manager.modules.proveedores.model.PagoProveedor;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T-079 / P-151 (criterios 6 y 8) — pruebas unitarias de {@link AsientoAutomaticoService}: creación directa de
 * asientos automáticos con su tipo y documento de origen, validaciones de cuadre, cuentas hoja y período contable,
 * sin pasar nunca por {@link TipoAsiento#MANUAL}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-079 / P-151 — AsientoAutomaticoService: validaciones y creación directa")
class AsientoAutomaticoServiceTest {

    private static final LocalDate FECHA = LocalDate.of(2027, 3, 31);
    private static final String ORIGEN = "Declaración D-105 2027-T1";

    @Mock private AsientoContableRepository asientoRepository;
    @Mock private CuentaContableRepository cuentaRepository;
    @Mock private PeriodoContableRepository periodoRepository;

    private AsientoAutomaticoService service;
    private CuentaContable gasto;
    private CuentaContable pasivo;
    private List<TipoAsiento> tiposObservadosEnRepo;
    private List<EstadoAsiento> estadosObservadosEnRepo;

    @BeforeEach
    void setUp() {
        ValidadorPeriodoAsiento validadorPeriodo = new ValidadorPeriodoAsiento(periodoRepository);
        service = new AsientoAutomaticoService(
            asientoRepository, cuentaRepository, validadorPeriodo, NumeracionDocumentos.enMemoria());

        gasto = cuenta(1L, "5.1.03.001", "Cuota IVA RTS", TipoCuenta.EGRESO, true, true);
        pasivo = cuenta(2L, "2.1.02.003", "IVA RTS por pagar", TipoCuenta.PASIVO, true, true);
        lenient().when(cuentaRepository.findById(1L)).thenReturn(Optional.of(gasto));
        lenient().when(cuentaRepository.findById(2L)).thenReturn(Optional.of(pasivo));
        lenient().when(cuentaRepository.countSubcuentas(1L)).thenReturn(0L);
        lenient().when(cuentaRepository.countSubcuentas(2L)).thenReturn(0L);
        lenient().when(periodoRepository.existsByAnioAndMesAndEstado(
            any(Integer.class), any(Integer.class), any(EstadoPeriodoContable.class))).thenReturn(false);

        tiposObservadosEnRepo = new ArrayList<>();
        estadosObservadosEnRepo = new ArrayList<>();
        lenient().when(asientoRepository.saveAndFlush(any(AsientoContable.class))).thenAnswer(inv -> {
            AsientoContable a = inv.getArgument(0);
            tiposObservadosEnRepo.add(a.getTipo());
            estadosObservadosEnRepo.add(a.getEstado());
            return a;
        });
    }

    @Nested
    @DisplayName("creación válida")
    class CreacionValida {

        @Test
        @DisplayName("crea y contabiliza directamente como AUTOMATICO_IMPUESTO en un único saveAndFlush, nunca MANUAL")
        void creaDirectamenteComoAutomatico() {
            AsientoContable creado = service.crearContabilizado(solicitudValida().build());

            assertThat(creado.getTipo()).isEqualTo(TipoAsiento.AUTOMATICO_IMPUESTO);
            assertThat(creado.getEstado()).isEqualTo(EstadoAsiento.CONTABILIZADO);
            assertThat(creado.getNumero()).isEqualTo("ASI-2027-0001");
            assertThat(creado.getFecha()).isEqualTo(FECHA);
            assertThat(creado.getTotalDebe()).isEqualByComparingTo("100.00");
            assertThat(creado.getTotalHaber()).isEqualByComparingTo("100.00");
            assertThat(creado.getDetalles()).hasSize(2)
                .allSatisfy(d -> assertThat(d.getAsiento()).isSameAs(creado));

            assertThat(tiposObservadosEnRepo).containsExactly(TipoAsiento.AUTOMATICO_IMPUESTO);
            assertThat(estadosObservadosEnRepo).containsExactly(EstadoAsiento.CONTABILIZADO);
            verify(asientoRepository, never()).save(any());
        }

        @Test
        @DisplayName("conserva todas las referencias tipadas opcionales del documento de origen")
        void conservaReferenciasOpcionales() {
            Factura factura = mock(Factura.class);
            NotaFactura nota = mock(NotaFactura.class);
            Pago pago = mock(Pago.class);
            CuentaPorPagar cxp = mock(CuentaPorPagar.class);
            PagoProveedor pagoProveedor = mock(PagoProveedor.class);
            Nomina nomina = mock(Nomina.class);

            AsientoContable creado = service.crearContabilizado(solicitudValida()
                .tipo(TipoAsiento.AUTOMATICO_VENTA)
                .origenDocumento("Factura FAC-2027-0001")
                .factura(factura)
                .notaFactura(nota)
                .pago(pago)
                .cuentaPorPagar(cxp)
                .pagoProveedor(pagoProveedor)
                .nomina(nomina)
                .cierreAnualId(99L)
                .build());

            assertThat(creado.getTipo()).isEqualTo(TipoAsiento.AUTOMATICO_VENTA);
            assertThat(creado.getFactura()).isSameAs(factura);
            assertThat(creado.getNotaFactura()).isSameAs(nota);
            assertThat(creado.getPago()).isSameAs(pago);
            assertThat(creado.getCuentaPorPagar()).isSameAs(cxp);
            assertThat(creado.getPagoProveedor()).isSameAs(pagoProveedor);
            assertThat(creado.getNomina()).isSameAs(nomina);
            assertThat(creado.getCierreAnualId()).isEqualTo(99L);
        }

        @Test
        @DisplayName("recorta un concepto de más de 500 caracteres al límite de columna")
        void recortaConceptoLargo() {
            String largo = "A".repeat(620);
            AsientoContable creado = service.crearContabilizado(solicitudValida().concepto(largo).build());
            assertThat(creado.getConcepto()).hasSize(500);
        }
    }

    @Nested
    @DisplayName("validación de período contable")
    class PeriodoContableValidacion {

        @Test
        @DisplayName("rechaza período cerrado con PeriodoContableCerradoException bajo política RECHAZAR por defecto")
        void rechazaPeriodoCerradoPorDefecto() {
            when(periodoRepository.existsByAnioAndMesAndEstado(2027, 3, EstadoPeriodoContable.CERRADO))
                .thenReturn(true);

            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().build()))
                .isInstanceOf(PeriodoContableCerradoException.class);
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("con CORRER_A_PRIMER_ABIERTO desplaza al primer mes abierto, registra origenDocumento y numera con el año efectivo")
        void correAlPrimerPeriodoAbierto() {
            LocalDate dic2026 = LocalDate.of(2026, 12, 28);
            when(periodoRepository.existsByAnioAndMesAndEstado(2026, 12, EstadoPeriodoContable.CERRADO))
                .thenReturn(true);
            when(periodoRepository.existsByAnioAndMesAndEstado(2027, 1, EstadoPeriodoContable.CERRADO))
                .thenReturn(false);

            AsientoContable creado = service.crearContabilizado(solicitudValida()
                .fecha(dic2026)
                .politicaPeriodo(PoliticaPeriodoCerrado.CORRER_A_PRIMER_ABIERTO)
                .origenDocumento("Compra CXP-2026-0042")
                .build());

            assertThat(creado.getFecha()).isEqualTo(LocalDate.of(2027, 1, 1));
            assertThat(creado.getFechaOriginal()).isEqualTo(dic2026);
            assertThat(creado.getMotivoCorrimiento()).contains("Compra CXP-2026-0042");
            assertThat(creado.getNumero()).isEqualTo("ASI-2027-0001");
        }
    }

    @Nested
    @DisplayName("validaciones de tipo, origen, concepto, fecha, cuadre y cuentas")
    class Validaciones {

        @Test
        @DisplayName("rechaza solicitud nula")
        void rechazaSolicitudNula() {
            assertThatThrownBy(() -> service.crearContabilizado(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("solicitud");
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("rechaza tipo nulo")
        void rechazaTipoNulo() {
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().tipo(null).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("automático");
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @ParameterizedTest
        @EnumSource(value = TipoAsiento.class, names = {"MANUAL", "APERTURA", "CIERRE", "AJUSTE", "INGRESO"})
        @DisplayName("rechaza MANUAL y todo tipo no automático con IllegalArgumentException")
        void rechazaTiposNoAutomaticos(TipoAsiento noAutomatico) {
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().tipo(noAutomatico).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("automático");
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("rechaza origenDocumento nulo o vacío")
        void rechazaOrigenDocumentoVacio() {
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().origenDocumento(null).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("documento de origen");
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().origenDocumento("   ").build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("documento de origen");
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("rechaza concepto nulo o vacío")
        void rechazaConceptoVacio() {
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().concepto(null).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("concepto");
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().concepto("  ").build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("concepto");
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("rechaza fecha nula")
        void rechazaFechaNula() {
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().fecha(null).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fecha del asiento es obligatoria");
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("rechaza asiento descuadrado con IllegalArgumentException indicando debe y haber")
        void rechazaDescuadrado() {
            SolicitudAsientoAutomatico s = solicitudValida()
                .detalles(List.of(linea(gasto, "100.00", "0"), linea(pasivo, "0", "40.00")))
                .build();

            assertThatThrownBy(() -> service.crearContabilizado(s))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no está cuadrado")
                .hasMessageContaining("100.00")
                .hasMessageContaining("40.00");
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("rechaza menos de 2 detalles (nulo, vacío o 1 línea)")
        void rechazaMenosDeDosLineas() {
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().detalles(null).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("al menos 2 movimientos");
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida().detalles(List.of()).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("al menos 2 movimientos");
            assertThatThrownBy(() -> service.crearContabilizado(
                solicitudValida().detalles(List.of(linea(gasto, "100.00", "0"))).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("al menos 2 movimientos");
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("rechaza detalle con monto negativo, cero en ambos lados o positivo en ambos lados")
        void rechazaMontosInvalidos() {
            DetalleAsiento negativo = DetalleAsiento.builder()
                .cuenta(gasto).debe(new BigDecimal("-10.00")).haber(BigDecimal.ZERO).build();
            assertThatThrownBy(() -> service.crearContabilizado(
                solicitudValida().detalles(List.of(negativo, linea(pasivo, "0", "10.00"))).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("negativos");

            DetalleAsiento ambosPositivos = DetalleAsiento.builder()
                .cuenta(gasto).debe(new BigDecimal("10.00")).haber(new BigDecimal("10.00")).build();
            assertThatThrownBy(() -> service.crearContabilizado(
                solicitudValida().detalles(List.of(ambosPositivos, linea(pasivo, "10.00", "0"))).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("simultáneamente");

            DetalleAsiento ambosCero = DetalleAsiento.builder()
                .cuenta(gasto).debe(BigDecimal.ZERO).haber(BigDecimal.ZERO).build();
            assertThatThrownBy(() -> service.crearContabilizado(
                solicitudValida().detalles(List.of(ambosCero, linea(pasivo, "0", "10.00"))).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mayor a cero");
            verify(asientoRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("rechaza cuenta inactiva, cuenta que no acepta movimientos y cuenta agrupadora con subcuentas")
        void rechazaCuentasNoElegibles() {
            CuentaContable inactiva = cuenta(3L, "5.1.09.001", "Vieja", TipoCuenta.EGRESO, false, true);
            when(cuentaRepository.findById(3L)).thenReturn(Optional.of(inactiva));
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida()
                .detalles(List.of(linea(inactiva, "100.00", "0"), linea(pasivo, "0", "100.00"))).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("5.1.09.001 - Vieja")
                .hasMessageContaining("inactiva");

            CuentaContable sinMovimientos = cuenta(4L, "5.1.08", "Sin movimientos", TipoCuenta.EGRESO, true, false);
            when(cuentaRepository.findById(4L)).thenReturn(Optional.of(sinMovimientos));
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida()
                .detalles(List.of(linea(sinMovimientos, "100.00", "0"), linea(pasivo, "0", "100.00"))).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no acepta movimientos directos");

            CuentaContable agrupadora = cuenta(5L, "5.1.02", "Gastos de personal", TipoCuenta.EGRESO, true, true);
            when(cuentaRepository.findById(5L)).thenReturn(Optional.of(agrupadora));
            when(cuentaRepository.countSubcuentas(5L)).thenReturn(2L);
            assertThatThrownBy(() -> service.crearContabilizado(solicitudValida()
                .detalles(List.of(linea(agrupadora, "100.00", "0"), linea(pasivo, "0", "100.00"))).build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("5.1.02 - Gastos de personal")
                .hasMessageContaining("agrupadora");

            verify(asientoRepository, never()).saveAndFlush(any());
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private SolicitudAsientoAutomatico.SolicitudAsientoAutomaticoBuilder solicitudValida() {
        return SolicitudAsientoAutomatico.builder()
            .tipo(TipoAsiento.AUTOMATICO_IMPUESTO)
            .origenDocumento(ORIGEN)
            .fecha(FECHA)
            .concepto("D-105 2027-T1: cuota del trimestre (declaración #1)")
            .detalles(List.of(linea(gasto, "100.00", "0"), linea(pasivo, "0", "100.00")));
    }

    private static DetalleAsiento linea(CuentaContable cuenta, String debe, String haber) {
        DetalleAsiento d = new DetalleAsiento();
        d.setCuenta(cuenta);
        d.setDebe(new BigDecimal(debe));
        d.setHaber(new BigDecimal(haber));
        d.setDescripcion("Línea " + cuenta.getCodigo());
        return d;
    }

    private static CuentaContable cuenta(Long id, String codigo, String nombre, TipoCuenta tipo,
                                         boolean activa, boolean aceptaMovimientos) {
        CuentaContable c = new CuentaContable();
        c.setIdCuenta(id);
        c.setCodigo(codigo);
        c.setNombre(nombre);
        c.setTipo(tipo);
        c.setActiva(activa);
        c.setAceptaMovimientos(aceptaMovimientos);
        return c;
    }
}
