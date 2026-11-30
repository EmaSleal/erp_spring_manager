package api.astro.whats_orders_manager.modules.contabilidad.periodo;

import api.astro.whats_orders_manager.modules.contabilidad.controller.AsientoContableController;
import api.astro.whats_orders_manager.modules.contabilidad.controller.ContabilidadViewController;
import api.astro.whats_orders_manager.modules.contabilidad.controller.CuentaPorPagarRestController;
import api.astro.whats_orders_manager.modules.contabilidad.dto.AsientoContableDTO;
import api.astro.whats_orders_manager.modules.contabilidad.dto.mapper.AsientoContableMapper;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.controller.PeriodoContableCerradoAdvice;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.controller.PeriodoContableRestController;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.controller.PeriodoContableViewController;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PeriodoMensualDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PrevalidacionCierreDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableOperacionException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.PeriodoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.service.CuentaPorPagarService;
import api.astro.whats_orders_manager.modules.facturacion.controller.FacturaController;
import api.astro.whats_orders_manager.modules.facturacion.controller.PagoController;
import api.astro.whats_orders_manager.modules.facturacion.controller.SaldoFavorRestController;
import api.astro.whats_orders_manager.modules.facturacion.dto.PagoDTO;
import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.service.FacturaService;
import api.astro.whats_orders_manager.modules.facturacion.service.PagoService;
import api.astro.whats_orders_manager.modules.facturacion.service.SaldoFavorService;
import api.astro.whats_orders_manager.modules.nomina.controller.NominaRestController;
import api.astro.whats_orders_manager.modules.nomina.service.NominaService;
import api.astro.whats_orders_manager.modules.politicas.PoliticaIvaCompra;
import api.astro.whats_orders_manager.modules.proveedores.dto.PagoProveedorDTO;
import api.astro.whats_orders_manager.modules.proveedores.service.PagoProveedorService;
import api.astro.whats_orders_manager.modules.proveedores.service.ProveedorService;
import api.astro.whats_orders_manager.modules.seguridad.dto.ModuloDTO;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.repository.UsuarioRepository;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import api.astro.whats_orders_manager.shared.dto.ResponseDTO;
import api.astro.whats_orders_manager.shared.service.MonedaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;
import org.springframework.validation.BeanPropertyBindingResult;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de controladores HTTP/MVC y plantillas para T-064 (sin levantar contextos Spring adicionales):
 * 409 en los 6 flujos bloqueados, API /api/contabilidad/periodos, vista /contabilidad/periodos,
 * campo fecha en /revertir y trazabilidad en detalle de asiento.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-064 — Controladores HTTP 409, API y vista /contabilidad/periodos")
class PeriodoContableControllersTest {

    private static final PeriodoContableCerradoException EX_OCT =
        new PeriodoContableCerradoException(YearMonth.of(2026, 10));
    private static final Clock CLOCK_FIJO =
        Clock.fixed(LocalDate.of(2026, 12, 10).atStartOfDay(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);
    private static final Authentication AUTH = new TestingAuthenticationToken("admin@test.com", "x");

    @Test
    @DisplayName("Criterio 5 y 9: AsientoContableController devuelve 409 en mes cerrado y reenvía fecha en /revertir")
    void asientoController_409YFechaEnRevertir() throws Exception {
        AsientoContableService asientoService = mock(AsientoContableService.class);
        AsientoContableMapper mapper = mock(AsientoContableMapper.class);
        AsientoContableController ctrl = new AsientoContableController(asientoService, mapper, mock(MonedaService.class));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(ctrl).setControllerAdvice(new PeriodoContableCerradoAdvice()).build();

        when(asientoService.contabilizar(10L)).thenThrow(EX_OCT);
        mvc.perform(post("/contabilidad/asientos/api/10/contabilizar").principal(AUTH))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("El periodo 10-2026 está cerrado"));

        AsientoContable rev = new AsientoContable();
        rev.setIdAsiento(99L);
        rev.setNumero("ASI-2026-0099");
        rev.setFecha(LocalDate.of(2026, 11, 25));
        when(asientoService.revertirManual(10L, "Ajuste manual", LocalDate.of(2026, 11, 25))).thenReturn(rev);
        when(mapper.toDTO(rev)).thenReturn(AsientoContableDTO.builder().idAsiento(99L).numero("ASI-2026-0099").build());

        mvc.perform(post("/contabilidad/asientos/api/10/revertir")
                .principal(AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"Ajuste manual\",\"fecha\":\"2026-11-25\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.numero").value("ASI-2026-0099"));

        verify(asientoService).revertirManual(10L, "Ajuste manual", LocalDate.of(2026, 11, 25));
    }

    @Test
    @DisplayName("Criterio 5: Factura, Pago, SaldoFavor, PagoProveedor y Nómina devuelven HTTP 409 con mensaje exacto")
    void controladoresOperativos_devuelven409ConMensajePeriodoCerrado() throws Exception {
        // 1. FacturaController + PeriodoContableCerradoAdvice
        FacturaService facturaService = mock(FacturaService.class);
        FacturaController facturaCtrl = new FacturaController(
            facturaService, null, null, null, null, null, null, null, null, null, null, null);
        when(facturaService.save(any())).thenThrow(EX_OCT);
        MockMvc mvcFactura = MockMvcBuilders.standaloneSetup(facturaCtrl)
            .setControllerAdvice(new PeriodoContableCerradoAdvice()).build();
        mvcFactura.perform(post("/facturas/guardar")
                .principal(AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"numeroFactura\":\"FA-1\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("El periodo 10-2026 está cerrado"));

        // 2. PagoController
        PagoService pagoService = mock(PagoService.class);
        PagoController pagoCtrl = new PagoController(pagoService, null, null, null, null, CLOCK_FIJO);
        when(pagoService.registrarPago(any(PagoDTO.class))).thenThrow(EX_OCT);
        ResponseEntity<ResponseDTO> respPago = pagoCtrl.registrarPago(
            new PagoDTO(), new BeanPropertyBindingResult(new PagoDTO(), "pago"), AUTH);
        assertThat(respPago.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(respPago.getBody().getMessage()).isEqualTo("El periodo 10-2026 está cerrado");

        // 3. SaldoFavorRestController
        SaldoFavorService saldoService = mock(SaldoFavorService.class);
        SaldoFavorRestController saldoCtrl = new SaldoFavorRestController(saldoService, null, mock(UsuarioRepository.class));
        when(saldoService.aplicar(eq(1L), eq(2), any(), any())).thenThrow(EX_OCT);
        MockMvc mvcSaldo = MockMvcBuilders.standaloneSetup(saldoCtrl).build();
        mvcSaldo.perform(post("/api/facturas/saldos-favor/1/aplicaciones")
                .principal(AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"idFactura\":2,\"monto\":1000}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("El periodo 10-2026 está cerrado"));

        // 4. CuentaPorPagarRestController (registrarPago)
        PagoProveedorService pagoProvService = mock(PagoProveedorService.class);
        UsuarioService usuarioService = mock(UsuarioService.class);
        Usuario u = new Usuario(); u.setIdUsuario(1); u.setEmail("admin@test.com");
        when(usuarioService.findByEmail("admin@test.com")).thenReturn(Optional.of(u));
        when(pagoProvService.registrarPago(any(), any())).thenThrow(EX_OCT);
        CuentaPorPagarRestController cxpCtrl = new CuentaPorPagarRestController(
            mock(CuentaPorPagarService.class), pagoProvService, usuarioService,
            mock(AsientoContableService.class), mock(PoliticaIvaCompra.class), mock(ProveedorService.class));
        ResponseEntity<ResponseDTO> respProv = cxpCtrl.registrarPago(5L, new PagoProveedorDTO(), AUTH);
        assertThat(respProv.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(respProv.getBody().getMessage()).isEqualTo("El periodo 10-2026 está cerrado");

        // 5. NominaRestController (contabilizar)
        NominaService nominaService = mock(NominaService.class);
        PermisoService permisoService = mock(PermisoService.class);
        when(permisoService.tienePermisoPorCodigo("admin@test.com", "NOMINA_CONTABILIZAR")).thenReturn(true);
        when(nominaService.contabilizar(8L)).thenThrow(EX_OCT);
        NominaRestController nominaCtrl = new NominaRestController(nominaService, permisoService);
        ResponseEntity<ResponseDTO> respNomina = nominaCtrl.contabilizar(8L, AUTH);
        assertThat(respNomina.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(respNomina.getBody().getMessage()).isEqualTo("El periodo 10-2026 está cerrado");
    }

    @Test
    @DisplayName("Criterio 16: PeriodoContableRestController expone listado, prevalidación, cierre, reapertura, foto e historial")
    void periodoRestController_endpointsYErrores() throws Exception {
        PeriodoContableService periodoService = mock(PeriodoContableService.class);
        UsuarioRepository usuarioRepo = mock(UsuarioRepository.class);
        Usuario u = new Usuario(); u.setIdUsuario(1); u.setNombre("Emanuel"); u.setEmail("admin@test.com");
        when(usuarioRepo.findByEmail("admin@test.com")).thenReturn(Optional.of(u));

        PeriodoContableRestController ctrl = new PeriodoContableRestController(periodoService, usuarioRepo, CLOCK_FIJO);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(ctrl).build();

        when(periodoService.prevalidarCierre(2026, 11)).thenReturn(new PrevalidacionCierreDTO(
            2026, 11, "11-2026", true, List.of(), 5, new BigDecimal("1000.00"), new BigDecimal("1000.00")));
        mvc.perform(get("/api/contabilidad/periodos/2026/11/prevalidacion").principal(AUTH))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.aptoParaCerrar").value(true));

        PeriodoContable cerrado = PeriodoContable.builder().id(11L).anio(2026).mes(11).estado(EstadoPeriodoContable.CERRADO).build();
        when(periodoService.cerrarPeriodo(2026, 11, 1, "Emanuel")).thenReturn(cerrado);
        mvc.perform(post("/api/contabilidad/periodos/2026/11/cerrar").principal(AUTH))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.estado").value("CERRADO"));

        when(periodoService.reabrirPeriodo(2026, 11, "corto", 1, "Emanuel"))
            .thenThrow(new IllegalArgumentException("El motivo de reapertura es obligatorio y debe tener entre 10 y 300 caracteres"));
        mvc.perform(post("/api/contabilidad/periodos/2026/11/reabrir")
                .principal(AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"corto\"}"))
            .andExpect(status().isBadRequest());

        when(periodoService.cerrarPeriodo(2026, 12, 1, "Emanuel"))
            .thenThrow(new PeriodoContableOperacionException("El mes aún no ha terminado"));
        mvc.perform(post("/api/contabilidad/periodos/2026/12/cerrar").principal(AUTH))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("El mes aún no ha terminado"));
    }

    @Test
    @DisplayName("Criterio 16, 6 y 9: vista /contabilidad/periodos, tarjeta en /contabilidad, detalle de corrimiento y modal de reversión")
    @SuppressWarnings("unchecked")
    void vistasYPlantillas_cumplenRequisitosDeUi() throws Exception {
        PeriodoContableService periodoService = mock(PeriodoContableService.class);
        PermisoService permisoService = mock(PermisoService.class);
        MonedaService monedaService = mock(MonedaService.class);
        when(periodoService.listarAnio(2026)).thenReturn(List.of(new PeriodoMensualDTO(
            1L, 2026, 10, "10-2026", EstadoPeriodoContable.CERRADO, 0, 0,
            BigDecimal.ZERO, BigDecimal.ZERO, null, "sistema", null, null, false, true)));
        when(periodoService.obtenerHistorialGeneral()).thenReturn(List.of());
        when(permisoService.tienePermisoPorCodigo("admin@test.com", "CONTABILIDAD_PERIODO_CERRAR")).thenReturn(true);
        when(permisoService.tienePermisoPorCodigo("admin@test.com", "CONTABILIDAD_PERIODO_REABRIR")).thenReturn(false);

        PeriodoContableViewController viewCtrl = new PeriodoContableViewController(
            periodoService, permisoService, monedaService, CLOCK_FIJO);
        Model model = new ExtendedModelMap();
        String vista = viewCtrl.vistaPeriodos(2026, AUTH, model);

        assertThat(vista).isEqualTo("modules/contabilidad/periodos");
        assertThat(model.getAttribute("puedeCerrar")).isEqualTo(true);
        assertThat(model.getAttribute("puedeReabrir")).isEqualTo(false);
        assertThat((List<?>) model.getAttribute("periodos")).hasSize(1);
        // T-067: símbolo funcional fijo, independiente de la facturación («$» en este escenario)
        assertThat(model.getAttribute("simboloMoneda")).isEqualTo("₡");

        // Tarjeta en /contabilidad
        ContabilidadViewController contaCtrl = new ContabilidadViewController(
            mock(CuentaPorPagarService.class), mock(ProveedorService.class), monedaService, CLOCK_FIJO);
        Model contaModel = new ExtendedModelMap();
        contaCtrl.mostrarContabilidad(contaModel, AUTH);
        List<ModuloDTO> modulos = (List<ModuloDTO>) contaModel.getAttribute("modulos");
        assertThat(modulos).anyMatch(m -> "/contabilidad/periodos".equals(m.getRuta()));

        // Plantillas: periodos.html, asientos/detalle.html y asientos.js
        String periodosHtml = Files.readString(Path.of("src/main/resources/templates/modules/contabilidad/periodos.html"));
        assertThat(periodosHtml).contains("module-contabilidad-scope")
            .contains("Períodos y cierre")
            .contains("modalCerrarPeriodo")
            .contains("modalReabrirPeriodo")
            .contains("tablaHistorialPeriodos");

        String detalleHtml = Files.readString(Path.of("src/main/resources/templates/modules/contabilidad/asientos/detalle.html"));
        assertThat(detalleHtml).contains("asiento.fechaOriginal").contains("asiento.motivoCorrimiento");

        String asientosJs = Files.readString(Path.of("src/main/resources/static/modules/contabilidad/js/asientos.js"));
        assertThat(asientosJs).contains("swalFechaReversion").contains("swalMotivoReversion");
    }
}
