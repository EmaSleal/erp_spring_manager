package api.astro.whats_orders_manager.shared.secuencia;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.service.ConfiguracionHaciendaService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.service.HaciendaApiService;
import api.astro.whats_orders_manager.modules.facturacion.service.NumeroPagoGeneratorService;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-066 (ADR-081, criterios 9 y 10) sobre MySQL real (Testcontainers, esquema de Hibernate): varias transacciones
 * concurrentes que piden número del mismo tipo y año obtienen números distintos y consecutivos, sin errores de
 * unicidad, también cuando la fila de la secuencia todavía no existe; y una transacción revertida no consume número.
 *
 * <p>Cada transacción retiene su número un rato antes del commit, de modo que las demás tienen que esperar el bloqueo
 * de la fila: con el máximo + 1 anterior, todas leían el mismo máximo y chocaban con el índice único.
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create",
        "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect"
})
@Testcontainers
@DisplayName("T-066 — numeración concurrente con secuencias_documento (MySQL)")
class NumeracionConcurrenteIT {

    @Container
    @SuppressWarnings("resource")
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedor("t066", "t066-it-mysql-numeracion");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    private static final int HILOS = 6;
    private static final long RETENCION_MS = 250;

    @MockitoBean private HaciendaApiService haciendaApi;
    @MockitoBean private ConfiguracionHaciendaService configuracionHaciendaService;
    @MockitoBean private PermisoService permisoService;

    @Autowired private AsientoContableService asientoService;
    @Autowired private NumeroPagoGeneratorService numeroPagoGenerator;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;

    @BeforeEach
    void setUp() {
        tx = new TransactionTemplate(transactionManager);
    }

    @Test
    @DisplayName("criterio 9: asientos del mismo año en transacciones concurrentes → números distintos y consecutivos")
    void asientosConcurrentes() throws Exception {
        // 2031: año sin fila de secuencia; la primera ronda compite por crearla, la segunda por la fila ya existente
        LocalDate fecha = LocalDate.of(2031, 3, 15);
        List<String> primera = enParalelo(() -> asientoService.crear(borrador(fecha)).getNumero());
        List<String> segunda = enParalelo(() -> asientoService.crear(borrador(fecha)).getNumero());

        assertThat(primera).containsExactlyInAnyOrderElementsOf(esperados("ASI-2031-%04d", 1, HILOS));
        assertThat(segunda).containsExactlyInAnyOrderElementsOf(esperados("ASI-2031-%04d", HILOS + 1, 2 * HILOS));
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT numero) FROM asientos_contables WHERE numero LIKE 'ASI-2031-%'",
            Integer.class)).isEqualTo(2 * HILOS);
        assertThat(ultimo("ASI", 2031)).isEqualTo(2 * HILOS);
    }

    @Test
    @DisplayName("criterio 9: pagos de clientes del mismo día en transacciones concurrentes → consecutivos distintos")
    void pagosDeClientesConcurrentes() throws Exception {
        LocalDate dia = LocalDate.of(2031, 1, 19);

        List<String> numeros = enParalelo(() -> numeroPagoGenerator.generarNumeroPago(dia));

        assertThat(numeros).containsExactlyInAnyOrderElementsOf(esperados("PAG-20310119-%04d", 1, HILOS));
        assertThat(ultimo("PAG-20310119", 2031)).isEqualTo(HILOS);
    }

    @Test
    @DisplayName("criterio 10: una transacción revertida después de pedir el número no consume la secuencia (MySQL)")
    void rollbackNoConsume() {
        LocalDate fecha = LocalDate.of(2032, 6, 1);
        String primero = tx.execute(s -> asientoService.crear(borrador(fecha)).getNumero());
        String revertido = tx.execute(s -> {
            String n = asientoService.crear(borrador(fecha)).getNumero();
            s.setRollbackOnly();
            return n;
        });
        String siguiente = tx.execute(s -> asientoService.crear(borrador(fecha)).getNumero());

        assertThat(primero).isEqualTo("ASI-2032-0001");
        assertThat(revertido).isEqualTo("ASI-2032-0002");
        assertThat(siguiente).isEqualTo("ASI-2032-0002");
        assertThat(ultimo("ASI", 2032)).isEqualTo(2);
    }

    /** Ejecuta la operación en {@link #HILOS} transacciones a la vez; cada una retiene su bloqueo antes del commit. */
    private List<String> enParalelo(Supplier<String> operacion) throws Exception {
        CyclicBarrier salida = new CyclicBarrier(HILOS);
        ExecutorService pool = Executors.newFixedThreadPool(HILOS);
        try {
            List<Callable<String>> tareas = new ArrayList<>();
            for (int i = 0; i < HILOS; i++) {
                tareas.add(() -> {
                    salida.await(10, TimeUnit.SECONDS);
                    return tx.execute(s -> {
                        String numero = operacion.get();
                        dormir();
                        return numero;
                    });
                });
            }
            List<String> numeros = new ArrayList<>();
            for (Future<String> f : pool.invokeAll(tareas, 60, TimeUnit.SECONDS)) {
                numeros.add(f.get()); // una excepción (unicidad, interbloqueo) haría fallar la prueba aquí
            }
            return numeros;
        } finally {
            pool.shutdownNow();
        }
    }

    private static void dormir() {
        try {
            Thread.sleep(RETENCION_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static List<String> esperados(String formato, int desde, int hasta) {
        return IntStream.rangeClosed(desde, hasta).mapToObj(i -> String.format(formato, i)).toList();
    }

    private static AsientoContable borrador(LocalDate fecha) {
        AsientoContable a = new AsientoContable();
        a.setFecha(fecha);
        a.setConcepto("Ajuste concurrente T-066");
        a.setTipo(TipoAsiento.AJUSTE);
        return a;
    }

    private int ultimo(String tipo, int anio) {
        return jdbc.queryForObject("SELECT ultimo FROM secuencias_documento WHERE tipo = ? AND anio = ?",
            Integer.class, tipo, anio);
    }
}
