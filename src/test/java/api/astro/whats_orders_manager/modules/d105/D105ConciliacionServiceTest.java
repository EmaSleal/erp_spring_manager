package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.repository.D105MayorRepository;
import api.astro.whats_orders_manager.modules.d105.service.D105Conciliacion;
import api.astro.whats_orders_manager.modules.d105.service.D105ConciliacionService;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static api.astro.whats_orders_manager.modules.d105.D105Fixtures.bd;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** T-070 criterio 14: conciliación del detalle con el resumen y con los débitos del mayor. */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-070 — D105ConciliacionService")
class D105ConciliacionServiceTest {

    @Mock private D105MayorRepository mayor;

    private static DetalleAsiento detalle(String numero, TipoAsiento tipo, String cuenta, String debe) {
        AsientoContable a = new AsientoContable();
        a.setNumero(numero);
        a.setFecha(LocalDate.of(2027, 2, 3));
        a.setTipo(tipo);
        a.setConcepto("Ajuste de compras");
        CuentaContable c = new CuentaContable();
        c.setCodigo(cuenta);
        DetalleAsiento d = new DetalleAsiento();
        d.setAsiento(a);
        d.setCuenta(c);
        d.setDebe(bd(debe));
        return d;
    }

    @Test
    @DisplayName("el detalle incluido cuadra con el resumen; la diferencia contra el mayor se muestra y los asientos manuales se listan")
    void cuadraYMuestraDiferenciaConMayor() {
        D105Resultado r = D105Fixtures.completo();
        List<Object[]> filas = new ArrayList<>();
        filas.add(new Object[]{"5.3.01.001", bd("2800000.00")});
        when(mayor.debitosPorCuenta(anyCollection(), eq(r.desde()), eq(r.hasta()), eq(EstadoAsiento.CONTABILIZADO))).thenReturn(filas);
        when(mayor.debitosNoAutomaticosDeCompra(anyCollection(), eq(r.desde()), eq(r.hasta()), eq(EstadoAsiento.CONTABILIZADO),
            eq(TipoAsiento.AUTOMATICO_COMPRA))).thenReturn(List.of(detalle("AS-9", TipoAsiento.MANUAL, "5.3.01.001", "35000.00")));

        D105Conciliacion c = new D105ConciliacionService(mayor).conciliar(r);

        assertThat(c.detalleCuadraConResumen()).isTrue();
        assertThat(c.categorias()).allSatisfy(f -> assertThat(f.diferencia()).isEqualByComparingTo("0"));
        assertThat(c.categorias().get(0).categoria()).isEqualTo(CategoriaD105.CAT_13);
        assertThat(c.categorias().get(0).detalle()).isEqualByComparingTo("2260000.00");
        // La línea excluida (cuenta 5.1) no entra en el detalle por cuenta.
        assertThat(c.cuentas()).hasSize(1);
        D105Conciliacion.FilaCuenta fila = c.cuentas().get(0);
        assertThat(fila.cuentaCodigo()).isEqualTo("5.3.01.001");
        assertThat(fila.detalle()).isEqualByComparingTo("2765000.00");
        assertThat(fila.mayor()).isEqualByComparingTo("2800000.00");
        assertThat(fila.diferencia()).isEqualByComparingTo("35000.00");
        assertThat(c.totalDetalle()).isEqualByComparingTo("2765000.00");
        assertThat(c.diferenciaMayor()).isEqualByComparingTo("35000.00");
        assertThat(c.asientosQueExplican()).singleElement().satisfies(a -> {
            assertThat(a.numero()).isEqualTo("AS-9");
            assertThat(a.tipo()).isEqualTo("MANUAL");
            assertThat(a.debe()).isEqualByComparingTo("35000.00");
        });
    }

    @Test
    @DisplayName("una cuenta sin débitos en el mayor da diferencia negativa, sin ocultarla")
    void cuentaSinDebitosEnElMayor() {
        D105Resultado r = D105Fixtures.completo();
        when(mayor.debitosPorCuenta(any(), any(), any(), any())).thenReturn(List.of());
        when(mayor.debitosNoAutomaticosDeCompra(any(), any(), any(), any(), any())).thenReturn(List.of());

        D105Conciliacion c = new D105ConciliacionService(mayor).conciliar(r);

        assertThat(c.cuentas().get(0).mayor()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(c.diferenciaMayor()).isEqualByComparingTo("-2765000.00");
        assertThat(c.asientosQueExplican()).isEmpty();
    }

    @Test
    @DisplayName("si el resumen no coincide con el detalle, no cuadra y la diferencia aparece")
    void resumenNoCoincide() {
        D105Resultado ok = D105Fixtures.completo();
        List<D105Resultado.ResumenCategoria> resumen = new ArrayList<>(ok.resumen());
        D105Resultado.ResumenCategoria r0 = resumen.get(0);
        resumen.set(0, new D105Resultado.ResumenCategoria(r0.categoria(), r0.lineas(), r0.baseCrc(), r0.ivaCrc(), bd("2260001.00"),
            r0.factor(), r0.cuota()));
        D105Resultado r = new D105Resultado(ok.desde(), ok.hasta(), ok.tramo(), ok.intervalosSimplificado(), ok.intervalosExcluidos(),
            0, false, ok.estado(), ok.lineas(), resumen, ok.totalComputable(), ok.cuotaIva(), ok.renta(), ok.cuotaTotal(),
            ok.cuotaRedondeada(), ok.avisos(), 0);
        when(mayor.debitosPorCuenta(any(), any(), any(), any())).thenReturn(List.of());
        when(mayor.debitosNoAutomaticosDeCompra(any(), any(), any(), any(), any())).thenReturn(List.of());

        D105Conciliacion c = new D105ConciliacionService(mayor).conciliar(r);

        assertThat(c.detalleCuadraConResumen()).isFalse();
        assertThat(c.categorias().get(0).diferencia()).isEqualByComparingTo("-1.00");
    }

    @Test
    @DisplayName("un rango que cruza un tramo GENERAL solo compara el mayor en los días SIMPLIFICADO")
    void soloDiasSimplificado() {
        D105Resultado ok = D105Fixtures.completo();
        var a = new api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte.Tramo(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), null);
        var b = new api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte.Tramo(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31), null);
        D105Resultado r = new D105Resultado(ok.desde(), ok.hasta(), ok.tramo(), List.of(a, b), List.of(), 28, false, ok.estado(),
            ok.lineas(), ok.resumen(), ok.totalComputable(), ok.cuotaIva(), ok.renta(), ok.cuotaTotal(), ok.cuotaRedondeada(),
            ok.avisos(), 0);
        List<Object[]> enero = new ArrayList<>();
        enero.add(new Object[]{"5.3.01.001", bd("2000000.00")});
        List<Object[]> marzo = new ArrayList<>();
        marzo.add(new Object[]{"5.3.01.001", bd("765000.00")});
        when(mayor.debitosPorCuenta(anyCollection(), eq(a.desde()), eq(a.hasta()), eq(EstadoAsiento.CONTABILIZADO))).thenReturn(enero);
        when(mayor.debitosPorCuenta(anyCollection(), eq(b.desde()), eq(b.hasta()), eq(EstadoAsiento.CONTABILIZADO))).thenReturn(marzo);
        when(mayor.debitosNoAutomaticosDeCompra(any(), any(), any(), any(), any())).thenReturn(List.of());

        D105Conciliacion c = new D105ConciliacionService(mayor).conciliar(r);

        // Febrero (GENERAL) nunca se consulta: el mayor suma solo enero y marzo y no hay diferencia espuria.
        assertThat(c.totalMayor()).isEqualByComparingTo("2765000.00");
        assertThat(c.diferenciaMayor()).isEqualByComparingTo("0");
        org.mockito.Mockito.verify(mayor, org.mockito.Mockito.never()).debitosPorCuenta(any(), eq(ok.desde()), eq(ok.hasta()), any());
    }

    @Test
    @DisplayName("sin líneas incluidas no consulta el mayor")
    void sinLineasIncluidas() {
        D105Resultado ok = D105Fixtures.completo();
        D105Resultado r = new D105Resultado(ok.desde(), ok.hasta(), ok.tramo(), ok.intervalosSimplificado(), ok.intervalosExcluidos(),
            0, false, ok.estado(), List.of(), ok.resumen().stream().map(x -> new D105Resultado.ResumenCategoria(x.categoria(), 0,
                bd("0"), bd("0"), bd("0"), x.factor(), bd("0"))).toList(), bd("0"), bd("0"), bd("0"), bd("0"), bd("0"), ok.avisos(), 0);

        D105Conciliacion c = new D105ConciliacionService(mayor).conciliar(r);

        assertThat(c.detalleCuadraConResumen()).isTrue();
        assertThat(c.cuentas()).isEmpty();
        verifyNoInteractions(mayor);
    }
}
