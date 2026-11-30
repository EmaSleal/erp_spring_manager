package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.d105.controller.D105ViewController;
import api.astro.whats_orders_manager.modules.d105.service.D105CalculoService;
import api.astro.whats_orders_manager.modules.d105.service.D105Conciliacion;
import api.astro.whats_orders_manager.modules.d105.service.D105ConciliacionService;
import api.astro.whats_orders_manager.modules.d105.service.D105ExportService;
import api.astro.whats_orders_manager.modules.d105.service.D105Periodo;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado;
import api.astro.whats_orders_manager.modules.d105.service.ParametrosRtsNoDefinidosException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** T-070 criterios 10 y 15: parámetros del rango, aviso sin parámetros, exportaciones y permiso. MockMvc autónomo. */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-070 — D105ViewController")
class D105ViewControllerTest {

    private static final ZoneId CR = ZoneId.of("America/Costa_Rica");

    @Mock private D105CalculoService calculo;
    @Mock private D105ConciliacionService conciliacion;

    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(Instant.parse("2027-05-10T18:00:00Z"), CR);
        D105ViewController c = new D105ViewController(calculo, conciliacion, new D105ExportService(), reloj);
        mvc = MockMvcBuilders.standaloneSetup(c).setViewResolvers((nombre, locale) -> (m, rq, rs) -> { }).build();
    }

    @Test
    @DisplayName("sin parámetros calcula el trimestre de hoy según el reloj de la aplicación")
    void trimestreActual() throws Exception {
        D105Resultado r = D105Fixtures.completo();
        when(calculo.calcular(LocalDate.of(2027, 4, 1), LocalDate.of(2027, 6, 30))).thenReturn(r);
        when(conciliacion.conciliar(r)).thenReturn(new D105Conciliacion(true, List.of(), List.of(), r.totalComputable(),
            r.totalComputable(), java.math.BigDecimal.ZERO, List.of()));

        mvc.perform(get("/contabilidad/d105")).andExpect(status().isOk()).andExpect(view().name("modules/contabilidad/d105"))
            .andExpect(model().attributeExists("resultado", "conciliacion"))
            .andExpect(model().attribute("periodo", D105Periodo.resolver(null, null, null, null, LocalDate.of(2027, 5, 10))));
    }

    @Test
    @DisplayName("el modo mensual usa el mismo servicio con el rango de un mes")
    void mensual() throws Exception {
        D105Resultado r = D105Fixtures.completo();
        when(calculo.calcular(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28))).thenReturn(r);
        when(conciliacion.conciliar(r)).thenReturn(null);

        mvc.perform(get("/contabilidad/d105").param("modo", "mensual").param("anio", "2027").param("mes", "2"))
            .andExpect(status().isOk()).andExpect(model().attributeExists("resultado"));
        verify(calculo).calcular(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28));
    }

    @Test
    @DisplayName("sin tramo de parámetros la página avisa que faltan y no trae cifras")
    void sinParametros() throws Exception {
        when(calculo.calcular(any(), any())).thenThrow(new ParametrosRtsNoDefinidosException(LocalDate.of(2027, 6, 30)));

        mvc.perform(get("/contabilidad/d105")).andExpect(status().isOk())
            .andExpect(model().attribute("parametrosFaltantes", true))
            .andExpect(model().attributeDoesNotExist("resultado", "conciliacion"))
            .andExpect(model().attributeExists("mensajeParametros"));
    }

    @Test
    @DisplayName("un período inválido muestra el error y cae al trimestre actual")
    void periodoInvalido() throws Exception {
        when(calculo.calcular(any(), any())).thenThrow(new ParametrosRtsNoDefinidosException(LocalDate.of(2027, 6, 30)));
        mvc.perform(get("/contabilidad/d105").param("modo", "mensual").param("mes", "13")).andExpect(status().isOk())
            .andExpect(model().attributeExists("errorPeriodo"));
    }

    @Test
    @DisplayName("exporta Excel, CSV y PDF con el tipo de contenido y nombre de archivo del período")
    void exportaciones() throws Exception {
        D105Resultado r = D105Fixtures.completo();
        when(calculo.calcular(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31))).thenReturn(r);

        mvc.perform(get("/contabilidad/d105/exportar/excel").param("modo", "trimestral").param("anio", "2027").param("trimestre", "1"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("d105-2027-T1.xlsx")));
        mvc.perform(get("/contabilidad/d105/exportar/csv").param("anio", "2027").param("trimestre", "1")).andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("text/csv"))
            .andExpect(content().string(org.hamcrest.Matchers.startsWith("TIPO,FECHA_COMPROBANTE")));
        mvc.perform(get("/contabilidad/d105/exportar/pdf").param("anio", "2027").param("trimestre", "1")).andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"));
        mvc.perform(get("/contabilidad/d105/exportar/xml").param("anio", "2027").param("trimestre", "1")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("exportar sin parámetros del D-105 responde 409 y un período inválido 400")
    void exportarErrores() throws Exception {
        when(calculo.calcular(any(), any())).thenThrow(new ParametrosRtsNoDefinidosException(LocalDate.of(2027, 6, 30)));
        mvc.perform(get("/contabilidad/d105/exportar/csv")).andExpect(status().isConflict());
        mvc.perform(get("/contabilidad/d105/exportar/csv").param("trimestre", "9")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("la vista y las exportaciones exigen REPORTE_D105_VER")
    void permiso() throws Exception {
        for (String metodo : List.of("ver", "exportar")) {
            var m = java.util.Arrays.stream(D105ViewController.class.getDeclaredMethods()).filter(x -> x.getName().equals(metodo)).findFirst().orElseThrow();
            assertThat(m.getAnnotation(PreAuthorize.class).value()).contains("REPORTE_D105_VER");
        }
    }
}
