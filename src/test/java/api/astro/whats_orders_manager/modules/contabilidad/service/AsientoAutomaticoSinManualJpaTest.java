package api.astro.whats_orders_manager.modules.contabilidad.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionRtsDTO;
import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import api.astro.whats_orders_manager.modules.d105.model.RedondeoRts;
import api.astro.whats_orders_manager.modules.d105.service.AsientoDeclaracionRtsService;
import api.astro.whats_orders_manager.modules.d105.service.D105CalculoService;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Estado;
import api.astro.whats_orders_manager.modules.d105.service.DeclaracionRtsService;
import api.astro.whats_orders_manager.modules.d105.service.ParametroRtsService;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte.Intervalos;
import api.astro.whats_orders_manager.modules.regimen.RelojMutable;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import api.astro.whats_orders_manager.shared.secuencia.SecuenciaServiceJpa;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PreInsertEvent;
import org.hibernate.event.spi.PreInsertEventListener;
import org.hibernate.event.spi.PreUpdateEvent;
import org.hibernate.event.spi.PreUpdateEventListener;
import org.hibernate.internal.SessionFactoryImpl;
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
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T-079 / P-151 (criterio 8): prueba con JPA/Hibernate real (H2), listeners de inserción/actualización de Hibernate,
 * {@code AuditingEntityListener} ({@link AuditorAware}), espía de {@link AsientoContableService} y registro de actividad,
 * demostrando que crear asientos automáticos —directamente o mediante el ciclo D-105 (cuota, pago, rectificativa y
 * reversión)— nunca pasa por {@link TipoAsiento#MANUAL}.
 */
@DataJpaTest(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-only",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
@Import({
    AsientoAutomaticoService.class,
    AsientoContableService.class,
    NumeracionDocumentos.class,
    SecuenciaServiceJpa.class,
    ValidadorPeriodoAsiento.class,
    AsientoDeclaracionRtsService.class,
    DeclaracionRtsService.class,
    AsientoAutomaticoSinManualJpaTest.ObservadoresConfig.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("T-079 / P-151 — criterio 8: ningún listener, evento ni auditoría ve un asiento automático como MANUAL")
class AsientoAutomaticoSinManualJpaTest {

    private static final LocalDate DESDE = LocalDate.of(2027, 1, 1);
    private static final LocalDate HASTA = LocalDate.of(2027, 3, 31);
    private static final LocalDate HOY = LocalDate.of(2027, 4, 5);
    private static final RelojMutable RELOJ = new RelojMutable(HOY);
    private static final int AUDITOR_ID = 42;

    record EventoHibernate(String fase, TipoAsiento tipoEntidad, Object tipoEstadoJdbc,
                           Object tipoAnteriorJdbc, EstadoAsiento estadoEntidad) {
    }

    static class ObservadorHibernate implements PreInsertEventListener, PreUpdateEventListener {

        private final List<EventoHibernate> eventos = new CopyOnWriteArrayList<>();

        void limpiar() {
            eventos.clear();
        }

        List<EventoHibernate> eventos() {
            return List.copyOf(eventos);
        }

        @Override
        public boolean onPreInsert(PreInsertEvent event) {
            if (event.getEntity() instanceof AsientoContable asiento) {
                Object tipoJdbc = valorPropiedad(event.getPersister().getPropertyNames(), event.getState(), "tipo");
                eventos.add(new EventoHibernate("PRE_INSERT", asiento.getTipo(), tipoJdbc, null, asiento.getEstado()));
            }
            return false;
        }

        @Override
        public boolean onPreUpdate(PreUpdateEvent event) {
            if (event.getEntity() instanceof AsientoContable asiento) {
                String[] nombres = event.getPersister().getPropertyNames();
                Object tipoJdbc = valorPropiedad(nombres, event.getState(), "tipo");
                Object tipoAnterior = event.getOldState() != null ? valorPropiedad(nombres, event.getOldState(), "tipo") : null;
                eventos.add(new EventoHibernate("PRE_UPDATE", asiento.getTipo(), tipoJdbc, tipoAnterior, asiento.getEstado()));
            }
            return false;
        }

        private static Object valorPropiedad(String[] nombres, Object[] estado, String propiedad) {
            for (int i = 0; i < nombres.length; i++) {
                if (propiedad.equals(nombres[i])) {
                    return estado[i];
                }
            }
            return null;
        }
    }

    @TestConfiguration
    @EnableJpaAuditing(auditorAwareRef = "auditorObservador")
    static class ObservadoresConfig {

        @Bean
        @Primary
        java.time.Clock clock() {
            return RELOJ;
        }

        @Bean
        AtomicInteger contadorAuditor() {
            return new AtomicInteger();
        }

        @Bean
        AuditorAware<Integer> auditorObservador(AtomicInteger contadorAuditor) {
            return () -> {
                contadorAuditor.incrementAndGet();
                return Optional.of(AUDITOR_ID);
            };
        }

        @Bean
        ObservadorHibernate observadorHibernate() {
            return new ObservadorHibernate();
        }

        @Bean
        RegistradorListeners registradorListeners(EntityManagerFactory emf, ObservadorHibernate observador) {
            return new RegistradorListeners(emf, observador);
        }
    }

    static class RegistradorListeners {
        private final EntityManagerFactory emf;
        private final ObservadorHibernate observador;

        RegistradorListeners(EntityManagerFactory emf, ObservadorHibernate observador) {
            this.emf = emf;
            this.observador = observador;
        }

        @PostConstruct
        void registrar() {
            SessionFactoryImpl sf = emf.unwrap(SessionFactoryImpl.class);
            EventListenerRegistry registry = sf.getServiceRegistry().getService(EventListenerRegistry.class);
            registry.getEventListenerGroup(EventType.PRE_INSERT).appendListener(observador);
            registry.getEventListenerGroup(EventType.PRE_UPDATE).appendListener(observador);
        }
    }

    @Autowired private AsientoAutomaticoService asientoAutomaticoService;
    @Autowired private DeclaracionRtsService declaracionRtsService;
    @Autowired private AsientoContableRepository asientoRepository;
    @Autowired private DetalleAsientoRepository detalleRepository;
    @Autowired private CuentaContableRepository cuentaRepository;
    @Autowired private ParametroContableRepository parametroRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObservadorHibernate observadorHibernate;
    @Autowired private AtomicInteger contadorAuditor;

    @MockitoSpyBean private AsientoContableService asientoContableService;
    @MockitoBean private D105CalculoService calculo;
    @MockitoBean private ParametroRtsService parametros;
    @MockitoBean private PoliticaRegimenReporte politica;
    @MockitoBean private UsuarioActividadService actividad;

    private TransactionTemplate tx;
    private Usuario usuario;
    private D105Resultado actual;
    private CuentaContable gastoIva;
    private CuentaContable ivaPorPagar;

    @BeforeEach
    void setUp() {
        RELOJ.fijar(HOY);
        tx = new TransactionTemplate(transactionManager);
        usuario = mock(Usuario.class);
        when(usuario.getIdUsuario()).thenReturn(AUDITOR_ID);
        tx.executeWithoutResult(s -> {
            cuenta("1.1.01.001", TipoCuenta.ACTIVO);
            ivaPorPagar = cuenta("2.1.02.003", TipoCuenta.PASIVO);
            CuentaContable rentaPorPagar = cuenta("2.1.02.004", TipoCuenta.PASIVO);
            gastoIva = cuenta("5.1.03.001", TipoCuenta.EGRESO);
            CuentaContable gastoRenta = cuenta("5.4.01.001", TipoCuenta.EGRESO);
            clave(AsientoDeclaracionRtsService.CLAVE_IVA_POR_PAGAR, ivaPorPagar);
            clave(AsientoDeclaracionRtsService.CLAVE_RENTA_POR_PAGAR, rentaPorPagar);
            clave(AsientoDeclaracionRtsService.CLAVE_GASTO_CUOTA_IVA, gastoIva);
            clave(AsientoDeclaracionRtsService.CLAVE_GASTO_RENTA, gastoRenta);
        });
        ParametroRts tramo = ParametroRts.builder().id(1L).vigenteDesde(DESDE).factorRenta(new BigDecimal("0.010"))
            .baseConIva(true).redondeo(RedondeoRts.COLONES).build();
        when(parametros.vigenteEn(any())).thenReturn(tramo);
        when(politica.intervalosSimplificado(any(), any())).thenReturn(
            new Intervalos(List.of(new PoliticaRegimenReporte.Tramo(DESDE, HASTA, null)), List.of()));
        actual = resultado("100", "50", 1L, 2L);
        when(calculo.calcular(DESDE, HASTA)).thenAnswer(inv -> actual);

        // Limpiar observadores después de preparar las cuentas/parámetros de fixture
        observadorHibernate.limpiar();
        contadorAuditor.set(0);
    }

    @AfterEach
    void limpiar() {
        observadorHibernate.limpiar();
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
            cuentaRepository.deleteAllInBatch();
        });
    }

    @Test
    @DisplayName("AsientoAutomaticoService persiste directamente como AUTOMATICO_IMPUESTO en un solo PRE_INSERT, sin PRE_UPDATE ni MANUAL")
    void crearAutomaticoDirectoNuncaPasaPorManual() {
        AsientoContable creado = asientoAutomaticoService.crearContabilizado(SolicitudAsientoAutomatico.builder()
            .tipo(TipoAsiento.AUTOMATICO_IMPUESTO)
            .origenDocumento("Declaración D-105 2027-T1")
            .fecha(HASTA)
            .concepto("D-105 2027-T1: prueba directa")
            .detalles(List.of(linea(gastoIva, "100.00", "0"), linea(ivaPorPagar, "0", "100.00")))
            .build());

        assertThat(observadorHibernate.eventos()).hasSize(1);
        EventoHibernate ev = observadorHibernate.eventos().get(0);
        assertThat(ev.fase()).isEqualTo("PRE_INSERT");
        assertThat(ev.tipoEntidad()).isEqualTo(TipoAsiento.AUTOMATICO_IMPUESTO);
        assertThat(ev.tipoEstadoJdbc()).isEqualTo(TipoAsiento.AUTOMATICO_IMPUESTO);
        assertThat(ev.estadoEntidad()).isEqualTo(EstadoAsiento.CONTABILIZADO);
        assertThat(observadorHibernate.eventos())
            .noneMatch(e -> e.tipoEntidad() == TipoAsiento.MANUAL
                || e.tipoEstadoJdbc() == TipoAsiento.MANUAL
                || e.tipoAnteriorJdbc() == TipoAsiento.MANUAL
                || "PRE_UPDATE".equals(e.fase()));

        // AuditingEntityListener corrió sobre el asiento sin pasar nunca por MANUAL
        assertThat(contadorAuditor.get()).isGreaterThan(0);
        assertThat(creado.getCreadoPor()).isEqualTo(AUDITOR_ID);
        assertThat(creado.getFechaCreacion()).isNotNull();

        // Fila persistida en BD y cero llamadas a AsientoContableService.crear/contabilizar
        String tipoEnBd = jdbc.queryForObject(
            "SELECT tipo FROM asientos_contables WHERE id = ?", String.class, creado.getIdAsiento());
        assertThat(tipoEnBd).isEqualTo("AUTOMATICO_IMPUESTO");
        verify(asientoContableService, never()).crear(any());
        verify(asientoContableService, never()).contabilizar(any());
    }

    @Test
    @DisplayName("ciclo D-105 completo (calcular, presentar, pagar, rectificar, recalcular): ningún evento, listener ni actividad ve MANUAL")
    void cicloD105NuncaPasaPorManual() {
        List<String> tiposEnBdDuranteActividad = new ArrayList<>();
        doAnswer(inv -> {
            tiposEnBdDuranteActividad.addAll(
                jdbc.queryForList("SELECT tipo FROM asientos_contables", String.class));
            return null;
        }).when(actividad).registrarActividad(anyInt(), anyString(), anyString(), anyString(), anyInt());

        DeclaracionRtsDTO original = declaracionRtsService.calcular(2027, 1, usuario);
        declaracionRtsService.presentar(original.id(), "TRIBU-79", LocalDate.of(2027, 4, 3), usuario);
        declaracionRtsService.pagar(original.id(), HOY, null, usuario);

        actual = resultado("130", "60", 1L, 2L, 3L);
        DeclaracionRtsDTO rectificativa = declaracionRtsService.rectificar(original.id(), usuario);

        actual = resultado("140", "60", 1L, 2L, 3L);
        declaracionRtsService.recalcular(rectificativa.id(), "Ajuste tardío de factura", usuario);

        // Cuota original + pago + rectificativa + reversión de rectificativa + nueva cuota recalculada = 5 asientos
        List<EventoHibernate> eventos = observadorHibernate.eventos();
        assertThat(eventos).isNotEmpty();
        assertThat(eventos)
            .as("ningún evento de Hibernate (PRE_INSERT ni PRE_UPDATE) observa MANUAL")
            .noneMatch(e -> e.tipoEntidad() == TipoAsiento.MANUAL
                || e.tipoEstadoJdbc() == TipoAsiento.MANUAL
                || e.tipoAnteriorJdbc() == TipoAsiento.MANUAL);
        assertThat(eventos)
            .allSatisfy(e -> {
                assertThat(e.tipoEntidad()).isEqualTo(TipoAsiento.AUTOMATICO_IMPUESTO);
                assertThat(e.tipoEstadoJdbc()).isEqualTo(TipoAsiento.AUTOMATICO_IMPUESTO);
            });

        // Ningún registro de actividad observó jamás una fila MANUAL en la tabla de asientos
        assertThat(tiposEnBdDuranteActividad).isNotEmpty().containsOnly("AUTOMATICO_IMPUESTO");

        // AsientoContableService.crear y contabilizar jamás fueron invocados
        verify(asientoContableService, never()).crear(any());
        verify(asientoContableService, never()).contabilizar(any());

        // Todas las filas en BD son AUTOMATICO_IMPUESTO y CONTABILIZADO
        List<String> tiposFinales = jdbc.queryForList("SELECT tipo FROM asientos_contables", String.class);
        assertThat(tiposFinales).hasSize(5).containsOnly("AUTOMATICO_IMPUESTO");
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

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

    private static DetalleAsiento linea(CuentaContable cuenta, String debe, String haber) {
        DetalleAsiento d = new DetalleAsiento();
        d.setCuenta(cuenta);
        d.setDebe(new BigDecimal(debe));
        d.setHaber(new BigDecimal(haber));
        d.setDescripcion("Línea " + cuenta.getCodigo());
        return d;
    }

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
        D105Resultado.TramoAplicado tramo = new D105Resultado.TramoAplicado(1L, DESDE, null, bd("0.010000"), true,
            List.of("5.3.01"), java.util.Map.of());
        return new D105Resultado(DESDE, HASTA, tramo, List.of(new PoliticaRegimenReporte.Tramo(DESDE, HASTA, null)), List.of(), 0,
            false, Estado.COMPLETO, lineas, resumen, total, bd(cuotaIva), bd(renta), bd(cuotaIva).add(bd(renta)),
            bd(cuotaIva).add(bd(renta)), List.of(), 0);
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }
}
