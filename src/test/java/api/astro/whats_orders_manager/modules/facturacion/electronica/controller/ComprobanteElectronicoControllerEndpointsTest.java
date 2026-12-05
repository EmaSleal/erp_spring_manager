package api.astro.whats_orders_manager.modules.facturacion.electronica.controller;

import api.astro.whats_orders_manager.modules.facturacion.electronica.dto.ComprobanteElectronicoDTO;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.AmbienteHacienda;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.EstadoComprobante;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.TipoComprobanteElectronico;
import api.astro.whats_orders_manager.modules.facturacion.electronica.service.ComprobanteElectronicoService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.service.EnvioHaciendaService;
import api.astro.whats_orders_manager.modules.facturacion.repository.FacturaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-078 (criterios 3 y 4): contrato HTTP de los endpoints de consulta, estadísticas, exportaciones, clave y factura
 * de {@link ComprobanteElectronicoController}.
 */
@DisplayName("T-078 — contrato HTTP de consulta, clave, factura y exportaciones de comprobantes")
class ComprobanteElectronicoControllerEndpointsTest {

    private static final String BASE = "/api/facturas/electronica/comprobantes";

    private final ComprobanteElectronicoService comprobanteService = mock(ComprobanteElectronicoService.class);
    private final EnvioHaciendaService envioService = mock(EnvioHaciendaService.class);
    private final FacturaRepository facturaRepository = mock(FacturaRepository.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
        new ComprobanteElectronicoController(comprobanteService, envioService, facturaRepository)).build();

    private static ComprobanteElectronicoDTO dto(Long id, Long facturaId, String clave, EstadoComprobante estado,
                                                 LocalDateTime fechaEmision) {
        return ComprobanteElectronicoDTO.builder()
            .id(id)
            .facturaId(facturaId)
            .facturaNumero(facturaId != null ? "F-" + facturaId : null)
            .empresaId(1L)
            .empresaNombre("Empresa Prueba")
            .tipoComprobante(TipoComprobanteElectronico.FACTURA_ELECTRONICA)
            .claveNumerica(clave)
            .consecutivo("0010000101000000000" + id)
            .fechaEmision(fechaEmision)
            .estado(estado)
            .intentosEnvio(1)
            .enviadoEmail(false)
            .vigente(true)
            .ambiente("SANDBOX")
            .build();
    }

    @Test
    @DisplayName("GET /clave/{clave}: 200 con DTO cuando existe y 404 cuando no existe")
    void obtenerPorClave() throws Exception {
        String clave = "50610032600310123456700100001010000000001112345678";
        ComprobanteElectronicoDTO encontrado = dto(10L, 42L, clave, EstadoComprobante.ACEPTADO,
            LocalDateTime.of(2026, 3, 10, 12, 0));
        when(comprobanteService.obtenerPorClaveNumerica(clave)).thenReturn(Optional.of(encontrado));
        when(comprobanteService.obtenerPorClaveNumerica("inexistente")).thenReturn(Optional.empty());

        mvc.perform(get(BASE + "/clave/{clave}", clave))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(10))
            .andExpect(jsonPath("$.claveNumerica").value(clave))
            .andExpect(jsonPath("$.facturaId").value(42))
            .andExpect(jsonPath("$.facturaNumero").value("F-42"))
            .andExpect(jsonPath("$.empresaNombre").value("Empresa Prueba"));

        mvc.perform(get(BASE + "/clave/{clave}", "inexistente"))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /factura/{facturaId}: 200 con lista ordenada para múltiples comprobantes y 200 [] sin comprobantes")
    void obtenerPorFactura() throws Exception {
        ComprobanteElectronicoDTO reemitido = dto(20L, 99L, "clave-reemitido", EstadoComprobante.ACEPTADO,
            LocalDateTime.of(2026, 3, 12, 10, 0));
        ComprobanteElectronicoDTO rechazado = dto(15L, 99L, "clave-rechazado", EstadoComprobante.RECHAZADO,
            LocalDateTime.of(2026, 3, 11, 10, 0));
        when(comprobanteService.obtenerPorFactura(99L)).thenReturn(List.of(reemitido, rechazado));
        when(comprobanteService.obtenerPorFactura(777L)).thenReturn(List.of());

        mvc.perform(get(BASE + "/factura/{facturaId}", 99L))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].id").value(20))
            .andExpect(jsonPath("$[0].claveNumerica").value("clave-reemitido"))
            .andExpect(jsonPath("$[1].id").value(15))
            .andExpect(jsonPath("$[1].claveNumerica").value("clave-rechazado"));

        mvc.perform(get(BASE + "/factura/{facturaId}", 777L))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("GET /empresa/{id} y /empresa/{id}/estado/{estado}: sin filtros no envía X-Total-Count; con filtros sí")
    void listarPorEmpresaYEstado() throws Exception {
        ComprobanteElectronicoDTO item = dto(1L, 5L, "clave-1", EstadoComprobante.ACEPTADO,
            LocalDateTime.of(2026, 3, 15, 9, 0));
        when(comprobanteService.listarPorEmpresa(1, 0, 20)).thenReturn(List.of(item));
        when(comprobanteService.listarPorEstado(1, EstadoComprobante.ACEPTADO, 0, 20)).thenReturn(List.of(item));
        when(comprobanteService.listarFiltrado(1, EstadoComprobante.ACEPTADO, true, AmbienteHacienda.SANDBOX, 0, 20))
            .thenReturn(new ComprobanteElectronicoService.PaginaComprobantes(List.of(item), 1L));

        mvc.perform(get(BASE + "/empresa/1"))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Total-Count", nullValue()))
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].claveNumerica").value("clave-1"));

        mvc.perform(get(BASE + "/empresa/1/estado/ACEPTADO"))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Total-Count", nullValue()))
            .andExpect(jsonPath("$", hasSize(1)));

        mvc.perform(get(BASE + "/empresa/1/estado/ACEPTADO")
                .param("vigente", "true")
                .param("ambiente", "SANDBOX"))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Total-Count", "1"))
            .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("GET /empresa/{id}/fechas y /estadisticas conservan el contrato JSON")
    void listarPorFechasYEstadisticas() throws Exception {
        LocalDateTime inicio = LocalDateTime.of(2026, 3, 1, 0, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 3, 31, 23, 59, 59);
        ComprobanteElectronicoDTO item = dto(2L, 8L, "clave-marzo", EstadoComprobante.ENVIADO,
            LocalDateTime.of(2026, 3, 15, 14, 30));
        when(comprobanteService.listarPorRangoFechas(1, inicio, fin, 0, 20)).thenReturn(List.of(item));
        when(comprobanteService.contarPorEstado(1, EstadoComprobante.GENERADO)).thenReturn(1L);
        when(comprobanteService.contarPorEstado(1, EstadoComprobante.FIRMADO)).thenReturn(2L);
        when(comprobanteService.contarPorEstado(1, EstadoComprobante.ENVIADO)).thenReturn(3L);
        when(comprobanteService.contarPorEstado(1, EstadoComprobante.PROCESANDO)).thenReturn(4L);
        when(comprobanteService.contarPorEstado(1, EstadoComprobante.ACEPTADO)).thenReturn(5L);
        when(comprobanteService.contarPorEstado(1, EstadoComprobante.RECHAZADO)).thenReturn(6L);
        when(comprobanteService.contarPorEstado(1, EstadoComprobante.ERROR)).thenReturn(7L);
        when(comprobanteService.contarPorEstado(1, EstadoComprobante.ANULADO)).thenReturn(8L);

        mvc.perform(get(BASE + "/empresa/1/fechas")
                .param("fechaInicio", "2026-03-01")
                .param("fechaFin", "2026-03-31"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].claveNumerica").value("clave-marzo"));

        mvc.perform(get(BASE + "/empresa/1/estadisticas"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.generados").value(1))
            .andExpect(jsonPath("$.firmados").value(2))
            .andExpect(jsonPath("$.enviados").value(3))
            .andExpect(jsonPath("$.procesando").value(4))
            .andExpect(jsonPath("$.aceptados").value(5))
            .andExpect(jsonPath("$.rechazados").value(6))
            .andExpect(jsonPath("$.errores").value(7))
            .andExpect(jsonPath("$.anulados").value(8));
    }

    @Test
    @DisplayName("GET /exportar/excel y /exportar/pdf funcionan por rango de fechas y por estado sin truncar a 500")
    void exportaciones() throws Exception {
        LocalDateTime inicio = LocalDateTime.of(2026, 3, 1, 0, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 3, 31, 23, 59, 59);
        ComprobanteElectronicoDTO item = dto(3L, 9L, "clave-exp", EstadoComprobante.ACEPTADO,
            LocalDateTime.of(2026, 3, 20, 8, 0));
        when(comprobanteService.listarPorRangoFechas(1, inicio, fin, 0, 10000)).thenReturn(List.of(item));
        when(comprobanteService.listarPorEstado(1, EstadoComprobante.ACEPTADO, 0, 10000)).thenReturn(List.of(item, item));

        mvc.perform(get(BASE + "/exportar/excel")
                .param("fechaInicio", "2026-03-01")
                .param("fechaFin", "2026-03-31"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
            .andExpect(content().string(containsString("Comprobantes encontrados: 1")));

        mvc.perform(get(BASE + "/exportar/pdf")
                .param("estado", "ACEPTADO"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_PDF))
            .andExpect(content().string(containsString("Comprobantes encontrados: 2")));

        verify(comprobanteService).listarPorRangoFechas(1, inicio, fin, 0, 10000);
        verify(comprobanteService).listarPorEstado(1, EstadoComprobante.ACEPTADO, 0, 10000);
    }
}
