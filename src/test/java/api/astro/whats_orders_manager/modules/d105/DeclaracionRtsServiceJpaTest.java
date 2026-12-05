package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoAutomaticoService;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionRtsDTO;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionesRtsVistaDTO;
import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.model.DeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import api.astro.whats_orders_manager.modules.d105.model.RedondeoRts;
import api.astro.whats_orders_manager.modules.d105.repository.DeclaracionRtsRepository;
import api.astro.whats_orders_manager.modules.d105.service.AsientoDeclaracionRtsService;
import api.astro.whats_orders_manager.modules.d105.service.D105CalculoService;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Estado;
import api.astro.whats_orders_manager.modules.d105.service.BorradoresPendientesException;
import api.astro.whats_orders_manager.modules.d105.service.DeclaracionRtsConflictoException;
import api.astro.whats_orders_manager.modules.d105.service.DeclaracionRtsService;
import api.astro.whats_orders_manager.modules.d105.service.ParametroRtsService;
import api.astro.whats_orders_manager.modules.d105.service.PrevalidacionD105Declarado;
import api.astro.whats_orders_manager.modules.d105.service.ResumenD105Paquete;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte.Intervalos;
import api.astro.whats_orders_manager.modules.regimen.RelojMutable;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import api.astro.whats_orders_manager.shared.secuencia.SecuenciaServiceJpa;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T-072 (ADR-087, criterios 2, 8 a 13 y 17): ciclo de la declaración D-105 contra una base real (H2, JPA) con el
 * {@link AsientoContableService} verdadero: cada transición válida e inválida, los asientos de cuota, pago y diferencia, el saldo
 * cero de los pasivos por declaración y el saldo a favor. El cálculo del D-105 (T-070) se simula con resultados fijos.
 *
 * Trimestre 2027-T1 (01-01 a 03-31); «hoy» es 2027-04-05 salvo que la prueba lo mueva. Sin transacción de prueba: cada acción
 * hace commit o rollback como en producción.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-only",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
@Import({AsientoAutomaticoService.class, AsientoContableService.class, NumeracionDocumentos.class, SecuenciaServiceJpa.class, ValidadorPeriodoAsiento.class,
        AsientoDeclaracionRtsService.class, DeclaracionRtsService.class, PrevalidacionD105Declarado.class, ResumenD105Paquete.class,
        DeclaracionRtsServiceJpaTest.Reloj.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("T-072 — declaración D-105: ciclo, asientos y saldos (H2)")
class DeclaracionRtsServiceJpaTest {

    static final LocalDate DESDE = LocalDate.of(2027, 1, 1);
    static final LocalDate HASTA = LocalDate.of(2027, 3, 31);
    static final LocalDate HOY = LocalDate.of(2027, 4, 5);
    static final RelojMutable RELOJ = new RelojMutable(HOY);

    @TestConfiguration
    static class Reloj {
        @Bean
        @Primary
        java.time.Clock clock() {
            return RELOJ;
        }
    }

    @Autowired private DeclaracionRtsService servicio;
    @Autowired private DeclaracionRtsRepository repository;
    @Autowired private AsientoContableService asientoService;
    @Autowired private AsientoContableRepository asientoRepository;
    @Autowired private DetalleAsientoRepository detalleRepository;
    @Autowired private CuentaContableRepository cuentaRepository;
    @Autowired private ParametroContableRepository parametroRepository;
    @Autowired private PeriodoContableRepository periodoRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PrevalidacionD105Declarado reglaCierre;
    @Autowired private ResumenD105Paquete resumenPaquete;

    @MockitoBean private D105CalculoService calculo;
    @MockitoBean private ParametroRtsService parametros;
    @MockitoBean private PoliticaRegimenReporte politica;
    @MockitoBean private UsuarioActividadService actividad;

    private TransactionTemplate tx;
    private Usuario usuario;
    private D105Resultado actual;
    private CuentaContable caja;
    private CuentaContable banco;
    private CuentaContable ivaPorPagar;
    private CuentaContable rentaPorPagar;

    @BeforeEach
    void setUp() {
        RELOJ.fijar(HOY);
        tx = new TransactionTemplate(transactionManager);
        usuario = mock(Usuario.class);
        when(usuario.getIdUsuario()).thenReturn(7);
        tx.executeWithoutResult(s -> {
            caja = cuenta("1.1.01.001", TipoCuenta.ACTIVO);
            banco = cuenta("1.1.02.001", TipoCuenta.ACTIVO);
            ivaPorPagar = cuenta("2.1.02.003", TipoCuenta.PASIVO);
            rentaPorPagar = cuenta("2.1.02.004", TipoCuenta.PASIVO);
            clave(AsientoDeclaracionRtsService.CLAVE_IVA_POR_PAGAR, ivaPorPagar);
            clave(AsientoDeclaracionRtsService.CLAVE_RENTA_POR_PAGAR, rentaPorPagar);
            clave(AsientoDeclaracionRtsService.CLAVE_GASTO_CUOTA_IVA, cuenta("5.1.03.001", TipoCuenta.EGRESO));
            clave(AsientoDeclaracionRtsService.CLAVE_GASTO_RENTA, cuenta("5.4.01.001", TipoCuenta.EGRESO));
        });
        ParametroRts tramo = ParametroRts.builder().id(1L).vigenteDesde(DESDE).factorRenta(new BigDecimal("0.010")).baseConIva(true)
                .redondeo(RedondeoRts.COLONES).build();
        when(parametros.vigenteEn(any())).thenReturn(tramo);
        when(politica.intervalosSimplificado(any(), any())).thenReturn(
                new Intervalos(List.of(new PoliticaRegimenReporte.Tramo(DESDE, HASTA, null)), List.of()));
        actual = resultado("100", "50", 1L, 2L);
        when(calculo.calcular(DESDE, HASTA)).thenAnswer(inv -> actual);
    }

    @AfterEach
    void limpiar() {
        tx.executeWithoutResult(s -> {
            jdbc.update("DELETE FROM declaracion_rts_linea");
            jdbc.update("DELETE FROM declaracion_rts_categoria");
            jdbc.update("UPDATE declaracion_rts SET declaracion_original_id = NULL");
            jdbc.update("DELETE FROM declaracion_rts");
            detalleRepository.deleteAllInBatch();
            asientoRepository.findAll().forEach(a -> a.setAsientoRevertido(null));
            asientoRepository.flush();
            asientoRepository.deleteAllInBatch();
            parametroRepository.deleteAllInBatch();
            periodoRepository.deleteAllInBatch();
            cuentaRepository.deleteAllInBatch();
        });
    }

    // ── Fixtures ─────────────────────────────────────────────────────────────

    private CuentaContable cuenta(String codigo, TipoCuenta tipo) {
        CuentaContable c = new CuentaContable();
        c.setCodigo(codigo);
        c.setNombre("Cuenta " + codigo);
        c.setTipo(tipo);
        c.setNivel(4);
        c.setActiva(true);
        c.setAceptaMovimientos(true);
        return cuentaRepository.save(c);
    }

    private void clave(String clave, CuentaContable cuenta) {
        parametroRepository.save(ParametroContable.builder().clave(clave).cuentaContable(cuenta).build());
    }

    private void cerrar(int anio, int mes) {
        periodoRepository.save(PeriodoContable.builder().anio(anio).mes(mes).estado(EstadoPeriodoContable.CERRADO).build());
    }

    /** Cálculo COMPLETO con las cuotas dadas y una línea incluida de 1.000 por cada id. */
    private static D105Resultado resultado(String cuotaIva, String renta, long... lineaIds) {
        List<D105Resultado.Linea> lineas = new ArrayList<>();
        for (long id : lineaIds) {
            lineas.add(new D105Resultado.Linea(LocalDate.of(2027, 2, 10), 10 + id, "CP-" + id, "3-101-000001", "Proveedor",
                    "GENERAL", null, null, "5.3.01.001", "Compras", "08", null, null, bd("1000"), bd("0"), bd("1000.00"),
                    bd("0.00"), bd("1000.00"), bd("1000.00"), CategoriaD105.CAT_13, true, null, id));
        }
        BigDecimal total = bd("1000").multiply(BigDecimal.valueOf(lineaIds.length)).setScale(2);
        List<D105Resultado.ResumenCategoria> resumen = new ArrayList<>();
        for (CategoriaD105 c : CategoriaD105.ordenadas()) {
            boolean es13 = c == CategoriaD105.CAT_13;
            resumen.add(new D105Resultado.ResumenCategoria(c, es13 ? lineaIds.length : 0, es13 ? total : bd("0.00"), bd("0.00"),
                    es13 ? total : bd("0.00"), bd("0.020000"), es13 ? total.multiply(bd("0.020000")) : bd("0.00000000")));
        }
        D105Resultado.TramoAplicado tramo = new D105Resultado.TramoAplicado(1L, DESDE, null, bd("0.010000"), true, List.of("5.3.01"),
                java.util.Map.of());
        return new D105Resultado(DESDE, HASTA, tramo, List.of(new PoliticaRegimenReporte.Tramo(DESDE, HASTA, null)), List.of(), 0,
                false, Estado.COMPLETO, lineas, resumen, total, bd(cuotaIva), bd(renta), bd(cuotaIva).add(bd(renta)),
                bd(cuotaIva).add(bd(renta)), List.of(), 0);
    }

    private static D105Resultado incompleto() {
        D105Resultado c = resultado("0", "0", 1L);
        return new D105Resultado(DESDE, HASTA, c.tramo(), c.intervalosSimplificado(), c.intervalosExcluidos(), 0, false,
                Estado.INCOMPLETO, c.lineas(), c.resumen(), null, null, null, null, null, List.of(), 0);
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private DeclaracionRtsDTO calcular() {
        return servicio.calcular(2027, 1, usuario);
    }

    private DeclaracionRtsDTO presentada() {
        DeclaracionRtsDTO d = calcular();
        return servicio.presentar(d.id(), "TRIBU-123", LocalDate.of(2027, 4, 3), usuario);
    }

    private DeclaracionRtsDTO pagada() {
        DeclaracionRtsDTO d = presentada();
        return servicio.pagar(d.id(), HOY, null, usuario);
    }

    /** Líneas del asiento como «codigo debe/haber» (2 decimales), en orden estable. */
    private List<String> lineas(Long asientoId) {
        return tx.execute(s -> detalleRepository.findByAsientoId(asientoId).stream()
                .map(d -> d.getCuenta().getCodigo() + " " + d.getDebe().setScale(2).toPlainString() + "/"
                        + d.getHaber().setScale(2).toPlainString())
                .sorted().toList());
    }

    private AsientoContable asiento(Long id) {
        return tx.execute(s -> {
            AsientoContable a = asientoRepository.findById(id).orElseThrow();
            a.getDetalles().size();
            return a;
        });
    }

    /** Saldo acreedor (haber − debe) de la cuenta en los asientos dados, incluidas sus reversiones si están en la lista. */
    private BigDecimal saldoAcreedor(CuentaContable cuenta, List<Long> asientos) {
        return repository.saldoDeudor(asientos, cuenta.getIdCuenta()).negate();
    }

    private List<Long> todosLosAsientos() {
        return asientoRepository.findAll().stream().map(AsientoContable::getIdAsiento).toList();
    }

    // ── Calcular y contabilizar ──────────────────────────────────────────────

    @Test
    @DisplayName("calcular: CALCULADA con categorías y líneas congeladas y el asiento de la cuota fechado el último día del trimestre")
    void calcularCreaDeclaracionYAsiento() {
        DeclaracionRtsDTO d = calcular();

        assertThat(d.estado()).isEqualTo("CALCULADA");
        assertThat(d.tipo()).isEqualTo("ORIGINAL");
        assertThat(d.cuotaIva()).isEqualTo("100.00");
        assertThat(d.renta()).isEqualTo("50.00");
        assertThat(d.cuotaTotal()).isEqualTo("150.00");
        assertThat(d.redondeo()).isEqualTo("COLONES");
        assertThat(d.asientoCuotaId()).isNotNull();
        assertThat(d.asientoPagoId()).isNull();
        assertThat(lineas(d.asientoCuotaId())).containsExactlyInAnyOrder("5.1.03.001 100.00/0.00", "2.1.02.003 0.00/100.00",
                "5.4.01.001 50.00/0.00", "2.1.02.004 0.00/50.00");
        AsientoContable a = asiento(d.asientoCuotaId());
        assertThat(a.getTipo()).isEqualTo(TipoAsiento.AUTOMATICO_IMPUESTO);
        assertThat(a.getEstado()).isEqualTo(EstadoAsiento.CONTABILIZADO);
        assertThat(a.getFecha()).isEqualTo(HASTA);
        assertThat(a.getConcepto()).contains("D-105 2027-T1");
        tx.executeWithoutResult(s -> {
            DeclaracionRts e = repository.findById(d.id()).orElseThrow();
            assertThat(e.getCategorias()).hasSize(6);
            assertThat(e.getCategorias().get(0).getCuota().scale()).isGreaterThanOrEqualTo(6);
            assertThat(e.getLineas()).hasSize(2).allMatch(l -> l.isIncluida());
            assertThat(e.getUsuarioId()).isEqualTo(7);
        });
    }

    @Test
    @DisplayName("el asiento de la cuota no se puede revertir desde Contabilidad")
    void asientoCuotaNoSeRevierteDesdeContabilidad() {
        DeclaracionRtsDTO d = calcular();
        assertThatThrownBy(() -> asientoService.revertirManual(d.asientoCuotaId(), "Intento desde Contabilidad"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Asiento de la declaración D-105: revierta o rectifique desde Contabilidad › D-105");
        assertThat(asientoRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("calcular rechaza un trimestre que no terminó (409)")
    void calcularTrimestreNoTerminado() {
        RELOJ.fijar(HASTA);
        assertThatThrownBy(this::calcular).isInstanceOf(DeclaracionRtsConflictoException.class).hasMessageContaining("aún no termina");
        assertThat(repository.count()).isZero();
    }

    @Test
    @DisplayName("calcular rechaza un cálculo INCOMPLETO sin guardar nada")
    void calcularIncompleto() {
        actual = incompleto();
        assertThatThrownBy(this::calcular).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessage(DeclaracionRtsService.MSG_INCOMPLETO);
        assertThat(repository.count()).isZero();
        assertThat(asientoRepository.count()).isZero();
    }

    @Test
    @DisplayName("calcular rechaza si el último mes del trimestre está cerrado")
    void calcularUltimoMesCerrado() {
        tx.executeWithoutResult(s -> cerrar(2027, 3));
        assertThatThrownBy(this::calcular).isInstanceOf(DeclaracionRtsConflictoException.class).hasMessageContaining("está cerrado");
        assertThat(repository.count()).isZero();
    }

    @Test
    @DisplayName("calcular rechaza una segunda original activa; tras anular la primera, se puede calcular otra")
    void calcularDuplicada() {
        DeclaracionRtsDTO d = calcular();
        assertThatThrownBy(this::calcular).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessageContaining("Ya existe una declaración original");
        servicio.anular(d.id(), usuarioMotivo(), usuario);
        assertThat(calcular().id()).isNotEqualTo(d.id());
    }

    @Test
    @DisplayName("un trimestre totalmente GENERAL (sin días simplificado) responde un error explícito y no calcula")
    void trimestreTotalmenteGeneral() {
        when(politica.intervalosSimplificado(DESDE, HASTA)).thenReturn(new Intervalos(List.of(),
                List.of(new PoliticaRegimenReporte.Tramo(DESDE, HASTA, PoliticaRegimenReporte.MOTIVO_GENERAL))));
        assertThatThrownBy(this::calcular).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessage(DeclaracionRtsService.MSG_SIN_DIAS_SIMPLIFICADO);
        assertThat(repository.count()).isZero();
        DeclaracionesRtsVistaDTO vista = servicio.consultar(2027, 1, true);
        assertThat(vista.hoy()).isNull();
        assertThat(vista.hoyError()).isEqualTo(DeclaracionRtsService.MSG_SIN_DIAS_SIMPLIFICADO);
        assertThat(vista.acciones()).isEmpty();
    }

    @Test
    @DisplayName("datos inválidos: año o trimestre fuera de rango o ausentes (400)")
    void calcularDatosInvalidos() {
        assertThatThrownBy(() -> servicio.calcular(null, 1, usuario)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.calcular(2027, 5, usuario)).isInstanceOf(IllegalArgumentException.class);
    }

    // ── Recalcular y anular ──────────────────────────────────────────────────

    private static String usuarioMotivo() {
        return "Factura tardía del proveedor";
    }

    @Test
    @DisplayName("recalcular revierte el asiento con el motivo y rehace el cálculo y el asiento; el saldo del pasivo es el nuevo")
    void recalcular() {
        DeclaracionRtsDTO d = calcular();
        actual = resultado("130", "60", 1L, 2L, 3L);

        DeclaracionRtsDTO r = servicio.recalcular(d.id(), usuarioMotivo(), usuario);

        assertThat(r.id()).isEqualTo(d.id());
        assertThat(r.estado()).isEqualTo("CALCULADA");
        assertThat(r.cuotaIva()).isEqualTo("130.00");
        assertThat(r.asientoCuotaId()).isNotEqualTo(d.asientoCuotaId());
        AsientoContable reversion = tx.execute(s -> asientoService.obtenerReversionDe(d.asientoCuotaId()).orElseThrow());
        assertThat(reversion.getFecha()).isEqualTo(HASTA);
        assertThat(reversion.getConcepto()).endsWith(usuarioMotivo());
        assertThat(reversion.getTipo()).isEqualTo(TipoAsiento.AUTOMATICO_IMPUESTO);
        assertThat(saldoAcreedor(ivaPorPagar, todosLosAsientos())).isEqualByComparingTo("130");
        assertThat(saldoAcreedor(rentaPorPagar, todosLosAsientos())).isEqualByComparingTo("60");
        tx.executeWithoutResult(s -> assertThat(repository.findById(d.id()).orElseThrow().getLineas()).hasSize(3));
    }

    @Test
    @DisplayName("recalcular: exige motivo de 10 a 300 caracteres (400), estado CALCULADA y el último mes abierto (409)")
    void recalcularCondiciones() {
        DeclaracionRtsDTO d = calcular();
        assertThatThrownBy(() -> servicio.recalcular(d.id(), "corto", usuario)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.recalcular(d.id(), "x".repeat(301), usuario)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.recalcular(999L, usuarioMotivo(), usuario)).isInstanceOf(NoSuchElementException.class);

        tx.executeWithoutResult(s -> cerrar(2027, 3));
        assertThatThrownBy(() -> servicio.recalcular(d.id(), usuarioMotivo(), usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessageContaining("está cerrado");
        assertThat(asientoRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("recalcular y anular rechazan una declaración PRESENTADA (409)")
    void recalcularYAnularSoloCalculada() {
        DeclaracionRtsDTO d = presentada();
        assertThatThrownBy(() -> servicio.recalcular(d.id(), usuarioMotivo(), usuario))
                .isInstanceOf(DeclaracionRtsConflictoException.class).hasMessageContaining("CALCULADA").hasMessageContaining("PRESENTADA");
        assertThatThrownBy(() -> servicio.anular(d.id(), usuarioMotivo(), usuario))
                .isInstanceOf(DeclaracionRtsConflictoException.class).hasMessageContaining("PRESENTADA");
    }

    @Test
    @DisplayName("recalcular con el cálculo incompleto se rechaza y deja el asiento y la declaración como estaban")
    void recalcularIncompleto() {
        DeclaracionRtsDTO d = calcular();
        actual = incompleto();
        assertThatThrownBy(() -> servicio.recalcular(d.id(), usuarioMotivo(), usuario)).isInstanceOf(DeclaracionRtsConflictoException.class);
        assertThat(asientoRepository.count()).isEqualTo(1);
        Long idAsiento = tx.execute(s -> repository.findById(d.id()).orElseThrow().getAsientoCuota().getIdAsiento());
        assertThat(idAsiento).isEqualTo(d.asientoCuotaId());
    }

    @Test
    @DisplayName("anular revierte el asiento (saldos en cero), pasa a ANULADA y libera el trimestre")
    void anular() {
        DeclaracionRtsDTO d = calcular();
        DeclaracionRtsDTO a = servicio.anular(d.id(), usuarioMotivo(), usuario);

        assertThat(a.estado()).isEqualTo("ANULADA");
        assertThat(a.motivoAnulacion()).isEqualTo(usuarioMotivo());
        assertThat(saldoAcreedor(ivaPorPagar, todosLosAsientos())).isEqualByComparingTo("0");
        assertThat(saldoAcreedor(rentaPorPagar, todosLosAsientos())).isEqualByComparingTo("0");
        assertThat(servicio.consultar(2027, 1, true).vigente()).isNull();
    }

    @Test
    @DisplayName("anular con el último mes cerrado se rechaza (409)")
    void anularMesCerrado() {
        DeclaracionRtsDTO d = calcular();
        tx.executeWithoutResult(s -> cerrar(2027, 3));
        assertThatThrownBy(() -> servicio.anular(d.id(), usuarioMotivo(), usuario)).isInstanceOf(DeclaracionRtsConflictoException.class);
    }

    // ── Presentar ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("presentar: registra número y fecha y pasa a PRESENTADA; valida número, fecha y estado")
    void presentar() {
        DeclaracionRtsDTO d = calcular();
        assertThatThrownBy(() -> servicio.presentar(d.id(), "  ", HOY, usuario)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.presentar(d.id(), "x".repeat(51), HOY, usuario)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.presentar(d.id(), "T-1", null, usuario)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.presentar(d.id(), "T-1", HOY.plusDays(1), usuario)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("futura");
        assertThatThrownBy(() -> servicio.presentar(d.id(), "T-1", HASTA.minusDays(1), usuario)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("anterior al fin del trimestre");

        DeclaracionRtsDTO p = servicio.presentar(d.id(), " TRIBU-123 ", LocalDate.of(2027, 4, 3), usuario);
        assertThat(p.estado()).isEqualTo("PRESENTADA");
        assertThat(p.numeroTribu()).isEqualTo("TRIBU-123");
        assertThat(p.fechaPresentacion()).isEqualTo(LocalDate.of(2027, 4, 3));

        assertThatThrownBy(() -> servicio.presentar(d.id(), "T-2", HOY, usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessageContaining("PRESENTADA");
    }

    @Test
    @DisplayName("presentar se rechaza si el cálculo de hoy difiere del congelado (otra cuota o otro conjunto de líneas)")
    void presentarConCalculoDistinto() {
        DeclaracionRtsDTO d = calcular();
        actual = resultado("100", "50", 1L, 2L, 3L); // mismas cuotas, una línea más
        assertThatThrownBy(() -> servicio.presentar(d.id(), "T-1", HOY, usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessage(DeclaracionRtsService.MSG_CAMBIO);
        actual = resultado("101", "50", 1L, 2L);
        assertThatThrownBy(() -> servicio.presentar(d.id(), "T-1", HOY, usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessage(DeclaracionRtsService.MSG_CAMBIO);
        actual = incompleto();
        assertThatThrownBy(() -> servicio.presentar(d.id(), "T-1", HOY, usuario)).isInstanceOf(DeclaracionRtsConflictoException.class);
        String estado = tx.execute(s -> repository.findById(d.id()).orElseThrow().getEstado().name());
        assertThat(estado).isEqualTo("CALCULADA");
    }

    // ── Pagar ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("pagar: DR 2.1.02.003 y 2.1.02.004 / CR Caja General; tras contabilizar y pagar el saldo de ambos pasivos es exactamente cero")
    void pagar() {
        DeclaracionRtsDTO d = presentada();
        DeclaracionRtsDTO p = servicio.pagar(d.id(), HOY, null, usuario);

        assertThat(p.estado()).isEqualTo("PAGADA");
        assertThat(p.fechaPago()).isEqualTo(HOY);
        assertThat(p.cuentaPagoCodigo()).isEqualTo("1.1.01.001");
        assertThat(lineas(p.asientoPagoId())).containsExactlyInAnyOrder("2.1.02.003 100.00/0.00", "2.1.02.004 50.00/0.00",
                "1.1.01.001 0.00/150.00");
        AsientoContable a = asiento(p.asientoPagoId());
        assertThat(a.getTipo()).isEqualTo(TipoAsiento.AUTOMATICO_IMPUESTO);
        assertThat(a.getFecha()).isEqualTo(HOY);
        List<Long> deLaDeclaracion = List.of(p.asientoCuotaId(), p.asientoPagoId());
        assertThat(saldoAcreedor(ivaPorPagar, deLaDeclaracion)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(saldoAcreedor(rentaPorPagar, deLaDeclaracion)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(servicio.consultar(2027, 1, true).saldoAFavor()).isNull();
    }

    @Test
    @DisplayName("pagar desde otra cuenta de activo (banco), editable")
    void pagarDesdeBanco() {
        DeclaracionRtsDTO d = presentada();
        DeclaracionRtsDTO p = servicio.pagar(d.id(), HOY, "1.1.02.001", usuario);
        assertThat(p.cuentaPagoCodigo()).isEqualTo("1.1.02.001");
        assertThat(lineas(p.asientoPagoId())).contains("1.1.02.001 0.00/150.00");
    }

    @Test
    @DisplayName("pagar: valida estado, fecha, cuenta de origen y período abierto")
    void pagarCondiciones() {
        DeclaracionRtsDTO c = calcular();
        assertThatThrownBy(() -> servicio.pagar(c.id(), HOY, null, usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessageContaining("PRESENTADA").hasMessageContaining("CALCULADA");
        servicio.presentar(c.id(), "TRIBU-9", LocalDate.of(2027, 4, 3), usuario);

        assertThatThrownBy(() -> servicio.pagar(c.id(), null, null, usuario)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.pagar(c.id(), HOY.plusDays(1), null, usuario)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("futura");
        assertThatThrownBy(() -> servicio.pagar(c.id(), LocalDate.of(2027, 4, 2), null, usuario)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("anterior a la de presentación");
        assertThatThrownBy(() -> servicio.pagar(c.id(), HOY, "9.9.9", usuario)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no existe");
        assertThatThrownBy(() -> servicio.pagar(c.id(), HOY, "2.1.02.003", usuario)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("activo");

        tx.executeWithoutResult(s -> cerrar(2027, 4));
        assertThatThrownBy(() -> servicio.pagar(c.id(), HOY, null, usuario)).isInstanceOf(PeriodoContableCerradoException.class);
        String estado = tx.execute(s -> repository.findById(c.id()).orElseThrow().getEstado().name());
        assertThat(estado).isEqualTo("PRESENTADA");
        assertThat(asientoRepository.count()).isEqualTo(1);
    }

    // ── Rectificar ───────────────────────────────────────────────────────────

    @Test
    @DisplayName("rectificar con aumento: nueva RECTIFICATIVA con asiento solo por la diferencia de cada impuesto, fechado hoy")
    void rectificarAumento() {
        DeclaracionRtsDTO original = presentada();
        actual = resultado("130", "60", 1L, 2L, 3L);

        DeclaracionRtsDTO r = servicio.rectificar(original.id(), usuario);

        assertThat(r.tipo()).isEqualTo("RECTIFICATIVA");
        assertThat(r.declaracionOriginalId()).isEqualTo(original.id());
        assertThat(r.estado()).isEqualTo("CALCULADA");
        assertThat(r.cuotaIva()).isEqualTo("130.00");
        assertThat(r.diferenciaIva()).isEqualTo("30.00");
        assertThat(r.diferenciaRenta()).isEqualTo("10.00");
        assertThat(lineas(r.asientoCuotaId())).containsExactlyInAnyOrder("5.1.03.001 30.00/0.00", "2.1.02.003 0.00/30.00",
                "5.4.01.001 10.00/0.00", "2.1.02.004 0.00/10.00");
        assertThat(asiento(r.asientoCuotaId()).getFecha()).isEqualTo(HOY);
        // la original queda intacta
        DeclaracionRtsDTO intacta = servicio.consultar(2027, 1, true).historial().get(0);
        assertThat(intacta.estado()).isEqualTo("PRESENTADA");
        assertThat(intacta.cuotaIva()).isEqualTo("100.00");
        assertThat(servicio.consultar(2027, 1, true).vigente().id()).isEqualTo(r.id());
    }

    @Test
    @DisplayName("rectificar con disminución: el asiento invierte el lado de cada impuesto; original pagada deja saldo a favor")
    void rectificarDisminucionConOriginalPagada() {
        DeclaracionRtsDTO original = pagada();
        actual = resultado("80", "45", 1L);

        DeclaracionRtsDTO r = servicio.rectificar(original.id(), usuario);

        assertThat(r.diferenciaIva()).isEqualTo("-20.00");
        assertThat(r.diferenciaRenta()).isEqualTo("-5.00");
        assertThat(lineas(r.asientoCuotaId())).containsExactlyInAnyOrder("2.1.02.003 20.00/0.00", "5.1.03.001 0.00/20.00",
                "2.1.02.004 5.00/0.00", "5.4.01.001 0.00/5.00");
        DeclaracionesRtsVistaDTO vista = servicio.consultar(2027, 1, true);
        assertThat(vista.saldoAFavor()).isNotNull();
        assertThat(new BigDecimal(vista.saldoAFavor().iva())).isEqualByComparingTo("20");
        assertThat(new BigDecimal(vista.saldoAFavor().renta())).isEqualByComparingTo("5");
        assertThat(new BigDecimal(vista.saldoAFavor().neto())).isEqualByComparingTo("25");

        // la rectificativa sigue el mismo ciclo; sin monto por pagar no se paga (queda PRESENTADA, sin compensación automática)
        servicio.presentar(r.id(), "TRIBU-456", HOY, usuario);
        assertThatThrownBy(() -> servicio.pagar(r.id(), HOY, null, usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessage(DeclaracionRtsService.MSG_SIN_MONTO_POR_PAGAR);
        assertThat(servicio.consultar(2027, 1, true).vigente().estado()).isEqualTo("PRESENTADA");
    }

    @Test
    @DisplayName("T-072 criterio 19: rectificativa con renta +10 e IVA −5 → DR 2.1.02.004 10 / CR 2.1.02.003 5 / CR Caja 5; su pasivo queda en cero")
    void pagarRectificativaSignosOpuestos() {
        DeclaracionRtsDTO original = pagada(); // 100 / 50
        actual = resultado("95", "60", 1L, 2L, 3L); // IVA −5, renta +10
        DeclaracionRtsDTO r = servicio.rectificar(original.id(), usuario);
        assertThat(r.totalAPagar()).isEqualTo("5.00");
        servicio.presentar(r.id(), "TRIBU-789", HOY, usuario);
        assertThat(servicio.consultar(2027, 1, true).acciones()).contains("PAGAR");

        DeclaracionRtsDTO p = servicio.pagar(r.id(), HOY, null, usuario);

        assertThat(lineas(p.asientoPagoId())).containsExactlyInAnyOrder("2.1.02.004 10.00/0.00", "2.1.02.003 0.00/5.00",
                "1.1.01.001 0.00/5.00");
        List<Long> deLaRectificativa = List.of(p.asientoCuotaId(), p.asientoPagoId());
        assertThat(saldoAcreedor(ivaPorPagar, deLaRectificativa)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(saldoAcreedor(rentaPorPagar, deLaRectificativa)).isEqualByComparingTo(BigDecimal.ZERO);
        DeclaracionesRtsVistaDTO vista = servicio.consultar(2027, 1, true);
        assertThat(vista.saldoAFavor()).isNull();
        assertThat(vista.vigente().estado()).isEqualTo("PAGADA");
    }

    @Test
    @DisplayName("pagar una rectificativa con IVA +30 y renta −5 paga el neto 25: DR 2.1.02.003 30 / CR 2.1.02.004 5 / CR Caja 25")
    void pagarRectificativaNeto() {
        DeclaracionRtsDTO original = pagada();
        actual = resultado("130", "45", 1L, 2L, 3L); // IVA +30, renta −5
        DeclaracionRtsDTO r = servicio.rectificar(original.id(), usuario);
        servicio.presentar(r.id(), "TRIBU-789", HOY, usuario);

        DeclaracionRtsDTO p = servicio.pagar(r.id(), HOY, null, usuario);

        assertThat(lineas(p.asientoPagoId())).containsExactlyInAnyOrder("2.1.02.003 30.00/0.00", "2.1.02.004 0.00/5.00",
                "1.1.01.001 0.00/25.00");
        assertThat(servicio.consultar(2027, 1, true).saldoAFavor()).isNull();
    }

    @Test
    @DisplayName("rectificativa con ambos impuestos a favor: Pagar → 409, sigue PRESENTADA, sin PAGAR en las acciones; saldo a favor por el neto")
    void rectificativaTotalmenteAFavor() {
        DeclaracionRtsDTO original = pagada();
        actual = resultado("80", "45", 1L);
        DeclaracionRtsDTO r = servicio.rectificar(original.id(), usuario);
        servicio.presentar(r.id(), "TRIBU-1", HOY, usuario);
        assertThat(r.totalAPagar()).isEqualTo("-25.00");

        assertThatThrownBy(() -> servicio.pagar(r.id(), HOY, null, usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessage(DeclaracionRtsService.MSG_SIN_MONTO_POR_PAGAR);
        DeclaracionesRtsVistaDTO v = servicio.consultar(2027, 1, true);
        assertThat(v.vigente().estado()).isEqualTo("PRESENTADA");
        assertThat(v.acciones()).doesNotContain("PAGAR");
        assertThat(new BigDecimal(v.saldoAFavor().neto())).isEqualByComparingTo("25");
    }

    @Test
    @DisplayName("una original en cero no se puede pagar (409): no hay monto por pagar")
    void originalEnCeroNoSePaga() {
        actual = resultado("0", "0", 1L);
        DeclaracionRtsDTO d = presentada();
        assertThat(d.totalAPagar()).isEqualTo("0.00");
        assertThatThrownBy(() -> servicio.pagar(d.id(), HOY, null, usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessage(DeclaracionRtsService.MSG_SIN_MONTO_POR_PAGAR);
        assertThat(servicio.consultar(2027, 1, true).acciones()).doesNotContain("PAGAR");
    }

    @Test
    @DisplayName("rectificar: solo PRESENTADA o PAGADA, solo la vigente, con diferencia y con el período de hoy abierto (409)")
    void rectificarCondiciones() {
        DeclaracionRtsDTO c = calcular();
        assertThatThrownBy(() -> servicio.rectificar(c.id(), usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessageContaining("PRESENTADA o PAGADA");
        servicio.presentar(c.id(), "TRIBU-1", HOY, usuario);

        assertThatThrownBy(() -> servicio.rectificar(c.id(), usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessage(DeclaracionRtsService.MSG_SIN_DIFERENCIA);

        actual = resultado("120", "50", 1L, 2L);
        tx.executeWithoutResult(s -> cerrar(2027, 4));
        assertThatThrownBy(() -> servicio.rectificar(c.id(), usuario)).isInstanceOf(PeriodoContableCerradoException.class);
        assertThat(repository.count()).isEqualTo(1);
        tx.executeWithoutResult(s -> periodoRepository.deleteAllInBatch());

        DeclaracionRtsDTO r = servicio.rectificar(c.id(), usuario);
        assertThatThrownBy(() -> servicio.rectificar(c.id(), usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessageContaining("vigente");
        assertThatThrownBy(() -> servicio.rectificar(r.id(), usuario)).isInstanceOf(DeclaracionRtsConflictoException.class)
                .hasMessageContaining("PRESENTADA o PAGADA");
    }

    @Test
    @DisplayName("recalcular y anular una rectificativa CALCULADA revierten solo su asiento (la original no se toca)")
    void recalcularYAnularRectificativa() {
        DeclaracionRtsDTO original = presentada();
        actual = resultado("130", "60", 1L, 2L, 3L);
        DeclaracionRtsDTO r = servicio.rectificar(original.id(), usuario);

        actual = resultado("140", "60", 1L, 2L, 3L);
        DeclaracionRtsDTO rec = servicio.recalcular(r.id(), usuarioMotivo(), usuario);
        assertThat(rec.diferenciaIva()).isEqualTo("40.00");
        assertThat(rec.asientoCuotaId()).isNotEqualTo(r.asientoCuotaId());
        assertThat(lineas(rec.asientoCuotaId())).contains("5.1.03.001 40.00/0.00");

        DeclaracionRtsDTO anulada = servicio.anular(r.id(), usuarioMotivo(), usuario);
        assertThat(anulada.estado()).isEqualTo("ANULADA");
        List<Long> deLaOriginal = List.of(original.asientoCuotaId());
        assertThat(saldoAcreedor(ivaPorPagar, todosLosAsientos())).isEqualByComparingTo("100");
        assertThat(saldoAcreedor(ivaPorPagar, deLaOriginal)).isEqualByComparingTo("100");
        assertThat(servicio.consultar(2027, 1, true).vigente().id()).isEqualTo(original.id());
    }

    // ── Consulta y acciones ──────────────────────────────────────────────────

    @Test
    @DisplayName("consultar: acciones válidas según estado y permiso; sin D105_DECLARAR no hay acciones")
    void accionesSegunEstado() {
        DeclaracionesRtsVistaDTO v = servicio.consultar(2027, 1, true);
        assertThat(v.vigente()).isNull();
        assertThat(v.hoy().cuotaTotal()).isEqualTo("150.00");
        assertThat(v.acciones()).containsExactly("CALCULAR");
        assertThat(servicio.consultar(2027, 1, false).acciones()).isEmpty();
        assertThat(servicio.consultar(2027, 1, false).puedeDeclarar()).isFalse();

        DeclaracionRtsDTO d = calcular();
        v = servicio.consultar(2027, 1, true);
        assertThat(v.vigente().id()).isEqualTo(d.id());
        assertThat(v.difiere()).isFalse();
        assertThat(v.acciones()).containsExactlyInAnyOrder("RECALCULAR", "ANULAR", "PRESENTAR");

        actual = resultado("101", "50", 1L, 2L);
        v = servicio.consultar(2027, 1, true);
        assertThat(v.difiere()).isTrue();
        assertThat(v.acciones()).containsExactlyInAnyOrder("RECALCULAR", "ANULAR");

        actual = resultado("100", "50", 1L, 2L);
        servicio.presentar(d.id(), "T-1", HOY, usuario);
        assertThat(servicio.consultar(2027, 1, true).acciones()).containsExactly("PAGAR");

        actual = resultado("90", "50", 1L, 2L);
        assertThat(servicio.consultar(2027, 1, true).acciones()).containsExactlyInAnyOrder("PAGAR", "RECTIFICAR");

        actual = resultado("100", "50", 1L, 2L);
        servicio.pagar(d.id(), HOY, null, usuario);
        assertThat(servicio.consultar(2027, 1, true).acciones()).isEmpty();

        tx.executeWithoutResult(s -> cerrar(2027, 3));
        assertThat(servicio.consultar(2027, 1, true).historial()).hasSize(1);
    }

    @Test
    @DisplayName("consultar con parámetros sin definir informa hoyError y no falla")
    void consultarSinParametros() {
        when(calculo.calcular(DESDE, HASTA)).thenThrow(
                new api.astro.whats_orders_manager.modules.d105.service.RedondeoRtsNoDefinidoException(HASTA, DESDE));
        DeclaracionesRtsVistaDTO v = servicio.consultar(2027, 1, true);
        assertThat(v.hoy()).isNull();
        assertThat(v.hoyError()).contains("regla de redondeo");
        assertThat(v.acciones()).isEmpty();
    }

    // ── T-073 ────────────────────────────────────────────────────────────────

    private static D105Resultado conBorradores(D105Resultado r, long borradores) {
        return new D105Resultado(r.desde(), r.hasta(), r.tramo(), r.intervalosSimplificado(), r.intervalosExcluidos(),
                r.diasExcluidos(), r.tramoCambiaEnRango(), r.estado(), r.lineas(), r.resumen(), r.totalComputable(), r.cuotaIva(),
                r.renta(), r.cuotaTotal(), r.cuotaRedondeada(), r.avisos(), borradores);
    }

    /** Copia del resultado con el monto computable y la categoría de una línea cambiados. */
    private static D105Resultado conLineaCambiada(D105Resultado r, long lineaId, String monto, CategoriaD105 categoria) {
        List<D105Resultado.Linea> lineas = r.lineas().stream().map(l -> l.lineaId() != lineaId ? l
                : new D105Resultado.Linea(l.fechaComprobante(), l.cxpId(), l.cxpNumero(), l.proveedorCedula(), l.proveedorNombre(),
                        l.regimenProveedor(), l.numeroComprobante(), l.claveComprobante(), l.cuentaCodigo(), l.cuentaNombre(),
                        l.codigoTarifa(), l.moneda(), l.tipoCambio(), l.base(), l.iva(), l.baseCrc(), l.ivaCrc(), l.totalCrc(), bd(monto),
                        categoria, l.incluida(), l.motivo(), l.lineaId())).toList();
        return new D105Resultado(r.desde(), r.hasta(), r.tramo(), r.intervalosSimplificado(), r.intervalosExcluidos(),
                r.diasExcluidos(), r.tramoCambiaEnRango(), r.estado(), lineas, r.resumen(), r.totalComputable(), r.cuotaIva(),
                r.renta(), r.cuotaTotal(), r.cuotaRedondeada(), r.avisos(), r.borradoresSinConfirmar());
    }

    @Test
    @DisplayName("T-073 criterio 6: una CxP tardía aparece como NUEVA con la diferencia por impuesto; la pantalla ofrece RECTIFICAR")
    void cambiosConCxpTardia() {
        presentada();
        actual = resultado("115", "57", 1L, 2L, 3L);
        DeclaracionesRtsVistaDTO v = servicio.consultar(2027, 1, true);
        assertThat(v.cambios()).hasSize(1);
        DeclaracionesRtsVistaDTO.Cambio c = v.cambios().get(0);
        assertThat(c.tipo()).isEqualTo("NUEVA");
        assertThat(c.cxpLineaId()).isEqualTo(3L);
        assertThat(c.numeroCxp()).isEqualTo("CP-3");
        assertThat(c.computableAntes()).isNull();
        assertThat(c.computableHoy()).isEqualTo("1000.00");
        assertThat(v.diferenciaCambios().iva()).isEqualTo("15.00");
        assertThat(v.diferenciaCambios().renta()).isEqualTo("7.00");
        assertThat(v.acciones()).contains("RECTIFICAR");
    }

    @Test
    @DisplayName("T-073 criterio 6: una CxP anulada aparece como ANULADA; un monto o una categoría distintos, como CAMBIADA")
    void cambiosConCxpAnuladaYCambiada() {
        pagada();
        actual = resultado("50", "25", 1L);
        DeclaracionesRtsVistaDTO v = servicio.consultar(2027, 1, true);
        assertThat(v.cambios()).hasSize(1);
        assertThat(v.cambios().get(0).tipo()).isEqualTo("ANULADA");
        assertThat(v.cambios().get(0).cxpLineaId()).isEqualTo(2L);
        assertThat(v.cambios().get(0).computableAntes()).isEqualTo("1000.00");
        assertThat(v.cambios().get(0).categoriaAntes()).isEqualTo("CAT_13");
        assertThat(v.diferenciaCambios().iva()).isEqualTo("-50.00");
        assertThat(v.diferenciaCambios().renta()).isEqualTo("-25.00");
        assertThat(v.acciones()).contains("RECTIFICAR");

        actual = conLineaCambiada(resultado("100", "50", 1L, 2L), 2L, "900.00", CategoriaD105.CAT_4);
        DeclaracionesRtsVistaDTO w = servicio.consultar(2027, 1, true);
        assertThat(w.cambios()).hasSize(1);
        DeclaracionesRtsVistaDTO.Cambio c = w.cambios().get(0);
        assertThat(c.tipo()).isEqualTo("CAMBIADA");
        assertThat(c.categoriaAntes()).isEqualTo("CAT_13");
        assertThat(c.categoriaHoy()).isEqualTo("CAT_4");
        assertThat(c.computableAntes()).isEqualTo("1000.00");
        assertThat(c.computableHoy()).isEqualTo("900.00");
    }

    @Test
    @DisplayName("T-073 criterio 6: sin cambios la lista está vacía y no hay RECTIFICAR; sin declaración PRESENTADA o PAGADA no hay lista")
    void cambiosSoloConPresentadaOPagada() {
        assertThat(servicio.consultar(2027, 1, true).cambios()).isNull();
        calcular();
        DeclaracionesRtsVistaDTO calculada = servicio.consultar(2027, 1, true);
        assertThat(calculada.cambios()).isNull();
        assertThat(calculada.diferenciaCambios()).isNull();
        servicio.presentar(calculada.vigente().id(), "TRIBU-1", LocalDate.of(2027, 4, 3), usuario);
        DeclaracionesRtsVistaDTO v = servicio.consultar(2027, 1, true);
        assertThat(v.cambios()).isEmpty();
        assertThat(v.diferenciaCambios().iva()).isEqualTo("0.00");
        assertThat(v.acciones()).doesNotContain("RECTIFICAR");
    }

    @Test
    @DisplayName("T-073 criterio 7: con borradores pendientes calcular exige confirmar con motivo (409 con la cantidad) y guarda el motivo")
    void borradoresPendientes() {
        actual = conBorradores(resultado("100", "50", 1L, 2L), 2);
        assertThat(servicio.consultar(2027, 1, true).borradoresPendientes()).isEqualTo(2);

        assertThatThrownBy(this::calcular).isInstanceOf(BorradoresPendientesException.class)
                .hasMessage("Hay 2 borradores de compra pendientes en el trimestre; confirme con un motivo para contabilizar")
                .satisfies(e -> assertThat(((BorradoresPendientesException) e).getBorradores()).isEqualTo(2));
        assertThatThrownBy(() -> servicio.calcular(2027, 1, true, "corto", usuario)).isInstanceOf(BorradoresPendientesException.class);
        assertThatThrownBy(() -> servicio.calcular(2027, 1, false, "Faltan compras que no llegarán nunca", usuario))
                .isInstanceOf(BorradoresPendientesException.class);
        assertThat(repository.count()).isZero();

        DeclaracionRtsDTO d = servicio.calcular(2027, 1, true, "  Los borradores son compras de abril mal fechadas  ", usuario);
        assertThat(d.estado()).isEqualTo("CALCULADA");
        assertThat(d.motivoBorradores()).isEqualTo("Los borradores son compras de abril mal fechadas");
        assertThat(servicio.consultar(2027, 1, true).vigente().motivoBorradores()).isEqualTo(d.motivoBorradores());
    }

    @Test
    @DisplayName("T-073 criterio 7: sin borradores no se pide nada y la confirmación enviada se ignora")
    void sinBorradoresNoSePideNada() {
        assertThat(servicio.consultar(2027, 1, true).borradoresPendientes()).isZero();
        DeclaracionRtsDTO d = calcular();
        assertThat(d.motivoBorradores()).isNull();
        servicio.anular(d.id(), "Se anula para repetir el cálculo", usuario);
        DeclaracionRtsDTO otra = servicio.calcular(2027, 1, true, "Motivo que no hace falta", usuario);
        assertThat(otra.motivoBorradores()).isNull();
    }

    @Test
    @DisplayName("T-073 criterio 5: la declaración CALCULADA con un tramo que ya no es el vigente en el último día muestra avisoRecalcular")
    void avisoRecalcular() {
        calcular();
        assertThat(servicio.consultar(2027, 1, true).avisoRecalcular()).isNull();
        ParametroRts otro = ParametroRts.builder().id(2L).vigenteDesde(LocalDate.of(2027, 2, 1)).factorRenta(new BigDecimal("0.010"))
                .baseConIva(true).redondeo(RedondeoRts.COLONES).build();
        when(parametros.vigenteEn(any())).thenReturn(otro);
        assertThat(servicio.consultar(2027, 1, true).avisoRecalcular())
                .isEqualTo("Los parámetros del trimestre cambiaron desde que se contabilizó; recalcule");
    }

    @Test
    @DisplayName("T-073 criterio 2 (base real): marzo se bloquea sin ORIGINAL en CALCULADA o posterior; ANULADA no cuenta; CALCULADA, PRESENTADA y PAGADA sí")
    void cierreDeMarzoSegunLaDeclaracion() {
        YearMonth marzo = YearMonth.of(2027, 3);
        assertThat(reglaCierre.validar(marzo, HOY)).contains(PrevalidacionD105Declarado.MENSAJE);

        DeclaracionRtsDTO d = calcular();
        assertThat(reglaCierre.validar(marzo, HOY)).isEmpty();
        servicio.anular(d.id(), "Se anula para repetir el cálculo", usuario);
        assertThat(reglaCierre.validar(marzo, HOY)).as("solo ANULADA").contains(PrevalidacionD105Declarado.MENSAJE);

        DeclaracionRtsDTO otra = calcular();
        servicio.presentar(otra.id(), "TRIBU-1", LocalDate.of(2027, 4, 3), usuario);
        assertThat(reglaCierre.validar(marzo, HOY)).as("PRESENTADA").isEmpty();
        servicio.pagar(otra.id(), HOY, null, usuario);
        assertThat(reglaCierre.validar(marzo, HOY)).as("PAGADA").isEmpty();

        assertThat(reglaCierre.validar(YearMonth.of(2027, 2), HOY)).isEmpty();
    }

    @Test
    @DisplayName("T-073 criterio 1 (base real): un trimestre sin días SIMPLIFICADO no se bloquea aunque no haya declaración")
    void trimestreGeneralNoSeBloquea() {
        when(politica.intervalosSimplificado(any(), any())).thenReturn(new Intervalos(List.of(), List.of()));
        assertThat(reglaCierre.validar(YearMonth.of(2026, 12), HOY)).isEmpty();
        assertThat(reglaCierre.validar(YearMonth.of(2027, 3), HOY)).isEmpty();
    }

    @Test
    @DisplayName("T-073 criterio 8 (base real): el resumen del paquete es el de la declaración vigente del trimestre; ANULADA o mes intermedio, ninguno")
    void resumenDelPaquete() {
        assertThat(resumenPaquete.resumenDelUltimoMes(LocalDate.of(2027, 3, 1), HASTA)).isEmpty();
        DeclaracionRtsDTO d = calcular();
        var r = resumenPaquete.resumenDelUltimoMes(LocalDate.of(2027, 3, 1), HASTA).orElseThrow();
        assertThat(r.estado()).isEqualTo("CALCULADA");
        assertThat(r.cuotaIva()).isEqualByComparingTo("100");
        assertThat(r.renta()).isEqualByComparingTo("50");
        assertThat(r.totalAPagar()).isEqualByComparingTo("150");
        assertThat(r.asientoCuota()).startsWith("ASI-");
        assertThat(r.numeroTribu()).isNull();
        servicio.presentar(d.id(), "TRIBU-77", LocalDate.of(2027, 4, 3), usuario);
        assertThat(resumenPaquete.resumenDelUltimoMes(DESDE, HASTA).orElseThrow().numeroTribu()).isEqualTo("TRIBU-77");
        assertThat(resumenPaquete.resumenDelUltimoMes(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28))).isEmpty();
        servicio.pagar(d.id(), HOY, null, usuario);
        assertThat(resumenPaquete.resumenDelUltimoMes(DESDE, HASTA).orElseThrow().estado()).isEqualTo("PAGADA");
    }
}
