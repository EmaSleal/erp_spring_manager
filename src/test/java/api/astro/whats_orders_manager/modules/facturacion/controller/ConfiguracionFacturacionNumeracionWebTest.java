package api.astro.whats_orders_manager.modules.facturacion.controller;

import api.astro.whats_orders_manager.modules.facturacion.model.ConfiguracionFacturacion;
import api.astro.whats_orders_manager.modules.facturacion.repository.ConfiguracionFacturacionRepository;
import api.astro.whats_orders_manager.modules.facturacion.service.impl.ConfiguracionFacturacionServiceImpl;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import api.astro.whats_orders_manager.shared.secuencia.SecuenciaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-077 criterio 4: API REST de configuración de facturación con el controlador y servicio reales y SecuenciaService
 * en memoria. Verifica que GET y preview-numero reflejan la secuencia real y que PUT devuelve 409 CONFLICT con
 * mensaje claro al intentar retroceder numeroInicial o numeroActual.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-077 — /api/configuracion/facturacion: secuencia y protección 409")
class ConfiguracionFacturacionNumeracionWebTest {

    private static final String URL = "/api/configuracion/facturacion";

    @Mock
    private ConfiguracionFacturacionRepository repositorio;

    private MockMvc mockMvc;

    @BeforeEach
    void preparar() {
        SecuenciaService secuencia = SecuenciaService.enMemoria();
        secuencia.adelantarA(NumeracionDocumentos.TIPO_FACTURA_INTERNA, NumeracionDocumentos.ANIO_CONTINUO, 40);

        ConfiguracionFacturacionServiceImpl service = new ConfiguracionFacturacionServiceImpl();
        ReflectionTestUtils.setField(service, "configuracionRepository", repositorio);
        ReflectionTestUtils.setField(service, "secuenciaService", secuencia);

        ConfiguracionFacturacionRestController controller = new ConfiguracionFacturacionRestController();
        ReflectionTestUtils.setField(controller, "configuracionFacturacionService", service);

        ConfiguracionFacturacion existente = new ConfiguracionFacturacion();
        existente.setId(1);
        existente.setSerieFactura("FA");
        existente.setNumeroInicial(1);
        existente.setNumeroActual(1); // intencionalmente desactualizado: manda la secuencia (40 → próximo 41)
        existente.setFormatoNumero("{serie}-{numero}");
        existente.setMoneda("CRC");
        existente.setSimboloMoneda("₡");
        existente.setDecimales(2);
        existente.setPdfRtsTitulo("Factura RTS");
        existente.setActivo(true);

        lenient().when(repositorio.findConfiguracionActiva()).thenReturn(Optional.of(existente));
        lenient().when(repositorio.findById(1)).thenReturn(Optional.of(existente));
        lenient().when(repositorio.save(any(ConfiguracionFacturacion.class))).thenAnswer(i -> i.getArgument(0));

        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private static String cuerpo(int numeroInicial, int numeroActual) {
        return "{\"id\":1,\"serieFactura\":\"FA\",\"numeroInicial\":" + numeroInicial
                + ",\"numeroActual\":" + numeroActual + ",\"moneda\":\"CRC\",\"simboloMoneda\":\"₡\","
                + "\"decimales\":2,\"formatoNumero\":\"{serie}-{numero}\",\"activo\":true,"
                + "\"pdfRtsTitulo\":\"Factura RTS\",\"pdfRtsLeyenda\":null}";
    }

    @Test
    @DisplayName("GET configuración y preview muestran el próximo número real de la secuencia (41 / FA-00041)")
    void getYPreviewMuestranSecuencia() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.numeroActual").value(41));

        mockMvc.perform(get(URL + "/preview-numero"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preview").value("FA-00041"));
    }

    @Test
    @DisplayName("PUT con numeroActual <= último emitido responde 409 CONFLICT con mensaje claro y no guarda")
    void putRetrocederNumeroActualResponde409() throws Exception {
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpo(1, 40)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("40")))
                .andExpect(jsonPath("$.message", containsString("41")));

        verify(repositorio, never()).save(any());
    }

    @Test
    @DisplayName("PUT cambiando numeroInicial a un valor <= último emitido responde 409 CONFLICT y no guarda")
    void putRetrocederNumeroInicialResponde409() throws Exception {
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpo(10, 41)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message", containsString("número inicial")))
                .andExpect(jsonPath("$.message", containsString("40")));

        verify(repositorio, never()).save(any());
    }

    @Test
    @DisplayName("PUT adelantando numeroActual responde 200 y el preview refleja el nuevo consecutivo")
    void putAdelantarNumeroActualResponde200() throws Exception {
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpo(1, 100)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get(URL + "/preview-numero"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preview").value("FA-00100"));
    }
}
