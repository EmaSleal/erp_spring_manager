package api.astro.whats_orders_manager.modules.facturacion;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import api.astro.whats_orders_manager.modules.cliente.model.Cliente;
import api.astro.whats_orders_manager.modules.cliente.repository.ClienteRepository;
import api.astro.whats_orders_manager.modules.configuracion.model.ConfiguracionEmpresa;
import api.astro.whats_orders_manager.modules.configuracion.repository.ConfiguracionEmpresaRepository;
import api.astro.whats_orders_manager.modules.facturacion.electronica.dto.ComprobanteElectronicoDTO;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.AmbienteHacienda;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.EstadoComprobante;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.TipoComprobanteElectronico;
import api.astro.whats_orders_manager.modules.facturacion.electronica.model.ComprobanteElectronico;
import api.astro.whats_orders_manager.modules.facturacion.electronica.model.ConfiguracionHacienda;
import api.astro.whats_orders_manager.modules.facturacion.electronica.repository.ComprobanteElectronicoRepository;
import api.astro.whats_orders_manager.modules.facturacion.electronica.repository.ConfiguracionHaciendaRepository;
import api.astro.whats_orders_manager.modules.facturacion.electronica.service.ComprobanteElectronicoService;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.enums.TipoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.repository.FacturaRepository;
import api.astro.whats_orders_manager.modules.facturacion.repository.NotaFacturaRepository;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-078 (criterios 1, 2, 3 y 4 — ADR-093 tarea 2a): equivalencia exacta en MySQL real entre los 5 procedimientos
 * almacenados activos (cargados desde {@code database/routines/stored_procedures.sql}) y sus consultas JPA de
 * reemplazo, más verificación de los endpoints HTTP de listado, estadísticas, exportaciones, clave y factura
 * (incluyendo los 2 endpoints antes rotos por {@code @Procedure} y tabla heredada {@code empresa}).
 *
 * <p>Contenedor aislado: {@code t078-equiv-mysql} (MySQL 8.0.32 en {@code America/Costa_Rica}, tmpfs).
 */
@SpringBootTest(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create",
    "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect"
})
@AutoConfigureMockMvc
@Testcontainers
@DisplayName("T-078 — equivalencia SP vs JPA y endpoints de comprobantes en MySQL")
class ComprobantesSinProcedimientosIT {

    private static final String BASE = "/api/facturas/electronica/comprobantes";

    @Container
    @SuppressWarnings("resource")
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedorConRutinas("t078", "t078-equiv-mysql");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    @MockitoBean(name = "permisoService")
    private PermisoService permisoService;

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ComprobanteElectronicoRepository comprobanteRepository;
    @Autowired private ComprobanteElectronicoService comprobanteService;
    @Autowired private ConfiguracionEmpresaRepository empresaRepository;
    @Autowired private ConfiguracionHaciendaRepository configuracionRepository;
    @Autowired private FacturaRepository facturaRepository;
    @Autowired private NotaFacturaRepository notaRepository;
    @Autowired private ClienteRepository clienteRepository;

    private ConfiguracionEmpresa empresa1;
    private ConfiguracionEmpresa empresa2;
    private Cliente cliente;
    private int secuencia;

    /** Proyección de las 12 columnas de los SP de listado. */
    private record FilaListado(
        long id,
        String claveNumerica,
        String consecutivo,
        String tipoComprobante,
        LocalDateTime fechaEmision,
        String estado,
        Long facturaId,
        long empresaId,
        String codigoRespuesta,
        String mensajeRespuesta,
        Integer intentosEnvio,
        Boolean enviadoEmail
    ) {}

    /** Proyección de las 12 columnas de {@code sp_listar_comprobantes_pendientes}. */
    private record FilaPendiente(
        long id,
        Long facturaId,
        long empresaId,
        String tipoComprobante,
        String claveNumerica,
        String consecutivo,
        LocalDateTime fechaEmision,
        String estado,
        Integer intentosEnvio,
        String xmlComprobante,
        String ultimoError,
        LocalDateTime createdAt
    ) {}

    @BeforeEach
    void preparar() {
        when(permisoService.tienePermisoPorCodigo(anyString(), anyString())).thenReturn(true);
        limpiarDatos();
        List<ConfiguracionEmpresa> existentes = empresaRepository.findAll();
        if (existentes.isEmpty()) {
            empresa1 = empresaRepository.save(ConfiguracionEmpresa.builder()
                .razonSocial("Empresa Uno T078 S.A.")
                .nombreComercial("Empresa Uno")
                .build());
            empresa2 = empresaRepository.save(ConfiguracionEmpresa.builder()
                .razonSocial("Empresa Dos T078 S.A.")
                .nombreComercial("Empresa Dos")
                .build());
        } else {
            empresa1 = existentes.get(0);
            empresa2 = existentes.size() > 1 ? existentes.get(1) : empresaRepository.save(ConfiguracionEmpresa.builder()
                .razonSocial("Empresa Dos T078 S.A.")
                .nombreComercial("Empresa Dos")
                .build());
        }
        configuracionRepository.save(ConfiguracionHacienda.builder()
            .empresa(empresa1)
            .ambiente(AmbienteHacienda.SANDBOX)
            .usuarioHacienda("usuario-t078")
            .passwordHacienda("clave-t078")
            .activa(true)
            .rutaCertificado(CertificadoDePrueba.ruta())
            .pinCertificado(CertificadoDePrueba.PIN)
            .build());
        cliente = clienteRepository.save(new Cliente());
    }

    @AfterEach
    void limpiar() {
        limpiarDatos();
    }

    private void limpiarDatos() {
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 0");
        try {
            jdbc.update("DELETE FROM nota_factura");
            jdbc.update("DELETE FROM comprobante_electronico");
            jdbc.update("DELETE FROM factura");
        } finally {
            jdbc.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
        jdbc.update("DELETE FROM configuracion_hacienda");
    }

    // ── fixtures ─────────────────────────────────────────────────────────────

    private Factura nuevaFactura(String prefijo) {
        Factura f = new Factura();
        f.setCliente(cliente);
        f.setNumeroFactura(prefijo + "-" + (++secuencia));
        f.setAnulada(false);
        return facturaRepository.save(f);
    }

    private ComprobanteElectronico guardarComprobante(
            ConfiguracionEmpresa empresa,
            Factura factura,
            NotaFactura nota,
            TipoComprobanteElectronico tipo,
            EstadoComprobante estado,
            boolean vigente,
            AmbienteHacienda ambiente,
            LocalDateTime fechaEmision,
            Integer intentosEnvio,
            boolean enviadoEmail,
            String codigoRespuesta,
            String mensajeRespuesta,
            String ultimoError,
            LocalDateTime createdAtExplicit) {
        int k = ++secuencia;
        ComprobanteElectronico guardado = comprobanteRepository.save(ComprobanteElectronico.builder()
            .empresa(empresa)
            .factura(factura)
            .notaFactura(nota)
            .tipoComprobante(tipo)
            .ambiente(ambiente)
            .claveNumerica(String.format("5061003260031012345670010000101%019d", k))
            .consecutivo(String.format("%020d", k))
            .fechaEmision(fechaEmision)
            .estado(estado)
            .vigente(vigente)
            .intentosEnvio(intentosEnvio != null ? intentosEnvio : 0)
            .enviadoEmail(enviadoEmail)
            .codigoRespuesta(codigoRespuesta)
            .mensajeRespuesta(mensajeRespuesta)
            .xmlComprobante("<xml>" + k + "</xml>")
            .ultimoError(ultimoError)
            .consultasErrorHacienda(0)
            .build());
        if (intentosEnvio == null) {
            jdbc.update("UPDATE comprobante_electronico SET intentos_envio = NULL WHERE id = ?", guardado.getId());
        }
        if (createdAtExplicit != null) {
            jdbc.update("UPDATE comprobante_electronico SET created_at = ? WHERE id = ?",
                Timestamp.valueOf(createdAtExplicit), guardado.getId());
        }
        return guardado;
    }

    private NotaFactura nuevaNota(Factura factura, ComprobanteElectronico ref, LocalDateTime fechaEmision) {
        return notaRepository.save(NotaFactura.builder()
            .factura(factura)
            .tipo(TipoNotaFactura.CREDITO)
            .codigoReferencia("01")
            .razon("Anulación de prueba T-078")
            .estado(EstadoNotaFactura.APLICADA)
            .fechaEmision(fechaEmision)
            .comprobanteReferencia(ref)
            .claveReferencia(ref.getClaveNumerica())
            .fechaContable(fechaEmision.toLocalDate())
            .periodoFiscalAtribucion(YearMonth.from(fechaEmision).toString())
            .fechaEmisionReferencia(ref.getFechaEmision())
            .moneda("CRC")
            .tipoCambio(BigDecimal.ONE)
            .subtotal(BigDecimal.TEN)
            .descuento(BigDecimal.ZERO)
            .impuesto(BigDecimal.ZERO)
            .total(BigDecimal.TEN)
            .usuarioCreador("t078")
            .createDate(fechaEmision)
            .build());
    }

    /**
     * Siembra un escenario diverso con 2 empresas, múltiples estados, fronteras de fechas, intentos (0, 1, 2, 3, NULL),
     * vigente true/false, ambos ambientes, una nota de crédito (factura_id NULL) y una factura con reemisión.
     */
    private record Escenario(
        LocalDateTime rangoInicio,
        LocalDateTime rangoFin,
        ComprobanteElectronico notaComprobante,
        Factura facturaReemitida,
        Factura facturaSinComprobantes,
        ComprobanteElectronico facturaAceptada
    ) {}

    private Escenario sembrarEscenarioDiverso() {
        LocalDateTime inicio = LocalDateTime.of(2026, 3, 10, 0, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 3, 20, 23, 59, 59);
        LocalDateTime baseCreated = LocalDateTime.of(2026, 3, 1, 8, 0, 0);

        // 1) Antes del rango (inicio - 1s): GENERADO, intentos=0
        guardarComprobante(empresa1, nuevaFactura("F-PRE"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.GENERADO, true, AmbienteHacienda.SANDBOX,
            inicio.minusSeconds(1), 0, false, null, null, null, baseCreated.plusMinutes(50));

        // 2) Exactamente en el límite inferior (inicio): FIRMADO, intentos=1
        guardarComprobante(empresa1, nuevaFactura("F-INI"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.FIRMADO, true, AmbienteHacienda.SANDBOX,
            inicio, 1, false, null, null, null, baseCreated.plusMinutes(10));

        // 3) Dentro del rango: ERROR, intentos=2 (elegible para pendientes), vigente=false (historial)
        guardarComprobante(empresa1, nuevaFactura("F-ERR2"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.ERROR, false, AmbienteHacienda.SANDBOX,
            LocalDateTime.of(2026, 3, 12, 10, 15, 0), 2, false, "99", "Error temporal", "Timeout",
            baseCreated.plusMinutes(20));

        // 4) Dentro del rango: ERROR, intentos=3 (NO elegible para pendientes por intentos < 3)
        guardarComprobante(empresa1, nuevaFactura("F-ERR3"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.ERROR, true, AmbienteHacienda.PRODUCCION,
            LocalDateTime.of(2026, 3, 13, 11, 0, 0), 3, false, "99", "Error agotado", "3 intentos",
            baseCreated.plusMinutes(5));

        // 5) Dentro del rango: GENERADO, intentos=NULL (NO elegible en SQL porque NULL < 3 es UNKNOWN)
        guardarComprobante(empresa1, nuevaFactura("F-NULL"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.GENERADO, true, AmbienteHacienda.SANDBOX,
            LocalDateTime.of(2026, 3, 14, 12, 0, 0), null, false, null, null, null,
            baseCreated.plusMinutes(1));

        // 6) Factura con reemisión (>1 comprobante): RECHAZADO (historial) + ACEPTADO (vigente)
        Factura fReemitida = nuevaFactura("F-REEM");
        guardarComprobante(empresa1, fReemitida, null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.RECHAZADO, false, AmbienteHacienda.SANDBOX,
            LocalDateTime.of(2026, 3, 15, 9, 0, 0), 1, false, "3", "Rechazado por Hacienda", null,
            baseCreated.plusMinutes(30));
        ComprobanteElectronico fAceptada = guardarComprobante(empresa1, fReemitida, null,
            TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.ACEPTADO, true, AmbienteHacienda.SANDBOX,
            LocalDateTime.of(2026, 3, 15, 16, 30, 0), 1, true, "1", "Aceptado", null,
            baseCreated.plusMinutes(35));

        // 7) Comprobante de Nota de Crédito (factura_id IS NULL, nota_factura_id IS NOT NULL) dentro del rango
        NotaFactura nota = nuevaNota(fReemitida, fAceptada, LocalDateTime.of(2026, 3, 16, 14, 0, 0));
        ComprobanteElectronico notaComp = guardarComprobante(empresa1, null, nota,
            TipoComprobanteElectronico.NOTA_CREDITO,
            EstadoComprobante.ACEPTADO, true, AmbienteHacienda.SANDBOX,
            LocalDateTime.of(2026, 3, 16, 14, 0, 0), 1, true, "1", "Nota aceptada", null,
            baseCreated.plusMinutes(40));

        // 8) Otros estados de empresa1: ENVIADO, PROCESANDO, ENVIO_INCIERTO, ANULADO, NO_TRANSMITIDO
        guardarComprobante(empresa1, nuevaFactura("F-ENV"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.ENVIADO, true, AmbienteHacienda.SANDBOX,
            LocalDateTime.of(2026, 3, 17, 8, 0, 0), 1, false, null, null, null, baseCreated.plusMinutes(41));
        guardarComprobante(empresa1, nuevaFactura("F-PROC"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.PROCESANDO, true, AmbienteHacienda.PRODUCCION,
            LocalDateTime.of(2026, 3, 18, 8, 0, 0), 1, false, null, null, null, baseCreated.plusMinutes(42));
        guardarComprobante(empresa1, nuevaFactura("F-INC"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.ENVIO_INCIERTO, true, AmbienteHacienda.SANDBOX,
            LocalDateTime.of(2026, 3, 19, 8, 0, 0), 1, false, null, null, null, baseCreated.plusMinutes(43));
        guardarComprobante(empresa1, nuevaFactura("F-ANU"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.ANULADO, false, AmbienteHacienda.SANDBOX,
            LocalDateTime.of(2026, 3, 20, 10, 0, 0), 1, false, null, null, null, baseCreated.plusMinutes(44));
        // Exactamente en el límite superior (fin): NO_TRANSMITIDO
        guardarComprobante(empresa1, nuevaFactura("F-FIN"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.NO_TRANSMITIDO, true, AmbienteHacienda.SANDBOX,
            fin, 1, false, null, null, "Red caída", baseCreated.plusMinutes(45));

        // 9) Después del rango (fin + 1s): ACEPTADO
        guardarComprobante(empresa1, nuevaFactura("F-POST"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.ACEPTADO, true, AmbienteHacienda.PRODUCCION,
            fin.plusSeconds(1), 1, true, "1", "Aceptado fuera de rango", null, baseCreated.plusMinutes(46));

        // 10) Segunda empresa: debe aislarse en por_empresa / por_estado / por_fechas / contar, pero incluirse en pendientes
        guardarComprobante(empresa2, nuevaFactura("F-E2-1"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.FIRMADO, true, AmbienteHacienda.SANDBOX,
            LocalDateTime.of(2026, 3, 15, 12, 0, 0), 0, false, null, null, null, baseCreated.plusMinutes(15));
        guardarComprobante(empresa2, nuevaFactura("F-E2-2"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
            EstadoComprobante.ACEPTADO, true, AmbienteHacienda.PRODUCCION,
            LocalDateTime.of(2026, 3, 16, 12, 0, 0), 1, true, "1", "Aceptado empresa 2", null,
            baseCreated.plusMinutes(47));

        Factura facturaSinComprobantes = nuevaFactura("F-SIN-COMP");
        return new Escenario(inicio, fin, notaComp, fReemitida, facturaSinComprobantes, fAceptada);
    }

    // ── mapeadores SP y JPA ──────────────────────────────────────────────────

    private static FilaListado filaListadoDesdeSp(ResultSet rs) throws SQLException {
        assertThat(rs.getMetaData().getColumnCount()).isEqualTo(12);
        Timestamp ts = rs.getTimestamp(5);
        Object facturaObj = rs.getObject(7);
        Object intentosObj = rs.getObject(11);
        Object emailObj = rs.getObject(12);
        return new FilaListado(
            rs.getLong(1),
            rs.getString(2),
            rs.getString(3),
            rs.getString(4),
            ts != null ? ts.toLocalDateTime() : null,
            rs.getString(6),
            facturaObj != null ? ((Number) facturaObj).longValue() : null,
            rs.getLong(8),
            rs.getString(9),
            rs.getString(10),
            intentosObj != null ? ((Number) intentosObj).intValue() : null,
            emailObj == null ? null : (emailObj instanceof Boolean b ? b : ((Number) emailObj).intValue() != 0)
        );
    }

    private static FilaListado filaListadoDesdeJpa(Object[] row) {
        assertThat(row).hasSize(12);
        return new FilaListado(
            ((Number) row[0]).longValue(),
            (String) row[1],
            (String) row[2],
            ((TipoComprobanteElectronico) row[3]).name(),
            (LocalDateTime) row[4],
            ((EstadoComprobante) row[5]).name(),
            row[6] != null ? ((Number) row[6]).longValue() : null,
            ((Number) row[7]).longValue(),
            (String) row[8],
            (String) row[9],
            row[10] != null ? ((Number) row[10]).intValue() : null,
            (Boolean) row[11]
        );
    }

    private static FilaPendiente filaPendienteDesdeSp(ResultSet rs) throws SQLException {
        assertThat(rs.getMetaData().getColumnCount()).isEqualTo(12);
        Object facturaObj = rs.getObject(2);
        Timestamp fechaEmision = rs.getTimestamp(7);
        Object intentosObj = rs.getObject(9);
        Timestamp createdAt = rs.getTimestamp(12);
        return new FilaPendiente(
            rs.getLong(1),
            facturaObj != null ? ((Number) facturaObj).longValue() : null,
            rs.getLong(3),
            rs.getString(4),
            rs.getString(5),
            rs.getString(6),
            fechaEmision != null ? fechaEmision.toLocalDateTime() : null,
            rs.getString(8),
            intentosObj != null ? ((Number) intentosObj).intValue() : null,
            rs.getString(10),
            rs.getString(11),
            createdAt != null ? createdAt.toLocalDateTime() : null
        );
    }

    private static FilaPendiente filaPendienteDesdeEntidad(ComprobanteElectronico c) {
        return new FilaPendiente(
            c.getId(),
            c.getFactura() != null ? c.getFactura().getIdFactura().longValue() : null,
            c.getEmpresa().getIdConfiguracion().longValue(),
            c.getTipoComprobante().name(),
            c.getClaveNumerica(),
            c.getConsecutivo(),
            c.getFechaEmision(),
            c.getEstado().name(),
            c.getIntentosEnvio(),
            c.getXmlComprobante(),
            c.getUltimoError(),
            c.getCreatedAt()
        );
    }

    // ── criterio 2: equivalencia exacta de los 5 SP activos ──────────────────

    @Test
    @DisplayName("criterio 2a: sp_listar_comprobantes_por_empresa coincide fila a fila con JPA (incluye notas y paginación)")
    void equivalenciaListarPorEmpresa() {
        Escenario e = sembrarEscenarioDiverso();
        Integer id1 = empresa1.getIdConfiguracion();
        Integer id2 = empresa2.getIdConfiguracion();

        for (int[] caso : new int[][]{{id1, 0, 10000}, {id1, 0, 4}, {id1, 1, 4}, {id1, 3, 4}, {id2, 0, 20}, {999999, 0, 20}}) {
            int emp = caso[0];
            int page = caso[1];
            int size = caso[2];

            List<FilaListado> desdeSp = jdbc.query(
                "CALL sp_listar_comprobantes_por_empresa(?, ?, ?)",
                (rs, rowNum) -> filaListadoDesdeSp(rs),
                emp, page, size);
            List<FilaListado> desdeJpa = comprobanteRepository.buscarFiltrados(
                    emp, null, null, null, PageRequest.of(page, size))
                .getContent().stream().map(ComprobantesSinProcedimientosIT::filaListadoDesdeJpa).toList();

            assertThat(desdeJpa)
                .as("empresa=%d, page=%d, size=%d", emp, page, size)
                .containsExactlyElementsOf(desdeSp);

            List<ComprobanteElectronicoDTO> dtos = comprobanteService.listarPorEmpresa(emp, page, size);
            assertThat(dtos).extracting(ComprobanteElectronicoDTO::getId)
                .containsExactlyElementsOf(desdeSp.stream().map(FilaListado::id).toList());
        }

        // La nota de crédito (factura_id NULL) aparece en el listado por empresa
        List<ComprobanteElectronicoDTO> todosEmpresa1 = comprobanteService.listarPorEmpresa(id1, 0, 10000);
        assertThat(todosEmpresa1).anySatisfy(d -> {
            assertThat(d.getId()).isEqualTo(e.notaComprobante().getId());
            assertThat(d.getFacturaId()).isNull();
            assertThat(d.getTipoComprobante()).isEqualTo(TipoComprobanteElectronico.NOTA_CREDITO);
        });
    }

    @Test
    @DisplayName("criterio 2b: sp_listar_comprobantes_por_estado coincide fila a fila con JPA (todos los estados y empresas)")
    void equivalenciaListarPorEstado() {
        sembrarEscenarioDiverso();

        for (Integer emp : List.of(empresa1.getIdConfiguracion(), empresa2.getIdConfiguracion())) {
            for (EstadoComprobante estado : EstadoComprobante.values()) {
                for (int[] pag : new int[][]{{0, 10000}, {0, 1}, {1, 1}}) {
                    List<FilaListado> desdeSp = jdbc.query(
                        "CALL sp_listar_comprobantes_por_estado(?, ?, ?, ?)",
                        (rs, rowNum) -> filaListadoDesdeSp(rs),
                        emp, estado.name(), pag[0], pag[1]);
                    List<FilaListado> desdeJpa = comprobanteRepository.buscarFiltrados(
                            emp, estado, null, null, PageRequest.of(pag[0], pag[1]))
                        .getContent().stream().map(ComprobantesSinProcedimientosIT::filaListadoDesdeJpa).toList();

                    assertThat(desdeJpa)
                        .as("empresa=%d, estado=%s, page=%d, size=%d", emp, estado, pag[0], pag[1])
                        .containsExactlyElementsOf(desdeSp);

                    List<ComprobanteElectronicoDTO> dtos = comprobanteService.listarPorEstado(emp, estado, pag[0], pag[1]);
                    assertThat(dtos).extracting(ComprobanteElectronicoDTO::getId)
                        .containsExactlyElementsOf(desdeSp.stream().map(FilaListado::id).toList());
                }
            }
        }
    }

    @Test
    @DisplayName("criterio 2c: sp_listar_comprobantes_por_fechas coincide fila a fila con JPA (bordes inclusivos y notas)")
    void equivalenciaListarPorFechas() {
        Escenario e = sembrarEscenarioDiverso();
        Integer id1 = empresa1.getIdConfiguracion();
        Integer id2 = empresa2.getIdConfiguracion();

        for (Integer emp : List.of(id1, id2)) {
            for (int[] pag : new int[][]{{0, 10000}, {0, 3}, {1, 3}, {2, 3}}) {
                List<FilaListado> desdeSp = jdbc.query(
                    "CALL sp_listar_comprobantes_por_fechas(?, ?, ?, ?, ?)",
                    (rs, rowNum) -> filaListadoDesdeSp(rs),
                    emp, Timestamp.valueOf(e.rangoInicio()), Timestamp.valueOf(e.rangoFin()), pag[0], pag[1]);
                List<FilaListado> desdeJpa = comprobanteRepository.findByEmpresaIdAndFechaEmisionBetweenAsDTO(
                        emp, e.rangoInicio(), e.rangoFin(), PageRequest.of(pag[0], pag[1]))
                    .stream().map(ComprobantesSinProcedimientosIT::filaListadoDesdeJpa).toList();

                assertThat(desdeJpa)
                    .as("empresa=%d, page=%d, size=%d", emp, pag[0], pag[1])
                    .containsExactlyElementsOf(desdeSp);

                List<ComprobanteElectronicoDTO> dtos = comprobanteService.listarPorRangoFechas(
                    emp, e.rangoInicio(), e.rangoFin(), pag[0], pag[1]);
                assertThat(dtos).extracting(ComprobanteElectronicoDTO::getId)
                    .containsExactlyElementsOf(desdeSp.stream().map(FilaListado::id).toList());
            }
        }

        // Verifica que inicio y fin exactos están incluidos, y inicio-1s / fin+1s quedan fuera
        List<ComprobanteElectronicoDTO> enRango = comprobanteService.listarPorRangoFechas(
            id1, e.rangoInicio(), e.rangoFin(), 0, 10000);
        assertThat(enRango).extracting(ComprobanteElectronicoDTO::getFechaEmision)
            .contains(e.rangoInicio(), e.rangoFin())
            .doesNotContain(e.rangoInicio().minusSeconds(1), e.rangoFin().plusSeconds(1));
        assertThat(enRango).extracting(ComprobanteElectronicoDTO::getId).contains(e.notaComprobante().getId());
    }

    @Test
    @DisplayName("criterio 2d: sp_listar_comprobantes_pendientes coincide con JPA en estados, intentos (<3, excluye NULL) y orden created_at ASC")
    void equivalenciaListarPendientes() {
        sembrarEscenarioDiverso();

        List<FilaPendiente> desdeSp = jdbc.query(
            "CALL sp_listar_comprobantes_pendientes()",
            (rs, rowNum) -> filaPendienteDesdeSp(rs));
        List<ComprobanteElectronico> desdeServicio = comprobanteService.obtenerPendientesEnvio();
        List<FilaPendiente> desdeJpa = desdeServicio.stream()
            .map(ComprobantesSinProcedimientosIT::filaPendienteDesdeEntidad).toList();

        // Deben salir exactamente los 4 elegibles (FIRMADO e1, FIRMADO e2, ERROR e1 con intentos=2, GENERADO e1)
        assertThat(desdeSp).hasSize(4);
        assertThat(desdeJpa).containsExactlyElementsOf(desdeSp);
    }

    @Test
    @DisplayName("criterio 2d (límite 100): con más de 100 pendientes, SP y JPA devuelven exactamente los mismos 100 primeros")
    void equivalenciaListarPendientesLimite100() {
        LocalDateTime base = LocalDateTime.of(2026, 2, 1, 0, 0, 0);
        for (int i = 0; i < 105; i++) {
            guardarComprobante(empresa1, nuevaFactura("F-LIM"), null, TipoComprobanteElectronico.FACTURA_ELECTRONICA,
                EstadoComprobante.GENERADO, true, AmbienteHacienda.SANDBOX,
                base.plusMinutes(i), i % 3, false, null, null, null, base.plusSeconds(i));
        }

        List<Long> idsSp = jdbc.query(
            "CALL sp_listar_comprobantes_pendientes()",
            (rs, rowNum) -> rs.getLong(1));
        List<Long> idsJpa = comprobanteService.obtenerPendientesEnvio().stream()
            .map(ComprobanteElectronico::getId).toList();

        assertThat(idsSp).hasSize(100);
        assertThat(idsJpa).containsExactlyElementsOf(idsSp);
    }

    @Test
    @DisplayName("criterio 2e: sp_contar_comprobantes_por_estado coincide con JPA para todos los estados y empresas (incluye historial no vigente)")
    void equivalenciaContarPorEstado() {
        sembrarEscenarioDiverso();

        for (Integer emp : List.of(empresa1.getIdConfiguracion(), empresa2.getIdConfiguracion(), 999999)) {
            for (EstadoComprobante estado : EstadoComprobante.values()) {
                Long totalSp = jdbc.queryForObject(
                    "CALL sp_contar_comprobantes_por_estado(?, ?)",
                    Long.class,
                    emp, estado.name());
                long totalJpa = comprobanteRepository.countByEmpresaIdAndEstado(emp, estado);
                long totalServicio = comprobanteService.contarPorEstado(emp, estado);

                assertThat(totalJpa).as("empresa=%d, estado=%s", emp, estado).isEqualTo(totalSp);
                assertThat(totalServicio).as("servicio empresa=%d, estado=%s", emp, estado).isEqualTo(totalSp);
            }
        }
    }

    // ── criterios 3 y 4: endpoints HTTP en MySQL real ────────────────────────

    @Test
    @DisplayName("criterio 3: endpoints de listado, fechas, estadísticas y exportaciones conservan el contrato y coinciden con SP")
    void endpointsListadoEstadisticasYExportaciones() throws Exception {
        Escenario e = sembrarEscenarioDiverso();
        Integer id1 = empresa1.getIdConfiguracion();
        assertThat(id1).isEqualTo(1);

        int totalEmpresa1 = jdbc.query("CALL sp_listar_comprobantes_por_empresa(?, 0, 10000)",
            (rs, n) -> rs.getLong(1), id1).size();
        int totalAceptados1 = jdbc.query("CALL sp_listar_comprobantes_por_estado(?, 'ACEPTADO', 0, 10000)",
            (rs, n) -> rs.getLong(1), id1).size();
        int totalEnRango1 = jdbc.query("CALL sp_listar_comprobantes_por_fechas(?, ?, ?, 0, 10000)",
            (rs, n) -> rs.getLong(1), id1, Timestamp.valueOf(e.rangoInicio()), Timestamp.valueOf(e.rangoFin())).size();

        // Listado por empresa sin filtros: 200 sin X-Total-Count
        mockMvc.perform(get(BASE + "/empresa/{id}", id1)
                .param("page", "0").param("size", "10000")
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Total-Count", nullValue()))
            .andExpect(jsonPath("$", hasSize(totalEmpresa1)));

        // Listado por estado sin filtros: 200 sin X-Total-Count
        mockMvc.perform(get(BASE + "/empresa/{id}/estado/ACEPTADO", id1)
                .param("page", "0").param("size", "10000")
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Total-Count", nullValue()))
            .andExpect(jsonPath("$", hasSize(totalAceptados1)));

        // Listado por fechas: 200 con las mismas filas que el SP
        mockMvc.perform(get(BASE + "/empresa/{id}/fechas", id1)
                .param("fechaInicio", "2026-03-10")
                .param("fechaFin", "2026-03-20")
                .param("page", "0").param("size", "10000")
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(totalEnRango1)));

        // Estadísticas: cada clave coincide con sp_contar_comprobantes_por_estado
        mockMvc.perform(get(BASE + "/empresa/{id}/estadisticas", id1)
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.generados").value(contarPorSp(id1, EstadoComprobante.GENERADO)))
            .andExpect(jsonPath("$.firmados").value(contarPorSp(id1, EstadoComprobante.FIRMADO)))
            .andExpect(jsonPath("$.enviados").value(contarPorSp(id1, EstadoComprobante.ENVIADO)))
            .andExpect(jsonPath("$.procesando").value(contarPorSp(id1, EstadoComprobante.PROCESANDO)))
            .andExpect(jsonPath("$.aceptados").value(contarPorSp(id1, EstadoComprobante.ACEPTADO)))
            .andExpect(jsonPath("$.rechazados").value(contarPorSp(id1, EstadoComprobante.RECHAZADO)))
            .andExpect(jsonPath("$.errores").value(contarPorSp(id1, EstadoComprobante.ERROR)))
            .andExpect(jsonPath("$.anulados").value(contarPorSp(id1, EstadoComprobante.ANULADO)));

        // Exportaciones (Excel por fechas y por estado; PDF por fechas y por estado)
        mockMvc.perform(get(BASE + "/exportar/excel")
                .param("fechaInicio", "2026-03-10")
                .param("fechaFin", "2026-03-20")
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Comprobantes encontrados: " + totalEnRango1)));

        mockMvc.perform(get(BASE + "/exportar/pdf")
                .param("estado", "ACEPTADO")
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Comprobantes encontrados: " + totalAceptados1)));
    }

    private long contarPorSp(Integer empresaId, EstadoComprobante estado) {
        Long res = jdbc.queryForObject("CALL sp_contar_comprobantes_por_estado(?, ?)", Long.class, empresaId, estado.name());
        return res != null ? res : 0L;
    }

    @Test
    @DisplayName("criterio 4a: GET /clave/{clave} responde 200 para factura y nota (usando configuracion_empresa) y 404 si no existe")
    void endpointObtenerPorClave() throws Exception {
        Escenario e = sembrarEscenarioDiverso();

        // Clave de factura existente → 200 con empresaNombre de configuracion_empresa y facturaNumero
        mockMvc.perform(get(BASE + "/clave/{clave}", e.facturaAceptada().getClaveNumerica())
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(e.facturaAceptada().getId()))
            .andExpect(jsonPath("$.claveNumerica").value(e.facturaAceptada().getClaveNumerica()))
            .andExpect(jsonPath("$.empresaId").value(empresa1.getIdConfiguracion()))
            .andExpect(jsonPath("$.empresaNombre").value(empresa1.getNombreDisplay()))
            .andExpect(jsonPath("$.facturaId").value(e.facturaReemitida().getIdFactura()))
            .andExpect(jsonPath("$.facturaNumero").value(e.facturaReemitida().getNumeroFactura()));

        // Clave de nota de crédito (factura_id IS NULL) → 200 sin 500
        mockMvc.perform(get(BASE + "/clave/{clave}", e.notaComprobante().getClaveNumerica())
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(e.notaComprobante().getId()))
            .andExpect(jsonPath("$.facturaId").value(nullValue()))
            .andExpect(jsonPath("$.empresaNombre").value(empresa1.getNombreDisplay()));

        // Clave inexistente → 404
        mockMvc.perform(get(BASE + "/clave/{clave}", "50600000000000000000000000000000000000000000000000")
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("criterio 4b: GET /factura/{facturaId} responde 200 con lista ordenada por fechaEmision DESC, id DESC y 200 [] sin comprobantes")
    void endpointObtenerPorFactura() throws Exception {
        Escenario e = sembrarEscenarioDiverso();
        Factura fMultiple = nuevaFactura("F-MULT");
        LocalDateTime fechaVieja = LocalDateTime.of(2026, 3, 10, 9, 0, 0);
        LocalDateTime fechaReciente = LocalDateTime.of(2026, 3, 18, 15, 0, 0);

        ComprobanteElectronico c1 = guardarComprobante(empresa1, fMultiple, null,
            TipoComprobanteElectronico.FACTURA_ELECTRONICA, EstadoComprobante.RECHAZADO, false,
            AmbienteHacienda.SANDBOX, fechaVieja, 1, false, "3", "Rechazo 1", null, null);
        ComprobanteElectronico c2 = guardarComprobante(empresa1, fMultiple, null,
            TipoComprobanteElectronico.FACTURA_ELECTRONICA, EstadoComprobante.RECHAZADO, false,
            AmbienteHacienda.SANDBOX, fechaReciente, 1, false, "3", "Rechazo 2", null, null);
        // Misma fechaReciente pero id mayor: debe quedar primero por desempate id DESC
        ComprobanteElectronico c3 = guardarComprobante(empresa1, fMultiple, null,
            TipoComprobanteElectronico.FACTURA_ELECTRONICA, EstadoComprobante.ACEPTADO, true,
            AmbienteHacienda.SANDBOX, fechaReciente, 1, true, "1", "Aceptado final", null, null);

        mockMvc.perform(get(BASE + "/factura/{facturaId}", fMultiple.getIdFactura())
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(3)))
            .andExpect(jsonPath("$[0].id").value(c3.getId()))
            .andExpect(jsonPath("$[0].empresaNombre").value(empresa1.getNombreDisplay()))
            .andExpect(jsonPath("$[0].facturaNumero").value(fMultiple.getNumeroFactura()))
            .andExpect(jsonPath("$[1].id").value(c2.getId()))
            .andExpect(jsonPath("$[2].id").value(c1.getId()));

        // Factura sin comprobantes → 200 []
        mockMvc.perform(get(BASE + "/factura/{facturaId}", e.facturaSinComprobantes().getIdFactura())
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(0)));

        // Factura inexistente → 200 []
        mockMvc.perform(get(BASE + "/factura/{facturaId}", 999999)
                .with(user("gerente").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(0)));
    }
}
