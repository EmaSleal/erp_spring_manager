package api.astro.whats_orders_manager.modules.facturacion;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import api.astro.whats_orders_manager.modules.cliente.model.Cliente;
import api.astro.whats_orders_manager.modules.cliente.repository.ClienteRepository;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.electronica.service.ConfiguracionHaciendaService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.service.HaciendaApiService;
import api.astro.whats_orders_manager.modules.facturacion.model.ConfiguracionFacturacion;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.repository.ConfiguracionFacturacionRepository;
import api.astro.whats_orders_manager.modules.facturacion.service.ConfiguracionFacturacionService;
import api.astro.whats_orders_manager.modules.facturacion.service.FacturaService;
import api.astro.whats_orders_manager.modules.regimen.enums.Regimen;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenTributarioService;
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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-077 (ADR-092, ADR-093, criterios 4, 5 y 7) sobre MySQL 8 real (Testcontainers):
 * varios hilos creando facturas simultáneamente mediante {@link FacturaService#save(Factura)} obtienen números
 * distintos y consecutivos sin duplicados ni huecos de carrera, tanto en régimen GENERAL como SIMPLIFICADO;
 * la pantalla de configuración refleja de inmediato el próximo consecutivo real (sin caché obsoleto); y una
 * transacción revertida no consume número.
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create",
        "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect"
})
@Testcontainers
@DisplayName("T-077 — numeración concurrente de facturas con secuencias_documento (MySQL)")
class NumeracionFacturaConcurrenteIT {

    @Container
    @SuppressWarnings("resource")
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedor("t077fac", "t077-it-mysql-facturas");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    private static final int HILOS = 6;
    private static final long RETENCION_MS = 200;

    @MockitoBean private HaciendaApiService haciendaApi;
    @MockitoBean private ConfiguracionHaciendaService configuracionHaciendaService;
    @MockitoBean private PermisoService permisoService;

    @Autowired private FacturaService facturaService;
    @Autowired private ConfiguracionFacturacionService configuracionFacturacionService;
    @Autowired private ConfiguracionFacturacionRepository configuracionFacturacionRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private RegimenTributarioService regimenTributarioService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;
    private Cliente cliente;

    @BeforeEach
    void setUp() {
        tx = new TransactionTemplate(transactionManager);
        jdbc.update("DELETE FROM factura");
        jdbc.update("DELETE FROM secuencias_documento WHERE tipo = 'FAC' AND anio = 0");
        jdbc.update("DELETE FROM configuracion_facturacion");
        jdbc.update("DELETE FROM regimen_tributario");

        ConfiguracionFacturacion cfg = new ConfiguracionFacturacion();
        cfg.setSerieFactura("FA");
        cfg.setNumeroInicial(1);
        cfg.setNumeroActual(41);
        cfg.setFormatoNumero("{serie}-{numero}");
        cfg.setMoneda("CRC");
        cfg.setSimboloMoneda("₡");
        cfg.setDecimales(2);
        cfg.setPdfRtsTitulo("Factura — Régimen de Tributación Simplificada");
        cfg.setActivo(true);
        configuracionFacturacionRepository.saveAndFlush(cfg);

        jdbc.update("INSERT INTO secuencias_documento (tipo, anio, ultimo) VALUES ('FAC', 0, 40)");

        cliente = clienteRepository.findAll().stream().findFirst().orElseGet(() -> {
            Cliente c = new Cliente();
            c.setNombre("Cliente Concurrente T-077");
            return clienteRepository.saveAndFlush(c);
        });
    }

    @Test
    @DisplayName("criterio 5 y 7: facturas concurrentes en GENERAL y luego en SIMPLIFICADO → consecutivos únicos sin huecos")
    void facturasConcurrentesEnAmbosRegimenes() throws Exception {
        fijarRegimen(Regimen.GENERAL);

        List<Factura> rondaGeneral = enParaleloCrearFacturas();
        assertThat(rondaGeneral).extracting(Factura::getNumeroFactura)
                .containsExactlyInAnyOrderElementsOf(esperados(41, 40 + HILOS));
        assertThat(rondaGeneral).extracting(Factura::getRegimenEmisor).containsOnly(Regimen.GENERAL);
        // Criterio 4: sin caché obsoleto, la configuración muestra de inmediato el próximo real
        assertThat(configuracionFacturacionService.getOrCreateConfiguracion().getNumeroActual())
                .isEqualTo(41 + HILOS);
        assertThat(configuracionFacturacionService.obtenerPreviewNumeroFactura())
                .isEqualTo(String.format("FA-%05d", 41 + HILOS));

        fijarRegimen(Regimen.SIMPLIFICADO);

        List<Factura> rondaRts = enParaleloCrearFacturas();
        assertThat(rondaRts).extracting(Factura::getNumeroFactura)
                .containsExactlyInAnyOrderElementsOf(esperados(41 + HILOS, 40 + 2 * HILOS));
        assertThat(rondaRts).extracting(Factura::getRegimenEmisor).containsOnly(Regimen.SIMPLIFICADO);

        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT numero_factura) FROM factura", Integer.class))
                .isEqualTo(2 * HILOS);
        assertThat(jdbc.queryForObject(
                "SELECT ultimo FROM secuencias_documento WHERE tipo = 'FAC' AND anio = 0", Integer.class))
                .isEqualTo(40 + 2 * HILOS);
    }

    @Test
    @DisplayName("criterio 5: si la transacción de FacturaService.save se revierte, el número no se consume")
    void rollbackNoConsumeNumero() {
        fijarRegimen(Regimen.GENERAL);

        String primera = tx.execute(s -> facturaService.save(nuevaFactura()).getNumeroFactura());
        String revertida = tx.execute(s -> {
            String n = facturaService.save(nuevaFactura()).getNumeroFactura();
            s.setRollbackOnly();
            return n;
        });
        String siguiente = tx.execute(s -> facturaService.save(nuevaFactura()).getNumeroFactura());

        assertThat(primera).isEqualTo("FA-00041");
        assertThat(revertida).isEqualTo("FA-00042");
        assertThat(siguiente).isEqualTo("FA-00042");
        assertThat(jdbc.queryForObject(
                "SELECT ultimo FROM secuencias_documento WHERE tipo = 'FAC' AND anio = 0", Integer.class))
                .isEqualTo(42);
    }

    private List<Factura> enParaleloCrearFacturas() throws Exception {
        CyclicBarrier salida = new CyclicBarrier(HILOS);
        ExecutorService pool = Executors.newFixedThreadPool(HILOS);
        try {
            List<Callable<Factura>> tareas = new ArrayList<>();
            for (int i = 0; i < HILOS; i++) {
                tareas.add(() -> {
                    salida.await(10, TimeUnit.SECONDS);
                    return tx.execute(s -> {
                        Factura guardada = facturaService.save(nuevaFactura());
                        dormir();
                        return guardada;
                    });
                });
            }
            List<Factura> resultados = new ArrayList<>();
            for (Future<Factura> f : pool.invokeAll(tareas, 60, TimeUnit.SECONDS)) {
                resultados.add(f.get());
            }
            return resultados;
        } finally {
            pool.shutdownNow();
        }
    }

    private void fijarRegimen(Regimen regimen) {
        jdbc.update("DELETE FROM regimen_tributario");
        jdbc.update("INSERT INTO regimen_tributario (regimen, vigente_desde, nota, fecha_registro) "
                + "VALUES (?, '2000-01-01', 'Prueba concurrencia T-077', NOW())", regimen.name());
        regimenTributarioService.invalidarCache();
    }

    private Factura nuevaFactura() {
        Factura f = new Factura();
        f.setCliente(cliente);
        f.setSubtotal(BigDecimal.ZERO);
        f.setIgv(BigDecimal.ZERO);
        f.setTotal(BigDecimal.ZERO);
        f.setMonedaFE(MonedaFE.CRC);
        f.setTipoCambio(BigDecimal.ONE);
        return f;
    }

    private static void dormir() {
        try {
            Thread.sleep(RETENCION_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static List<String> esperados(int desde, int hasta) {
        return IntStream.rangeClosed(desde, hasta).mapToObj(i -> String.format("FA-%05d", i)).toList();
    }
}
