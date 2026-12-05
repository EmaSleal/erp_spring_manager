package api.astro.whats_orders_manager.modules.integraciones.gastos;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import api.astro.whats_orders_manager.modules.configuracion.dto.HaciendaConsultaDTO;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.d105.service.BorradoresCompraConsulta;
import api.astro.whats_orders_manager.modules.facturacion.electronica.service.ConfiguracionHaciendaService;
import api.astro.whats_orders_manager.modules.integraciones.gastos.service.TokenIntegracionService;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenTributarioService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * T-071 de punta a punta sobre MySQL (Testcontainers, esquema de Hibernate): el endpoint de gastos_entradas con el token real.
 * Ejemplos compartidos del contrato (criterio 15), REGISTRADA por CompraContadoService con la foto (8), BORRADOR sin asiento
 * ni CxP (9), idempotencia secuencial y concurrente con dos hilos (10), 409 por clave y por proveedor + consecutivo (11), /fe/ae
 * caído → PROVEEDOR_NO_ENCONTRADO (12), período cerrado, 413/415 (5), confirmación y descarte de borradores (13) y el conteo
 * del aviso del D-105 (14).
 *
 * Régimen de la base de pruebas: SIMPLIFICADO desde 2000-01-01 (el tratamiento lo fija la política: NO_ACREDITABLE).
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create",
        "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect"
})
@AutoConfigureMockMvc
@Testcontainers
@DisplayName("T-071 — endpoint de compras de gastos_entradas y borradores (MySQL)")
class CompraGastosIT {

    @Container
    @SuppressWarnings("resource")
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedorConRutinas("t071g", "t071-it-mysql-compras-gastos");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    private static final String URL = "/api/integraciones/gastos/compras";
    private static final String ADMIN = "admin.bootstrap@example.invalid";
    private static final String CEDULA_CAIDA = "3109999999";
    private static final Path EJEMPLOS = Path.of("docs/diseno/contrato-gastos-entradas");
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0, 1};

    @MockitoBean private api.astro.whats_orders_manager.modules.configuracion.service.HaciendaApiService feAe;
    @MockitoBean private api.astro.whats_orders_manager.modules.facturacion.electronica.service.HaciendaApiService haciendaFe;
    @MockitoBean private ConfiguracionHaciendaService configuracionHaciendaService;

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper mapper;
    @Autowired private TokenIntegracionService tokenService;
    @Autowired private RegimenTributarioService regimenServicio;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private CuentaContableRepository cuentaRepository;
    @Autowired private ParametroContableRepository parametroRepository;
    @Autowired private BorradoresCompraConsulta borradoresConsulta;
    @Value("${app.uploads.directorio}") private String uploads;

    private String token;
    private Long comprasId;

    @BeforeEach
    void setUp() {
        when(feAe.consultarContribuyente(anyString())).thenAnswer(inv -> {
            String cedula = inv.getArgument(0);
            if (CEDULA_CAIDA.equals(cedula)) {
                throw new IllegalStateException("Hacienda no responde");
            }
            return HaciendaConsultaDTO.builder().exitosa(true).resultado(HaciendaConsultaDTO.ResultadoConsulta.EXITOSA)
                .nombre("Proveedor " + cedula).build();
        });
        jdbc.update("DELETE FROM periodos_contables");
        jdbc.update("DELETE FROM regimen_tributario");
        jdbc.update("INSERT INTO regimen_tributario (regimen, vigente_desde, nota, fecha_registro) VALUES "
                + "('SIMPLIFICADO', '2000-01-01', 'T-071 IT', NOW())");
        regimenServicio.invalidarCache();
        new TransactionTemplate(transactionManager).executeWithoutResult(s -> {
            if (parametroRepository.findByClave("CPP_CUENTA_POR_PAGAR").isEmpty()) {
                param("CPP_CUENTA_COMPRAS", cuenta("5.3.01.001", "Compras de mercadería", TipoCuenta.EGRESO));
                param("CPP_CUENTA_POR_PAGAR", cuenta("2.1.01.001", "Proveedores", TipoCuenta.PASIVO));
                param("CPP_IVA_CREDITO_FISCAL", cuenta("1.1.04.001", "IVA crédito", TipoCuenta.ACTIVO));
                param("CPP_BANCO_EFECTIVO", cuenta("1.1.01.001", "Caja General", TipoCuenta.ACTIVO));
            }
            comprasId = cuentaRepository.findByCodigo("5.3.01.001").orElseThrow().getIdCuenta();
        });
        if (token == null) {
            token = tokenService.generar("IT " + System.nanoTime(), null).token();
        }
    }

    // ── Contrato compartido (criterio 15) e idempotencia (10) ────────────────

    @Test
    @DisplayName("los 6 ejemplos del contrato dan su respuesta esperada; cada reintento devuelve 200 con el mismo cuerpo")
    void ejemplosDelContrato() throws Exception {
        for (String ejemplo : List.of("registrada", "borrador-sin-identificacion", "borrador-linea-sin-tarifa", "clave-no-coincide",
                "borrador-regla-erp", "invalido")) {
            String datos = Files.readString(EJEMPLOS.resolve(ejemplo + ".json"));
            JsonNode esperado = mapper.readTree(Files.readString(EJEMPLOS.resolve(ejemplo + ".respuesta.json")));
            MvcResult r = enviar(datos, null);
            assertThat(r.getResponse().getStatus()).as(ejemplo).isEqualTo(esperado.get("status").asInt());
            JsonNode cuerpo = mapper.readTree(r.getResponse().getContentAsString());
            assertCoincide(ejemplo, esperado.get("cuerpo"), cuerpo);
            if (r.getResponse().getStatus() == 201) {
                MvcResult otra = enviar(datos, null);
                assertThat(otra.getResponse().getStatus()).as(ejemplo + " reintento").isEqualTo(200);
                assertThat(mapper.readTree(otra.getResponse().getContentAsString())).as(ejemplo + " reintento").isEqualTo(cuerpo);
            }
        }
    }

    // ── REGISTRADA (criterio 8) ──────────────────────────────────────────────

    @Test
    @DisplayName("REGISTRADA: CxP PAGADA con pago EFECTIVO desde caja, 5.3.01.001 en cada línea, NO_ACREDITABLE, foto adjunta a la CxP")
    void registrada() throws Exception {
        ObjectNode d = variante("registrada.json", "IT-REG-1", "3101111111", "00100001010000000201");
        MvcResult r = enviar(d.toString(), foto("factura.jpg"));
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        JsonNode c = mapper.readTree(r.getResponse().getContentAsString());
        assertThat(c.get("estado").asText()).isEqualTo("REGISTRADA");
        long id = c.get("id").asLong();
        var cxp = jdbc.queryForMap("SELECT numero, estado, adjunto_ruta, adjunto_tipo, clave_comprobante, numero_comprobante_proveedor "
            + "FROM cuentas_por_pagar WHERE id = ?", id);
        assertThat(cxp.get("numero")).isEqualTo(c.get("cuenta_por_pagar").asText());
        assertThat(cxp.get("estado")).isEqualTo("PAGADA");
        assertThat(cxp.get("numero_comprobante_proveedor")).isEqualTo("00100001010000000201");
        assertThat((String) cxp.get("adjunto_ruta")).startsWith("cxp/" + id + "/").endsWith(".jpg");
        assertThat(cxp.get("adjunto_tipo")).isEqualTo("image/jpeg");
        assertThat(Files.readAllBytes(Path.of(uploads).resolve((String) cxp.get("adjunto_ruta")))).isEqualTo(JPEG);
        assertThat(jdbc.queryForList("SELECT DISTINCT cuenta_contable_id FROM cuenta_pagar_linea WHERE cuenta_por_pagar_id = ?",
            Long.class, id)).containsExactly(comprasId);
        assertThat(jdbc.queryForList("SELECT DISTINCT tratamiento FROM cuenta_pagar_linea WHERE cuenta_por_pagar_id = ?",
            String.class, id)).containsExactly("NO_ACREDITABLE");
        var pago = jdbc.queryForMap("SELECT metodo_pago, cuenta_bancaria_id FROM pagos_proveedor WHERE cuenta_por_pagar_id = ?", id);
        assertThat(pago.get("metodo_pago")).isEqualTo("EFECTIVO");
        assertThat(pago.get("cuenta_bancaria_id")).isNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM proveedores WHERE cedula = '3101111111'", Integer.class))
            .as("proveedor creado con /fe/ae").isEqualTo(1);
    }

    // ── BORRADOR (criterio 9) ────────────────────────────────────────────────

    @Test
    @DisplayName("BORRADOR: guarda datos, líneas, JSON y foto; no crea CxP, asiento ni pago")
    void borradorSinEfectos() throws Exception {
        long cxp = contar("cuentas_por_pagar");
        long asientos = contar("asientos_contables");
        ObjectNode d = variante("borrador-linea-sin-tarifa.json", "IT-BOR-1", "3101222222", "00100001010000000301");
        MvcResult r = enviar(d.toString(), foto("f.jpg"));
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        JsonNode c = mapper.readTree(r.getResponse().getContentAsString());
        assertThat(c.get("estado").asText()).isEqualTo("BORRADOR");
        assertThat(c.get("motivos").toString()).isEqualTo("[\"LINEA_SIN_TARIFA\"]");
        long id = c.get("id").asLong();
        var b = jdbc.queryForMap("SELECT estado, motivos, adjunto_ruta, datos_json, proveedor_id, fecha_comprobante FROM borrador_compra WHERE id = ?", id);
        assertThat(b.get("estado")).isEqualTo("PENDIENTE");
        assertThat(b.get("motivos")).isEqualTo("LINEA_SIN_TARIFA");
        assertThat((String) b.get("adjunto_ruta")).startsWith("borradores-compra/" + id + "/");
        assertThat((String) b.get("datos_json")).contains("IT-BOR-1");
        assertThat(b.get("proveedor_id")).isNotNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM borrador_compra_linea WHERE borrador_compra_id = ?", Integer.class, id)).isEqualTo(2);
        assertThat(contar("cuentas_por_pagar")).isEqualTo(cxp);
        assertThat(contar("asientos_contables")).isEqualTo(asientos);
    }

    @Test
    @DisplayName("una regla del ERP (fecha futura) → BORRADOR [REGLA_ERP]; el texto queda en observacion y no viaja al bot")
    void reglaDelErpFechaFutura() throws Exception {
        ObjectNode d = variante("registrada.json", "IT-FUT-1", "3101333333", "00100001010000000401");
        LocalDate futura = LocalDate.now().plusDays(10);
        ((ObjectNode) d.get("comprobante")).put("fecha", futura.toString()).putNull("clave");
        assertReglaErp(d, "La fecha de emisión del comprobante no puede ser futura");
    }

    @Test
    @DisplayName("una regla del ERP (tratamiento de IVA no fijado en régimen general) → BORRADOR [REGLA_ERP] sin el mensaje")
    void reglaDelErpTratamientoNoFijado() throws Exception {
        jdbc.update("INSERT INTO regimen_tributario (regimen, vigente_desde, nota, fecha_registro) VALUES "
                + "('GENERAL', '2026-01-01', 'T-071 IT general', NOW())");
        regimenServicio.invalidarCache();
        ObjectNode d = variante("registrada.json", "IT-TRAT-1", "3101343434", "00100001010000000402");
        assertReglaErp(d, "Cada línea debe indicar su tratamiento de IVA");
    }

    /** BORRADOR con [REGLA_ERP]; el cuerpo (y su reintento) solo trae estado, id y motivos; la observación queda en la base. */
    private void assertReglaErp(ObjectNode d, String observacion) throws Exception {
        long cxp = contar("cuentas_por_pagar");
        MvcResult r = enviar(d.toString(), null);
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        String texto = r.getResponse().getContentAsString();
        JsonNode c = mapper.readTree(texto);
        List<String> campos = new ArrayList<>();
        c.fieldNames().forEachRemaining(campos::add);
        assertThat(campos).containsExactly("estado", "id", "motivos");
        assertThat(c.get("estado").asText()).isEqualTo("BORRADOR");
        assertThat(c.get("motivos").toString()).isEqualTo("[\"REGLA_ERP\"]");
        assertThat(texto).doesNotContain(observacion).doesNotContain("observacion");
        assertThat(jdbc.queryForObject("SELECT observacion FROM borrador_compra WHERE id = ?", String.class, c.get("id").asLong()))
            .isEqualTo(observacion);
        assertThat(contar("cuentas_por_pagar")).isEqualTo(cxp);
        MvcResult otra = enviar(d.toString(), null);
        assertThat(otra.getResponse().getStatus()).isEqualTo(200);
        assertThat(otra.getResponse().getContentAsString()).isEqualTo(texto);
    }

    @Test
    @DisplayName("período cerrado para la fecha → BORRADOR [PERIODO_CERRADO]")
    void periodoCerrado() throws Exception {
        jdbc.update("INSERT INTO periodos_contables (anio, mes, estado) VALUES (2026, 10, 'CERRADO')");
        ObjectNode d = variante("registrada.json", "IT-PER-1", "3101444444", "00100001010000000501");
        ((ObjectNode) d.get("comprobante")).put("fecha", "2026-10-15").putNull("clave");
        MvcResult r = enviar(d.toString(), null);
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        assertThat(mapper.readTree(r.getResponse().getContentAsString()).get("motivos").toString()).isEqualTo("[\"PERIODO_CERRADO\"]");
    }

    // ── /fe/ae caído (criterio 12) ───────────────────────────────────────────

    @Test
    @DisplayName("/fe/ae falla con un proveedor nuevo → BORRADOR [PROVEEDOR_NO_ENCONTRADO], nunca 5xx")
    void feAeCaido() throws Exception {
        ObjectNode d = variante("registrada.json", "IT-FEAE-1", CEDULA_CAIDA, "00100001010000000601");
        MvcResult r = enviar(d.toString(), null);
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        JsonNode c = mapper.readTree(r.getResponse().getContentAsString());
        assertThat(c.get("estado").asText()).isEqualTo("BORRADOR");
        assertThat(c.get("motivos").toString()).isEqualTo("[\"PROVEEDOR_NO_ENCONTRADO\"]");
    }

    // ── 409 (criterio 11) ────────────────────────────────────────────────────

    @Test
    @DisplayName("misma clave, o mismo proveedor + consecutivo, con otro origen → 409 con la CxP existente")
    void duplicado() throws Exception {
        ObjectNode d = variante("registrada.json", "IT-DUP-1", "3101555555", "00100001010000000701");
        JsonNode primera = mapper.readTree(enviar(d.toString(), null).getResponse().getContentAsString());
        String numero = primera.get("cuenta_por_pagar").asText();

        d.put("origen_id", "IT-DUP-2");
        MvcResult porClave = enviar(d.toString(), null);
        assertThat(porClave.getResponse().getStatus()).isEqualTo(409);
        assertThat(mapper.readTree(porClave.getResponse().getContentAsString()).get("cuenta_por_pagar").asText()).isEqualTo(numero);

        d.put("origen_id", "IT-DUP-3");
        ((ObjectNode) d.get("comprobante")).putNull("clave");
        MvcResult porConsecutivo = enviar(d.toString(), null);
        assertThat(porConsecutivo.getResponse().getStatus()).isEqualTo(409);
        assertThat(mapper.readTree(porConsecutivo.getResponse().getContentAsString()).get("cuenta_por_pagar").asText()).isEqualTo(numero);
    }

    // ── Concurrencia (criterio 10) ───────────────────────────────────────────

    @Test
    @DisplayName("dos hilos con el mismo origen_id: una sola CxP; un 201 y un 200 con el mismo cuerpo")
    void concurrenteRegistrada() throws Exception {
        ObjectNode d = variante("registrada.json", "IT-CONC-1", "3101666666", "00100001010000000801");
        List<MvcResult> r = dosALaVez(d.toString());
        assertThat(r).extracting(x -> x.getResponse().getStatus()).containsExactlyInAnyOrder(201, 200);
        assertThat(mapper.readTree(r.get(0).getResponse().getContentAsString()))
            .isEqualTo(mapper.readTree(r.get(1).getResponse().getContentAsString()));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cuentas_por_pagar WHERE numero_comprobante_proveedor = '00100001010000000801'",
            Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM compra_origen_externo WHERE origen_externo_id = 'IT-CONC-1'", Integer.class))
            .isEqualTo(1);
    }

    @Test
    @DisplayName("dos hilos con el mismo origen_id de un borrador: un solo borrador")
    void concurrenteBorrador() throws Exception {
        ObjectNode d = variante("borrador-sin-identificacion.json", "IT-CONC-2", null, "00100001010000000802");
        List<MvcResult> r = dosALaVez(d.toString());
        assertThat(r).extracting(x -> x.getResponse().getStatus()).containsExactlyInAnyOrder(201, 200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM borrador_compra WHERE origen_externo_id = 'IT-CONC-2'", Integer.class))
            .isEqualTo(1);
    }

    @Test
    @DisplayName("P-159: 50 repeticiones consecutivas de 2 hilos con proveedor nuevo → siempre 201 + 200 iguales, 1 CxP y 0 borradores")
    void concurrenteRegistradaCincuentaVeces() throws Exception {
        for (int i = 0; i < 50; i++) {
            String origen = "IT-CONC50-" + i;
            String cedula = String.format("3105%06d", i);
            String consecutivo = String.format("0010000101000050%04d", i);
            ObjectNode d = variante("registrada.json", origen, cedula, consecutivo);
            List<MvcResult> r = aLaVez(2, d.toString());
            assertConcurrenciaRegistrada("iteracion " + i, r, 2, origen, consecutivo);
        }
    }

    @Test
    @DisplayName("P-159: 8 hilos con proveedor nuevo y existente → 1×201 + 7×200 idénticos, 1 CxP y 0 borradores")
    void concurrenteRegistradaOchoHilos() throws Exception {
        for (int i = 0; i < 5; i++) {
            String origen = "IT-CONC8-NEW-" + i;
            String cedula = String.format("3106%06d", i);
            String consecutivo = String.format("0010000101000060%04d", i);
            ObjectNode d = variante("registrada.json", origen, cedula, consecutivo);
            assertConcurrenciaRegistrada("8 hilos nuevo " + i, aLaVez(8, d.toString()), 8, origen, consecutivo);
        }
        String cedulaExistente = "3106000000";
        for (int i = 0; i < 5; i++) {
            String origen = "IT-CONC8-EX-" + i;
            String consecutivo = String.format("0010000101000061%04d", i);
            ObjectNode d = variante("registrada.json", origen, cedulaExistente, consecutivo);
            assertConcurrenciaRegistrada("8 hilos existente " + i, aLaVez(8, d.toString()), 8, origen, consecutivo);
        }
    }

    @Test
    @DisplayName("P-159: 8 hilos en BORRADOR (sin identificación y REGLA_ERP) → 1×201 + 7×200 idénticos y 1 solo borrador")
    void concurrenteBorradorOchoHilos() throws Exception {
        for (int i = 0; i < 3; i++) {
            String origen = "IT-CONC8-BOR-" + i;
            String consecutivo = String.format("0010000101000070%04d", i);
            ObjectNode d = variante("borrador-sin-identificacion.json", origen, null, consecutivo);
            assertConcurrenciaBorrador("8 hilos borrador " + i, aLaVez(8, d.toString()), 8, origen, consecutivo);
        }
        LocalDate futura = LocalDate.now().plusDays(10);
        for (int i = 0; i < 3; i++) {
            String origen = "IT-CONC8-ERP-" + i;
            String cedula = String.format("3107%06d", i);
            String consecutivo = String.format("0010000101000071%04d", i);
            ObjectNode d = variante("registrada.json", origen, cedula, consecutivo);
            ((ObjectNode) d.get("comprobante")).put("fecha", futura.toString()).putNull("clave");
            assertConcurrenciaBorrador("8 hilos regla_erp " + i, aLaVez(8, d.toString()), 8, origen, consecutivo);
        }
    }

    @Test
    @DisplayName("P-159: dos hilos con distinto origen_id y mismo comprobante → exactamente un 201 y un 409 con esa CxP")
    void duplicadoConcurrenteOtroOrigen() throws Exception {
        String cedula = "3108000001";
        String consecutivo = "00100001010000800001";
        ObjectNode d1 = variante("registrada.json", "IT-CONC-DUP-A", cedula, consecutivo);
        ObjectNode d2 = variante("registrada.json", "IT-CONC-DUP-B", cedula, consecutivo);
        List<MvcResult> r = aLaVezDistintos(List.of(d1.toString(), d2.toString()));
        assertThat(r).extracting(x -> x.getResponse().getStatus()).containsExactlyInAnyOrder(201, 409);
        MvcResult creada = r.stream().filter(x -> x.getResponse().getStatus() == 201).findFirst().orElseThrow();
        MvcResult conflicto = r.stream().filter(x -> x.getResponse().getStatus() == 409).findFirst().orElseThrow();
        String numero = mapper.readTree(creada.getResponse().getContentAsString()).get("cuenta_por_pagar").asText();
        assertThat(mapper.readTree(conflicto.getResponse().getContentAsString()).get("cuenta_por_pagar").asText()).isEqualTo(numero);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cuentas_por_pagar WHERE numero_comprobante_proveedor = ?",
            Integer.class, consecutivo)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
            "SELECT COUNT(*) FROM compra_origen_externo WHERE origen_externo_id IN ('IT-CONC-DUP-A', 'IT-CONC-DUP-B')",
            Integer.class)).isEqualTo(1);
    }

    // ── Archivo (criterio 5) ─────────────────────────────────────────────────

    @Test
    @DisplayName("archivo PDF → 415; más de 10 MB → 413; nada se crea")
    void archivo() throws Exception {
        ObjectNode d = variante("registrada.json", "IT-ARCH-1", "3101777777", "00100001010000000901");
        MvcResult pdf = enviar(d.toString(), new MockMultipartFile("archivo", "f.jpg", "image/jpeg",
            "%PDF-1.4".getBytes(StandardCharsets.ISO_8859_1)));
        assertThat(pdf.getResponse().getStatus()).isEqualTo(415);
        byte[] grande = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(JPEG, 0, grande, 0, JPEG.length);
        MvcResult mucho = enviar(d.toString(), new MockMultipartFile("archivo", "f.jpg", "image/jpeg", grande));
        assertThat(mucho.getResponse().getStatus()).isEqualTo(413);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM compra_origen_externo WHERE origen_externo_id = 'IT-ARCH-1'", Integer.class))
            .isZero();
    }

    // ── Borradores en el ERP (criterios 13 y 14) ─────────────────────────────

    @Test
    @DisplayName("confirmar un borrador crea la compra por CompraContadoService con la foto; después no se modifica (409)")
    void confirmarBorrador() throws Exception {
        ObjectNode d = variante("borrador-linea-sin-tarifa.json", "IT-CONF-1", "3101888888", "00100001010000001001");
        long id = mapper.readTree(enviar(d.toString(), foto("conf.png")).getResponse().getContentAsString()).get("id").asLong();
        JsonNode detalle = mapper.readTree(mockMvc.perform(get("/api/compras/borradores/" + id).with(user(ADMIN).roles("ADMIN")))
            .andReturn().getResponse().getContentAsString()).get("data");
        assertThat(detalle.get("tieneFoto").asBoolean()).isTrue();
        assertThat(mockMvc.perform(get("/api/compras/borradores/" + id + "/foto").with(user(ADMIN).roles("ADMIN")))
            .andReturn().getResponse().getContentType()).isEqualTo("image/jpeg");

        Map<String, Object> datos = Map.of(
            "proveedorId", detalle.get("proveedor").get("id").asLong(),
            "numeroComprobanteProveedor", "00100001010000001001",
            "fechaComprobante", "2026-11-20",
            "metodoPago", "EFECTIVO",
            "lineas", List.of(
                Map.of("cuentaContableId", comprasId, "codigoTarifa", "08", "base", "50000.00", "iva", "6500.00"),
                Map.of("cuentaContableId", comprasId, "codigoTarifa", "02", "base", "19103.15", "iva", "191.03")));
        MvcResult ok = confirmar(id, datos);
        assertThat(ok.getResponse().getStatus()).as(ok.getResponse().getContentAsString()).isEqualTo(200);
        var b = jdbc.queryForMap("SELECT estado, cuenta_por_pagar_id FROM borrador_compra WHERE id = ?", id);
        assertThat(b.get("estado")).isEqualTo("CONFIRMADO");
        Long cxpId = ((Number) b.get("cuenta_por_pagar_id")).longValue();
        String ruta = jdbc.queryForObject("SELECT adjunto_ruta FROM cuentas_por_pagar WHERE id = ?", String.class, cxpId);
        assertThat(ruta).startsWith("cxp/" + cxpId + "/");
        assertThat(Files.readAllBytes(Path.of(uploads).resolve(ruta))).isEqualTo(JPEG);
        assertThat(jdbc.queryForObject("SELECT estado FROM cuentas_por_pagar WHERE id = ?", String.class, cxpId)).isEqualTo("PAGADA");

        assertThat(confirmar(id, datos).getResponse().getStatus()).isEqualTo(409);
        assertThat(descartar(id, "ya no").getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("confirmar con datos inválidos responde como el formulario (400) y el borrador sigue PENDIENTE")
    void confirmarInvalido() throws Exception {
        ObjectNode d = variante("borrador-sin-identificacion.json", "IT-CONF-2", null, "00100001010000001002");
        long id = mapper.readTree(enviar(d.toString(), null).getResponse().getContentAsString()).get("id").asLong();
        MvcResult r = confirmar(id, Map.of("numeroComprobanteProveedor", "X", "fechaComprobante", "2026-11-20"));
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT estado FROM borrador_compra WHERE id = ?", String.class, id)).isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName("descartar exige motivo; descartado no se confirma; el conteo del D-105 y la página /contabilidad/d105 muestran los PENDIENTES")
    void descartarYConteoD105() throws Exception {
        jdbc.update("DELETE FROM parametro_rts");
        jdbc.update("INSERT INTO parametro_rts (vigente_desde, factor_renta, base_con_iva, redondeo, nota, fecha_registro) "
            + "VALUES ('2000-01-01', 0.000000, 0, 'COLONES', 'T-071 IT', NOW())");
        jdbc.update("INSERT INTO parametro_rts_categoria (parametro_rts_id, categoria, factor) "
            + "SELECT id, c.cat, 0.000000 FROM parametro_rts, (SELECT 'CAT_13' cat UNION SELECT 'CAT_2' UNION SELECT 'CAT_1' "
            + "UNION SELECT 'CAT_4' UNION SELECT 'EXENTAS' UNION SELECT 'PROVEEDOR_RTS') c");
        jdbc.update("INSERT INTO parametro_rts_cuenta (parametro_rts_id, codigo_raiz) SELECT id, '5.3.01' FROM parametro_rts");
        ObjectNode d = variante("borrador-sin-identificacion.json", "IT-DESC-1", null, "00100001010000001101");
        ((ObjectNode) d.get("comprobante")).put("fecha", "2026-09-10");
        long id = mapper.readTree(enviar(d.toString(), null).getResponse().getContentAsString()).get("id").asLong();
        ObjectNode sinFecha = variante("borrador-sin-identificacion.json", "IT-DESC-2", null, "00100001010000001102");
        ((ObjectNode) sinFecha.get("comprobante")).putNull("fecha");
        sinFecha.put("recibido_en", "2026-09-12T08:00:00-06:00");
        enviar(sinFecha.toString(), null);

        LocalDate desde = LocalDate.of(2026, 9, 1);
        LocalDate hasta = LocalDate.of(2026, 9, 30);
        long pendientes = jdbc.queryForObject("SELECT COUNT(*) FROM borrador_compra WHERE estado = 'PENDIENTE' "
            + "AND COALESCE(fecha_comprobante, fecha_recepcion) BETWEEN '2026-09-01' AND '2026-09-30'", Long.class);
        assertThat(pendientes).isGreaterThanOrEqualTo(2);
        assertThat(borradoresConsulta.contarSinConfirmar(desde, hasta)).isEqualTo(pendientes);
        String pagina = mockMvc.perform(get("/contabilidad/d105").param("modo", "mensual").param("anio", "2026").param("mes", "9")
            .with(user(ADMIN).roles("ADMIN"))).andReturn().getResponse().getContentAsString();
        assertThat(pagina).contains(pendientes + " borrador(es) de compra sin confirmar en el rango");

        assertThat(descartar(id, " ").getResponse().getStatus()).isEqualTo(400);
        assertThat(descartar(id, "Factura repetida en el grupo").getResponse().getStatus()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT estado FROM borrador_compra WHERE id = ?", String.class, id)).isEqualTo("DESCARTADO");
        assertThat(borradoresConsulta.contarSinConfirmar(desde, hasta)).isEqualTo(pendientes - 1);
        assertThat(confirmar(id, Map.of()).getResponse().getStatus()).isEqualTo(409);

        String lista = mockMvc.perform(get("/api/compras/borradores").param("mes", "2026-09").param("estado", "DESCARTADO")
            .with(user(ADMIN).roles("ADMIN"))).andReturn().getResponse().getContentAsString();
        assertThat(mapper.readTree(lista).get("data")).anyMatch(n -> n.get("id").asLong() == id);
    }

    // ── Auxiliares ───────────────────────────────────────────────────────────

    private MvcResult enviar(String datos, MockMultipartFile archivo) throws Exception {
        var b = multipart(URL);
        b.file(new MockMultipartFile("datos", "", "application/json", datos.getBytes(StandardCharsets.UTF_8)));
        if (archivo != null) {
            b.file(archivo);
        }
        MvcResult r = mockMvc.perform(b.header("Authorization", "Bearer " + token)).andReturn();
        int status = r.getResponse().getStatus();
        if (status == 200 || status == 201) {
            // criterio 19 (revisión 1), en cada envío de esta clase: ningún BORRADOR responde con motivos vacíos
            JsonNode c = mapper.readTree(r.getResponse().getContentAsString());
            if ("BORRADOR".equals(c.path("estado").asText())) {
                assertThat(c.get("motivos")).as("motivos de un BORRADOR").isNotEmpty();
            }
        }
        return r;
    }

    private MvcResult confirmar(long id, Map<String, Object> datos) throws Exception {
        var b = multipart("/api/compras/borradores/" + id + "/confirmar");
        b.file(new MockMultipartFile("datos", "", "application/json", mapper.writeValueAsBytes(datos)));
        return mockMvc.perform(b.with(user(ADMIN).roles("ADMIN")).with(csrf())).andReturn();
    }

    private MvcResult descartar(long id, String motivo) throws Exception {
        return mockMvc.perform(post("/api/compras/borradores/" + id + "/descartar").with(user(ADMIN).roles("ADMIN")).with(csrf())
            .contentType("application/json").content(mapper.writeValueAsString(Map.of("motivo", motivo)))).andReturn();
    }

    private List<MvcResult> dosALaVez(String datos) throws Exception {
        return aLaVez(2, datos);
    }

    private List<MvcResult> aLaVez(int hilos, String datos) throws Exception {
        List<String> cargas = new ArrayList<>(hilos);
        for (int i = 0; i < hilos; i++) {
            cargas.add(datos);
        }
        return aLaVezDistintos(cargas);
    }

    private List<MvcResult> aLaVezDistintos(List<String> cargas) throws Exception {
        int hilos = cargas.size();
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<MvcResult>> f = new ArrayList<>(hilos);
            for (String datos : cargas) {
                f.add(pool.submit(() -> {
                    listos.countDown();
                    salida.await();
                    return enviar(datos, null);
                }));
            }
            assertThat(listos.await(10, TimeUnit.SECONDS)).as("hilos listos").isTrue();
            salida.countDown();
            List<MvcResult> r = new ArrayList<>(hilos);
            for (Future<MvcResult> x : f) {
                r.add(x.get(60, TimeUnit.SECONDS));
            }
            return r;
        } finally {
            pool.shutdownNow();
        }
    }

    private void assertConcurrenciaRegistrada(String etiqueta, List<MvcResult> resultados, int hilos, String origen,
                                              String consecutivo) throws Exception {
        List<Integer> estados = resultados.stream().map(x -> x.getResponse().getStatus()).toList();
        assertThat(estados).as(etiqueta + " estados").hasSize(hilos);
        assertThat(estados.stream().filter(s -> s == 201).count()).as(etiqueta + " 201s").isEqualTo(1);
        assertThat(estados.stream().filter(s -> s == 200).count()).as(etiqueta + " 200s").isEqualTo(hilos - 1);
        JsonNode primero = mapper.readTree(resultados.get(0).getResponse().getContentAsString());
        assertThat(primero.path("estado").asText()).as(etiqueta + " estado").isEqualTo("REGISTRADA");
        for (int i = 1; i < resultados.size(); i++) {
            assertThat(mapper.readTree(resultados.get(i).getResponse().getContentAsString()))
                .as(etiqueta + " cuerpo[" + i + "]").isEqualTo(primero);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cuentas_por_pagar WHERE numero_comprobante_proveedor = ?",
            Integer.class, consecutivo)).as(etiqueta + " CxP").isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM compra_origen_externo WHERE origen_externo_id = ?",
            Integer.class, origen)).as(etiqueta + " compra_origen_externo").isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM borrador_compra WHERE origen_externo_id = ?",
            Integer.class, origen)).as(etiqueta + " borradores").isZero();
    }

    private void assertConcurrenciaBorrador(String etiqueta, List<MvcResult> resultados, int hilos, String origen,
                                            String consecutivo) throws Exception {
        List<Integer> estados = resultados.stream().map(x -> x.getResponse().getStatus()).toList();
        assertThat(estados).as(etiqueta + " estados").hasSize(hilos);
        assertThat(estados.stream().filter(s -> s == 201).count()).as(etiqueta + " 201s").isEqualTo(1);
        assertThat(estados.stream().filter(s -> s == 200).count()).as(etiqueta + " 200s").isEqualTo(hilos - 1);
        JsonNode primero = mapper.readTree(resultados.get(0).getResponse().getContentAsString());
        assertThat(primero.path("estado").asText()).as(etiqueta + " estado").isEqualTo("BORRADOR");
        for (int i = 1; i < resultados.size(); i++) {
            assertThat(mapper.readTree(resultados.get(i).getResponse().getContentAsString()))
                .as(etiqueta + " cuerpo[" + i + "]").isEqualTo(primero);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM borrador_compra WHERE origen_externo_id = ?",
            Integer.class, origen)).as(etiqueta + " borrador_compra").isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM compra_origen_externo WHERE origen_externo_id = ?",
            Integer.class, origen)).as(etiqueta + " compra_origen_externo").isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cuentas_por_pagar WHERE numero_comprobante_proveedor = ?",
            Integer.class, consecutivo)).as(etiqueta + " CxP").isZero();
    }

    /** Ejemplo del contrato con otro origen, otra cédula (o null) y otro consecutivo; la clave se rehace con esos datos. */
    private ObjectNode variante(String ejemplo, String origenId, String cedula, String consecutivo) throws Exception {
        ObjectNode d = (ObjectNode) mapper.readTree(Files.readString(EJEMPLOS.resolve(ejemplo)));
        d.put("origen_id", origenId);
        ObjectNode comp = (ObjectNode) d.get("comprobante");
        comp.put("consecutivo", consecutivo);
        if (cedula == null) {
            ((ObjectNode) d.get("proveedor")).putNull("identificacion");
            comp.putNull("clave");
        } else {
            ((ObjectNode) d.get("proveedor")).put("identificacion", cedula);
            String fecha = comp.get("fecha").asText();
            String ddmmaa = fecha.substring(8, 10) + fecha.substring(5, 7) + fecha.substring(2, 4);
            comp.put("clave", "506" + ddmmaa + "0".repeat(12 - cedula.length()) + cedula + consecutivo + "1" + "00000001");
        }
        return d;
    }

    private static MockMultipartFile foto(String nombre) {
        return new MockMultipartFile("archivo", nombre, "image/jpeg", JPEG);
    }

    private long contar(String tabla) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabla, Long.class);
    }

    /** Igualdad campo a campo; "*" acepta cualquier valor no nulo y "PREFIJO*" cualquier texto con ese prefijo. */
    private static void assertCoincide(String ruta, JsonNode esperado, JsonNode real) {
        assertThat(real).as(ruta).isNotNull();
        if (esperado.isTextual() && esperado.asText().endsWith("*")) {
            String prefijo = esperado.asText().substring(0, esperado.asText().length() - 1);
            assertThat(real.isNull()).as(ruta).isFalse();
            assertThat(real.asText()).as(ruta).startsWith(prefijo);
            return;
        }
        if (esperado.isObject()) {
            assertThat(real.isObject()).as(ruta).isTrue();
            List<String> campos = new ArrayList<>();
            esperado.fieldNames().forEachRemaining(campos::add);
            List<String> reales = new ArrayList<>();
            real.fieldNames().forEachRemaining(reales::add);
            assertThat(reales).as(ruta + " campos").containsExactlyInAnyOrderElementsOf(campos);
            for (String c : campos) {
                assertCoincide(ruta + "." + c, esperado.get(c), real.get(c));
            }
            return;
        }
        if (esperado.isArray()) {
            assertThat(real.isArray()).as(ruta).isTrue();
            assertThat(real.size()).as(ruta + " tamaño").isEqualTo(esperado.size());
            Iterator<JsonNode> e = esperado.elements();
            Iterator<JsonNode> r = real.elements();
            int i = 0;
            while (e.hasNext()) {
                assertCoincide(ruta + "[" + i++ + "]", e.next(), r.next());
            }
            return;
        }
        assertThat(real).as(ruta).isEqualTo(esperado);
    }

    private CuentaContable cuenta(String codigo, String nombre, TipoCuenta tipo) {
        return cuentaRepository.findByCodigo(codigo).orElseGet(() -> {
            CuentaContable c = new CuentaContable();
            c.setCodigo(codigo);
            c.setNombre(nombre);
            c.setTipo(tipo);
            c.setNivel(4);
            c.setAceptaMovimientos(true);
            c.setActiva(true);
            return cuentaRepository.save(c);
        });
    }

    private void param(String clave, CuentaContable cuenta) {
        parametroRepository.save(ParametroContable.builder().clave(clave).descripcion(clave).cuentaContable(cuenta).build());
    }
}
