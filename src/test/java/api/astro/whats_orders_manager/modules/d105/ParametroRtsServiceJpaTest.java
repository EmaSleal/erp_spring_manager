package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.d105.dto.ParametroRtsDTO;
import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import api.astro.whats_orders_manager.modules.d105.model.RedondeoRts;
import api.astro.whats_orders_manager.modules.d105.model.DeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.EstadoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.TipoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.repository.DeclaracionRtsRepository;
import api.astro.whats_orders_manager.modules.d105.repository.ParametroRtsRepository;
import api.astro.whats_orders_manager.modules.d105.service.ParametroRtsService;
import api.astro.whats_orders_manager.modules.d105.service.ParametrosRtsNoDefinidosException;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** T-070 (ADR-075, criterios 2 y 3): reglas de escritura de los parámetros del D-105 por vigencia. Hoy es 2026-11-25 (Clock fijo). */
@DataJpaTest(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-only",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
@Import({ParametroRtsService.class, ParametroRtsServiceJpaTest.RelojFijo.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("T-070 — parámetros del D-105 por vigencia: reglas de escritura (H2)")
class ParametroRtsServiceJpaTest {

    static final LocalDate HOY = LocalDate.of(2026, 11, 25);
    static final LocalDate FUTURO = LocalDate.of(2027, 1, 1);

    @TestConfiguration
    static class RelojFijo {
        @Bean
        @Primary
        Clock clock() {
            return Clock.fixed(HOY.atTime(10, 0).atZone(ZoneId.of("America/Costa_Rica")).toInstant(), ZoneId.of("America/Costa_Rica"));
        }
    }

    @Autowired private ParametroRtsService service;
    @Autowired private ParametroRtsRepository repository;
    @Autowired private DeclaracionRtsRepository declaraciones;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @MockitoBean private UsuarioActividadService actividadService;

    private Usuario usuario;

    @BeforeEach
    void setUp() {
        usuario = mock(Usuario.class);
        when(usuario.getIdUsuario()).thenReturn(7);
        borrarTodo();
    }

    @AfterEach
    void limpiar() {
        borrarTodo();
    }

    private void borrarTodo() {
        jdbc.update("DELETE FROM declaracion_rts");
        jdbc.update("DELETE FROM parametro_rts_categoria");
        jdbc.update("DELETE FROM parametro_rts_cuenta");
        jdbc.update("DELETE FROM parametro_rts");
    }

    private static Map<CategoriaD105, BigDecimal> factores() {
        Map<CategoriaD105, BigDecimal> m = new EnumMap<>(CategoriaD105.class);
        m.put(CategoriaD105.CAT_13, new BigDecimal("0.020"));
        m.put(CategoriaD105.CAT_2, new BigDecimal("0.0033"));
        m.put(CategoriaD105.CAT_1, new BigDecimal("0.00125"));
        m.put(CategoriaD105.CAT_4, new BigDecimal("0.001"));
        m.put(CategoriaD105.EXENTAS, BigDecimal.ZERO);
        m.put(CategoriaD105.PROVEEDOR_RTS, BigDecimal.ZERO);
        return m;
    }

    private static ParametroRtsDTO dto(LocalDate desde) {
        return new ParametroRtsDTO(desde, new BigDecimal("0.010"), true, List.of("5.3.01"), factores(), "prueba", null,
            RedondeoRts.COLONES);
    }

    @Test
    @DisplayName("crea un tramo con sus seis factores y cuentas, y lo audita")
    void crea() {
        ParametroRts t = service.crear(dto(FUTURO), usuario);
        ParametroRts leido = service.vigenteEn(FUTURO);
        assertThat(leido.getId()).isEqualTo(t.getId());
        assertThat(leido.isBaseConIva()).isTrue();
        assertThat(leido.getRedondeo()).isEqualTo(RedondeoRts.COLONES);
        assertThat(leido.factorDe(CategoriaD105.CAT_1)).isEqualByComparingTo("0.00125");
        assertThat(leido.codigosCuentas()).containsExactly("5.3.01");
        verify(actividadService).registrarActividad(eq(7), eq("PARAMETRO_RTS_CREADO"), any(), eq("ParametroRts"), eq(t.getId().intValue()));
    }

    @Test
    @DisplayName("un factor con más de 6 decimales o de 10000 o más se rechaza; 6 decimales (y ceros sobrantes) se aceptan")
    void factoresFueraDeLaPrecisionDeLaColumna() {
        ParametroRtsDTO masDecimales = dto(FUTURO);
        masDecimales.getFactores().put(CategoriaD105.CAT_2, new java.math.BigDecimal("0.0033001"));
        assertThatThrownBy(() -> service.crear(masDecimales, usuario)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("6 decimales");
        ParametroRtsDTO enorme = dto(FUTURO);
        enorme.getFactores().put(CategoriaD105.CAT_1, new java.math.BigDecimal("10000"));
        assertThatThrownBy(() -> service.crear(enorme, usuario)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("menor que 10000");
        ParametroRtsDTO renta = dto(FUTURO);
        renta.setFactorRenta(new java.math.BigDecimal("0.0100001"));
        assertThatThrownBy(() -> service.crear(renta, usuario)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("renta");
        ParametroRtsDTO ok = dto(FUTURO);
        ok.getFactores().put(CategoriaD105.CAT_2, new java.math.BigDecimal("0.003300000"));
        ok.setFactorRenta(new java.math.BigDecimal("0.010001"));
        assertThat(service.crear(ok, usuario).getId()).isNotNull();
    }

    @Test
    @DisplayName("sin tramo para la fecha: error explícito, sin valores supuestos")
    void sinTramo() {
        service.crear(dto(FUTURO), usuario);
        assertThatThrownBy(() -> service.vigenteEn(FUTURO.minusDays(1))).isInstanceOf(ParametrosRtsNoDefinidosException.class)
            .hasMessageContaining("Faltan los parámetros del D-105");
    }

    @Test
    @DisplayName("un tramo que ya empezó no se edita")
    void pasadoNoSeEdita() {
        ParametroRts pasado = service.crear(dto(LocalDate.of(2026, 1, 1)), usuario);
        assertThatThrownBy(() -> service.corregir(pasado.getId(), dto(FUTURO), usuario))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("ya empezó");
        ParametroRts hoy = service.crear(dto(HOY), usuario);
        assertThatThrownBy(() -> service.corregir(hoy.getId(), dto(FUTURO), usuario)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("un tramo que ya empezó no se borra")
    void pasadoNoSeBorra() {
        ParametroRts pasado = service.crear(dto(LocalDate.of(2026, 1, 1)), usuario);
        assertThatThrownBy(() -> service.eliminar(pasado.getId(), usuario)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("ya empezó");
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("un tramo futuro se corrige y se borra")
    void futuroSeEditaYSeBorra() {
        ParametroRts t = service.crear(dto(FUTURO), usuario);
        ParametroRtsDTO nuevo = dto(FUTURO.plusDays(1));
        nuevo.setFactorRenta(new BigDecimal("0.015"));
        nuevo.setCuentas(List.of("5.3.01", "5.3.02"));
        ParametroRts c = service.corregir(t.getId(), nuevo, usuario);
        assertThat(c.getVigenteDesde()).isEqualTo(FUTURO.plusDays(1));
        assertThat(service.vigenteEn(FUTURO.plusDays(1)).codigosCuentas()).containsExactly("5.3.01", "5.3.02");
        assertThat(repository.count()).isEqualTo(1);
        service.eliminar(t.getId(), usuario);
        assertThat(repository.count()).isZero();
        assertThatThrownBy(() -> service.eliminar(t.getId(), usuario)).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    @DisplayName("vigente_desde duplicado se rechaza (no hay solapes) al crear y al corregir")
    void fechaDuplicada() {
        service.crear(dto(FUTURO), usuario);
        assertThatThrownBy(() -> service.crear(dto(FUTURO), usuario)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("solapes");
        ParametroRts otro = service.crear(dto(FUTURO.plusMonths(3)), usuario);
        assertThatThrownBy(() -> service.corregir(otro.getId(), dto(FUTURO), usuario)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("falta el factor de una categoría: se rechaza nombrándola")
    void categoriaFaltante() {
        for (CategoriaD105 c : CategoriaD105.values()) {
            ParametroRtsDTO d = dto(FUTURO);
            Map<CategoriaD105, BigDecimal> f = factores();
            f.remove(c);
            d.setFactores(f);
            assertThatThrownBy(() -> service.crear(d, usuario)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(c.name());
        }
        assertThat(repository.count()).isZero();
    }

    @Test
    @DisplayName("sin base_con_iva se rechaza (no hay valor por defecto)")
    void baseConIvaObligatoria() {
        ParametroRtsDTO d = dto(FUTURO);
        d.setBaseConIva(null);
        assertThatThrownBy(() -> service.crear(d, usuario)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("base");
    }

    @Test
    @DisplayName("T-072: sin redondeo se rechaza al crear y al corregir (no hay valor por defecto); la corrección lo cambia")
    void redondeoObligatorio() {
        ParametroRtsDTO d = dto(FUTURO);
        d.setRedondeo(null);
        assertThatThrownBy(() -> service.crear(d, usuario)).isInstanceOf(IllegalArgumentException.class)
            .hasMessage(ParametroRtsService.MSG_REDONDEO);
        ParametroRts t = service.crear(dto(FUTURO), usuario);
        assertThatThrownBy(() -> service.corregir(t.getId(), d, usuario)).isInstanceOf(IllegalArgumentException.class)
            .hasMessage(ParametroRtsService.MSG_REDONDEO);
        ParametroRtsDTO centimos = dto(FUTURO);
        centimos.setRedondeo(RedondeoRts.CENTIMOS);
        service.corregir(t.getId(), centimos, usuario);
        assertThat(service.vigenteEn(FUTURO).getRedondeo()).isEqualTo(RedondeoRts.CENTIMOS);
    }

    @Test
    @DisplayName("exige al menos una cuenta, factor de renta no negativo y nota de hasta 500")
    void otrasValidaciones() {
        ParametroRtsDTO sinCuentas = dto(FUTURO);
        sinCuentas.setCuentas(List.of(" "));
        assertThatThrownBy(() -> service.crear(sinCuentas, usuario)).isInstanceOf(IllegalArgumentException.class);
        ParametroRtsDTO renta = dto(FUTURO);
        renta.setFactorRenta(new BigDecimal("-0.01"));
        assertThatThrownBy(() -> service.crear(renta, usuario)).isInstanceOf(IllegalArgumentException.class);
        ParametroRtsDTO nota = dto(FUTURO);
        nota.setNota("x".repeat(501));
        assertThatThrownBy(() -> service.crear(nota, usuario)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("500");
    }

    @Test
    @DisplayName("factor de EXENTAS, 4 % o PROVEEDOR_RTS igual al de 13 % se rechaza sin confirmación")
    void igualCat13SinConfirmar() {
        for (CategoriaD105 c : List.of(CategoriaD105.EXENTAS, CategoriaD105.CAT_4, CategoriaD105.PROVEEDOR_RTS)) {
            ParametroRtsDTO d = dto(FUTURO);
            Map<CategoriaD105, BigDecimal> f = factores();
            f.put(c, new BigDecimal("0.02000"));
            d.setFactores(f);
            assertThatThrownBy(() -> service.crear(d, usuario)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(c.name()).hasMessageContaining("13");
            d.setConfirmarFactorIgualCat13(false);
            assertThatThrownBy(() -> service.crear(d, usuario)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(repository.count()).isZero();
    }

    @Test
    @DisplayName("con confirmación explícita se guarda y la nota registra la confirmación")
    void igualCat13Confirmado() {
        ParametroRtsDTO d = dto(FUTURO);
        Map<CategoriaD105, BigDecimal> f = factores();
        f.put(CategoriaD105.EXENTAS, new BigDecimal("0.020"));
        d.setFactores(f);
        d.setConfirmarFactorIgualCat13(true);
        ParametroRts t = service.crear(d, usuario);
        assertThat(t.getNota()).startsWith("prueba").contains("Confirmado: el factor de EXENTAS es igual al de 13 %.")
            .doesNotContain("CAT_4");
        // corregir con la nota ya confirmada no duplica la frase
        d.setNota(t.getNota());
        ParametroRts c = service.corregir(t.getId(), d, usuario);
        assertThat(c.getNota().split("Confirmado").length).isEqualTo(2);
    }

    @Test
    @DisplayName("la nota con las confirmaciones agregadas también respeta los 500 caracteres")
    void notaConConfirmacionLargo() {
        ParametroRtsDTO d = dto(FUTURO);
        Map<CategoriaD105, BigDecimal> f = factores();
        f.put(CategoriaD105.EXENTAS, new BigDecimal("0.020"));
        d.setFactores(f);
        d.setConfirmarFactorIgualCat13(true);
        d.setNota("x".repeat(490));
        assertThatThrownBy(() -> service.crear(d, usuario)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("500");
    }

    @Test
    @DisplayName("historial: marca vigente, próximo y editable")
    void historial() {
        service.crear(dto(LocalDate.of(2026, 1, 1)), usuario);
        service.crear(dto(FUTURO), usuario);
        var h = service.historial();
        assertThat(h).hasSize(2);
        assertThat(h.get(0).vigente()).isTrue();
        assertThat(h.get(0).editable()).isFalse();
        assertThat(h.get(1).proximo()).isTrue();
        assertThat(h.get(1).editable()).isTrue();
        assertThat(service.empiezaTramoEn(LocalDate.of(2026, 10, 1), LocalDate.of(2027, 1, 1))).isTrue();
        assertThat(service.empiezaTramoEn(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31))).isFalse();
    }

    // ── T-073 (P-145): trimestres presentados ────────────────────────────────

    private void declaracion(int anio, int trimestre, EstadoDeclaracionRts estado, Long tramoId) {
        declaraciones.saveAndFlush(DeclaracionRts.builder().anio(anio).trimestre(trimestre).tipo(TipoDeclaracionRts.ORIGINAL)
            .estado(estado).parametroRtsId(tramoId).redondeo(RedondeoRts.COLONES).totalComputable(new BigDecimal("1000.00"))
            .cuotaIva(new BigDecimal("20.00")).renta(new BigDecimal("10.00")).cuotaTotal(new BigDecimal("30.00"))
            .fechaCalculo(HOY.atStartOfDay()).build());
    }

    @Test
    @DisplayName("T-073 P-145: crear un tramo que cambia el aplicado a un trimestre PRESENTADO o PAGADO se rechaza nombrando el trimestre")
    void crearQueAfectaPresentadoOPagado() {
        ParametroRts base = service.crear(dto(LocalDate.of(2026, 1, 1)), usuario);
        declaracion(2026, 3, EstadoDeclaracionRts.PRESENTADA, base.getId());
        assertThatThrownBy(() -> service.crear(dto(LocalDate.of(2026, 8, 1)), usuario))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("El tramo cambiaría los parámetros del trimestre 2026-T3, ya presentado; registre una rectificativa");
        assertThat(repository.count()).isEqualTo(1);

        jdbc.update("UPDATE declaracion_rts SET estado = 'PAGADA'");
        assertThatThrownBy(() -> service.crear(dto(LocalDate.of(2026, 9, 30)), usuario))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("2026-T3").hasMessageContaining("rectificativa");

        // Un tramo que empieza después del último día del trimestre no lo cambia.
        assertThat(service.crear(dto(LocalDate.of(2026, 10, 1)), usuario).getId()).isNotNull();
        assertThat(service.crear(dto(FUTURO), usuario).getId()).isNotNull();
    }

    @Test
    @DisplayName("T-073 P-145: corregir un tramo hacia un inicio que lo aplica a un trimestre presentado se rechaza; hacia otro futuro se permite")
    void corregirQueAfectaPresentado() {
        ParametroRts base = service.crear(dto(LocalDate.of(2026, 1, 1)), usuario);
        ParametroRts futuro = service.crear(dto(FUTURO), usuario);
        declaracion(2026, 3, EstadoDeclaracionRts.PRESENTADA, base.getId());
        assertThatThrownBy(() -> service.corregir(futuro.getId(), dto(LocalDate.of(2026, 9, 1)), usuario))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("trimestre 2026-T3, ya presentado");
        assertThat(repository.findById(futuro.getId()).orElseThrow().getVigenteDesde()).isEqualTo(FUTURO);
        assertThat(service.corregir(futuro.getId(), dto(FUTURO.plusMonths(1)), usuario).getVigenteDesde())
            .isEqualTo(FUTURO.plusMonths(1));
    }

    @Test
    @DisplayName("T-073 P-145: con la declaración del trimestre en CALCULADA, crear y corregir se permiten")
    void calculadaSePermite() {
        ParametroRts base = service.crear(dto(LocalDate.of(2026, 1, 1)), usuario);
        ParametroRts futuro = service.crear(dto(FUTURO), usuario);
        declaracion(2026, 3, EstadoDeclaracionRts.CALCULADA, base.getId());
        ParametroRts nuevo = service.crear(dto(LocalDate.of(2026, 8, 1)), usuario);
        assertThat(service.vigenteEn(LocalDate.of(2026, 9, 30)).getId()).isEqualTo(nuevo.getId());
        assertThat(service.corregir(futuro.getId(), dto(LocalDate.of(2026, 9, 1)), usuario).getVigenteDesde())
            .isEqualTo(LocalDate.of(2026, 9, 1));
    }
}
