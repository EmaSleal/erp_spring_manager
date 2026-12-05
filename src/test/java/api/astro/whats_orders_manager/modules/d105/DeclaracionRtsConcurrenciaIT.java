package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoAutomaticoService;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import api.astro.whats_orders_manager.modules.d105.model.RedondeoRts;
import api.astro.whats_orders_manager.modules.d105.repository.DeclaracionRtsRepository;
import api.astro.whats_orders_manager.modules.d105.service.AsientoDeclaracionRtsService;
import api.astro.whats_orders_manager.modules.d105.service.D105CalculoService;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado;
import api.astro.whats_orders_manager.modules.d105.service.DeclaracionRtsConflictoException;
import api.astro.whats_orders_manager.modules.d105.service.DeclaracionRtsService;
import api.astro.whats_orders_manager.modules.d105.service.ParametroRtsService;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte.Intervalos;
import api.astro.whats_orders_manager.modules.regimen.RelojMutable;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import api.astro.whats_orders_manager.shared.secuencia.SecuenciaServiceJpa;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * T-072 (criterio 8): dos hilos calculan a la vez el D-105 del mismo trimestre sobre MySQL real. El índice único sobre la
 * columna generada (la misma expresión que V71) deja una sola ORIGINAL no ANULADA: un hilo gana y el otro termina con el
 * conflicto (no con un error genérico), sin dejar asientos huérfanos.
 *
 * Las dos llamadas se encuentran dentro del cálculo (barrera), es decir después de la verificación previa del servicio, de modo
 * que la carrera la decide el índice y no el chequeo. Base: MySQL en Testcontainers (t072-it-mysql-conc), tmpfs.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create",
        "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({AsientoAutomaticoService.class, AsientoContableService.class, NumeracionDocumentos.class, SecuenciaServiceJpa.class, ValidadorPeriodoAsiento.class,
        AsientoDeclaracionRtsService.class, DeclaracionRtsService.class, DeclaracionRtsConcurrenciaIT.Reloj.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Testcontainers
@DisplayName("T-072 — una sola ORIGINAL no anulada por año y trimestre, con dos hilos (MySQL)")
class DeclaracionRtsConcurrenciaIT {

    static final LocalDate DESDE = LocalDate.of(2027, 1, 1);
    static final LocalDate HASTA = LocalDate.of(2027, 3, 31);

    @Container
    @SuppressWarnings("resource")
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedor("t072conc", "t072-it-mysql-conc");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    @TestConfiguration
    static class Reloj {
        @Bean
        @Primary
        java.time.Clock clock() {
            return new RelojMutable(LocalDate.of(2027, 4, 5));
        }
    }

    @Autowired private DeclaracionRtsService servicio;
    @Autowired private DeclaracionRtsRepository repository;
    @Autowired private AsientoContableRepository asientoRepository;
    @Autowired private DetalleAsientoRepository detalleRepository;
    @Autowired private CuentaContableRepository cuentaRepository;
    @Autowired private ParametroContableRepository parametroRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbc;

    @MockitoBean private D105CalculoService calculo;
    @MockitoBean private ParametroRtsService parametros;
    @MockitoBean private PoliticaRegimenReporte politica;
    @MockitoBean private UsuarioActividadService actividad;

    private TransactionTemplate tx;
    private final CyclicBarrier barrera = new CyclicBarrier(2);

    @BeforeEach
    void setUp() throws Exception {
        tx = new TransactionTemplate(transactionManager);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() "
                + "AND table_name = 'declaracion_rts' AND column_name = 'original_activa_clave'", Integer.class) == 0) {
            // Lo que V71 agrega y Hibernate no mapea: la columna generada y su índice único
            jdbc.execute("ALTER TABLE declaracion_rts ADD COLUMN original_activa_clave INT GENERATED ALWAYS AS "
                    + "(IF(tipo = 'ORIGINAL' AND estado <> 'ANULADA', anio * 10 + trimestre, NULL)) STORED");
            jdbc.execute("ALTER TABLE declaracion_rts ADD CONSTRAINT uk_declaracion_rts_original_activa UNIQUE (original_activa_clave)");
        }
        tx.executeWithoutResult(s -> {
            clave(AsientoDeclaracionRtsService.CLAVE_IVA_POR_PAGAR, cuenta("2.1.02.003", TipoCuenta.PASIVO));
            clave(AsientoDeclaracionRtsService.CLAVE_RENTA_POR_PAGAR, cuenta("2.1.02.004", TipoCuenta.PASIVO));
            clave(AsientoDeclaracionRtsService.CLAVE_GASTO_CUOTA_IVA, cuenta("5.1.03.001", TipoCuenta.EGRESO));
            clave(AsientoDeclaracionRtsService.CLAVE_GASTO_RENTA, cuenta("5.4.01.001", TipoCuenta.EGRESO));
        });
        when(parametros.vigenteEn(any())).thenReturn(ParametroRts.builder().id(1L).vigenteDesde(DESDE)
                .factorRenta(new BigDecimal("0.010")).baseConIva(true).redondeo(RedondeoRts.COLONES).build());
        when(politica.intervalosSimplificado(any(), any())).thenReturn(
                new Intervalos(List.of(new PoliticaRegimenReporte.Tramo(DESDE, HASTA, null)), List.of()));
        when(calculo.calcular(DESDE, HASTA)).thenAnswer(inv -> {
            barrera.await(10, TimeUnit.SECONDS);
            return resultado();
        });
    }

    @AfterEach
    void limpiar() {
        tx.executeWithoutResult(s -> {
            jdbc.update("DELETE FROM declaracion_rts_linea");
            jdbc.update("DELETE FROM declaracion_rts_categoria");
            jdbc.update("DELETE FROM declaracion_rts");
            detalleRepository.deleteAllInBatch();
            asientoRepository.findAll().forEach(a -> a.setAsientoRevertido(null));
            asientoRepository.flush();
            asientoRepository.deleteAllInBatch();
            parametroRepository.deleteAllInBatch();
            cuentaRepository.deleteAllInBatch();
        });
    }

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

    private static D105Resultado resultado() {
        List<D105Resultado.ResumenCategoria> resumen = new ArrayList<>();
        for (CategoriaD105 c : CategoriaD105.ordenadas()) {
            resumen.add(new D105Resultado.ResumenCategoria(c, 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    new BigDecimal("0.020000"), new BigDecimal("0.00000000")));
        }
        D105Resultado.TramoAplicado tramo = new D105Resultado.TramoAplicado(1L, DESDE, null, new BigDecimal("0.010000"), true,
                List.of("5.3.01"), java.util.Map.of());
        return new D105Resultado(DESDE, HASTA, tramo, List.of(new PoliticaRegimenReporte.Tramo(DESDE, HASTA, null)), List.of(), 0,
                false, D105Resultado.Estado.COMPLETO, List.of(), resumen, new BigDecimal("1000.00"), new BigDecimal("100"),
                new BigDecimal("50"), new BigDecimal("150"), new BigDecimal("150"), List.of(), 0);
    }

    @Test
    @DisplayName("dos hilos calculan el mismo trimestre: exactamente uno gana, el otro recibe el conflicto, y queda una sola original y un solo asiento")
    void dosHilosUnaSolaOriginal() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<String> accion = () -> {
                try {
                    servicio.calcular(2027, 1, null);
                    return "OK";
                } catch (DeclaracionRtsConflictoException e) {
                    return "CONFLICTO";
                }
            };
            Future<String> a = pool.submit(accion);
            Future<String> b = pool.submit(accion);
            List<String> resultados = List.of(a.get(60, TimeUnit.SECONDS), b.get(60, TimeUnit.SECONDS));

            assertThat(resultados).containsExactlyInAnyOrder("OK", "CONFLICTO");
        } finally {
            pool.shutdownNow();
        }
        assertThat(repository.count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT original_activa_clave FROM declaracion_rts", Integer.class)).isEqualTo(20271);
        assertThat(asientoRepository.count()).as("el hilo perdedor no deja asiento").isEqualTo(1);
    }
}
