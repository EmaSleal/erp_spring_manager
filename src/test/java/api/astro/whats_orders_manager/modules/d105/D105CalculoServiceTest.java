package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRtsCategoria;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRtsCuenta;
import api.astro.whats_orders_manager.modules.d105.model.RedondeoRts;
import api.astro.whats_orders_manager.modules.d105.service.RedondeoRtsNoDefinidoException;
import api.astro.whats_orders_manager.modules.d105.repository.D105LineaRepository;
import api.astro.whats_orders_manager.modules.d105.service.BorradoresCompraConsulta;
import api.astro.whats_orders_manager.modules.d105.service.D105CalculoService;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Estado;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Linea;
import api.astro.whats_orders_manager.modules.d105.service.ParametroRtsService;
import api.astro.whats_orders_manager.modules.d105.service.ParametrosRtsNoDefinidosException;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte.Intervalos;
import api.astro.whats_orders_manager.modules.proveedores.enums.RegimenHacienda;
import api.astro.whats_orders_manager.modules.proveedores.model.Proveedor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** T-070 (ADR-075, criterio 9): cálculo del D-105 con datos fijos. Factores de la nota del contador, solo como dato de prueba. */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-070 — D105CalculoService: clasificación, montos, cuota y casos límite")
class D105CalculoServiceTest {

    private static final LocalDate DESDE = LocalDate.of(2027, 1, 1);
    private static final LocalDate HASTA = LocalDate.of(2027, 3, 31);

    @Mock private ParametroRtsService parametros;
    @Mock private D105LineaRepository lineas;
    @Mock private PoliticaRegimenReporte politica;
    @Mock private BorradoresCompraConsulta borradores;

    private D105CalculoService servicio;
    private final List<CuentaPorPagarLinea> datos = new ArrayList<>();
    private long idCxp = 0;

    @BeforeEach
    void setUp() {
        servicio = new D105CalculoService(parametros, lineas, politica, borradores);
        lenient().when(lineas.findParaD105(any(), any(), eq(EstadoCuentaPorPagar.ANULADA))).thenReturn(datos);
        lenient().when(politica.intervalosSimplificado(any(), any())).thenReturn(
            new Intervalos(List.of(new PoliticaRegimenReporte.Tramo(DESDE, HASTA, null)), List.of()));
        lenient().when(borradores.contarSinConfirmar(any(), any())).thenReturn(0L);
        lenient().when(parametros.empiezaTramoEn(any(), any())).thenReturn(false);
    }

    private ParametroRts tramo(boolean baseConIva) {
        return tramo(baseConIva, RedondeoRts.CENTIMOS);
    }

    private ParametroRts tramo(boolean baseConIva, RedondeoRts redondeo) {
        ParametroRts t = ParametroRts.builder().id(1L).vigenteDesde(DESDE).factorRenta(new BigDecimal("0.010")).baseConIva(baseConIva)
            .redondeo(redondeo).nota("prueba").build();
        Map<CategoriaD105, String> f = Map.of(CategoriaD105.CAT_13, "0.020", CategoriaD105.CAT_2, "0.0033",
            CategoriaD105.CAT_1, "0.00125", CategoriaD105.CAT_4, "0.001", CategoriaD105.EXENTAS, "0.0",
            CategoriaD105.PROVEEDOR_RTS, "0.0");
        f.forEach((c, v) -> t.getCategorias().add(ParametroRtsCategoria.builder().parametro(t).categoria(c).factor(new BigDecimal(v)).build()));
        t.getCuentas().add(ParametroRtsCuenta.builder().parametro(t).codigoRaiz("5.3.01").build());
        when(parametros.vigenteEn(HASTA)).thenReturn(t);
        return t;
    }

    private CuentaPorPagarLinea linea(RegimenHacienda regProv, MonedaFE moneda, String tc, LocalDate fecha, String cuenta,
                                      String tarifa, String base, String iva) {
        Proveedor p = Proveedor.builder().cedula("3101000001").nombre("Proveedor").build();
        CuentaPorPagar c = CuentaPorPagar.builder().id(++idCxp).numero("CP-" + idCxp).proveedor(p).moneda(moneda)
            .tipoCambio(tc == null ? null : new BigDecimal(tc)).fechaEmision(fecha).fechaComprobante(fecha)
            .regimenProveedor(regProv).estado(EstadoCuentaPorPagar.PENDIENTE).build();
        CuentaContable cc = new CuentaContable();
        cc.setCodigo(cuenta);
        cc.setNombre("Cuenta " + cuenta);
        CuentaPorPagarLinea l = CuentaPorPagarLinea.builder().cuentaPorPagar(c).numeroLinea(1).descripcion("x").cuentaContable(cc)
            .codigoTarifa(tarifa).base(new BigDecimal(base)).iva(new BigDecimal(iva)).build();
        datos.add(l);
        return l;
    }

    private void compra(String cuenta, String tarifa, String base, String iva) {
        linea(RegimenHacienda.GENERAL, MonedaFE.CRC, null, LocalDate.of(2027, 2, 10), cuenta, tarifa, base, iva);
    }

    @Test
    @DisplayName("ejemplo del informe §2.2 con base con IVA: 45.200 + 631,25 + renta 27.650 = 73.481,25 → 73.481")
    void ejemploBaseConIva() {
        tramo(true);
        compra("5.3.01.001", "08", "2000000", "260000");
        compra("5.3.01.001", "02", "500000", "5000");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.estado()).isEqualTo(Estado.COMPLETO);
        assertThat(r.resumen()).extracting(D105Resultado.ResumenCategoria::categoria).containsExactly(CategoriaD105.values());
        assertThat(r.resumen().get(0).montoComputable()).isEqualByComparingTo("2260000.00");
        assertThat(r.resumen().get(0).cuota()).isEqualByComparingTo("45200.00");
        assertThat(r.resumen().get(2).montoComputable()).isEqualByComparingTo("505000.00");
        assertThat(r.resumen().get(2).cuota()).isEqualByComparingTo("631.25");
        assertThat(r.totalComputable()).isEqualByComparingTo("2765000.00");
        assertThat(r.cuotaIva()).isEqualByComparingTo("45831.25");
        assertThat(r.renta()).isEqualByComparingTo("27650.00");
        assertThat(r.cuotaTotal()).isEqualByComparingTo("73481.25");
        assertThat(r.cuotaRedondeada()).isEqualByComparingTo("73481.25"); // T-072: antes 73481 (a colones); ahora = cuotaTotal
        assertThat(r.lineas()).allMatch(Linea::incluida);
        assertThat(r.borradoresSinConfirmar()).isZero();
        assertThat(r.avisos()).extracting(D105Resultado.Aviso::tipo)
            .contains(D105Resultado.AVISO_BORRADORES, D105Resultado.AVISO_RECORDATORIO);
        assertThat(r.tramo().baseConIva()).isTrue();
        assertThat(r.tramo().cuentas()).containsExactly("5.3.01");
    }

    @Test
    @DisplayName("variante base sin IVA: 40.625 + renta 25.000 = 65.625")
    void ejemploBaseSinIva() {
        tramo(false);
        compra("5.3.01", "08", "2000000", "260000");
        compra("5.3.01.002", "02", "500000", "5000");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.cuotaIva()).isEqualByComparingTo("40625.00");
        assertThat(r.renta()).isEqualByComparingTo("25000.00");
        assertThat(r.cuotaTotal()).isEqualByComparingTo("65625.00");
        assertThat(r.cuotaRedondeada()).isEqualByComparingTo("65625");
    }

    @Test
    @DisplayName("una CxP en USD se convierte con su tipo de cambio y se redondea por línea")
    void cxpEnDolares() {
        tramo(true);
        linea(RegimenHacienda.GENERAL, MonedaFE.USD, "512.345", LocalDate.of(2027, 2, 10), "5.3.01.001", "08", "100.00", "13.00");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        Linea l = r.lineas().get(0);
        assertThat(l.baseCrc()).isEqualByComparingTo("51234.50");
        assertThat(l.ivaCrc()).isEqualByComparingTo("6660.49");
        assertThat(l.montoComputableCrc()).isEqualByComparingTo("57894.99");
        assertThat(r.resumen().get(0).cuota()).isEqualByComparingTo("1157.8998"); // T-072: antes 1157.90 (redondeada por categoría)
        assertThat(r.cuotaTotal()).isEqualByComparingTo("1736.85");
    }

    @Test
    @DisplayName("proveedor del régimen simplificado con línea al 13 % cae en PROVEEDOR_RTS")
    void proveedorRts() {
        tramo(true);
        linea(RegimenHacienda.SIMPLIFICADO, MonedaFE.CRC, null, LocalDate.of(2027, 2, 10), "5.3.01.001", "08", "1000", "0");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.lineas().get(0).categoria()).isEqualTo(CategoriaD105.PROVEEDOR_RTS);
        assertThat(r.resumen().get(5).lineas()).isEqualTo(1);
        assertThat(r.resumen().get(0).lineas()).isZero();
    }

    @Test
    @DisplayName("las demás tarifas mapean a su categoría")
    void mapeoDeTarifas() {
        tramo(true);
        for (String t : List.of("08", "03", "02", "04", "06", "01", "05", "10", "11")) {
            compra("5.3.01", t, "100", "0");
        }
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.lineas()).extracting(Linea::categoria).containsExactly(CategoriaD105.CAT_13, CategoriaD105.CAT_2,
            CategoriaD105.CAT_1, CategoriaD105.CAT_4, CategoriaD105.CAT_4, CategoriaD105.EXENTAS, CategoriaD105.EXENTAS,
            CategoriaD105.EXENTAS, CategoriaD105.EXENTAS);
    }

    @Test
    @DisplayName("una línea en cuenta 5.1 queda excluida con motivo y no suma")
    void cuentaFuera() {
        tramo(true);
        compra("5.1.01.001", "08", "1000", "130");
        compra("5.3.011", "08", "1000", "130");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.lineas()).allMatch(l -> !l.incluida() && l.motivo().equals(D105CalculoService.MOTIVO_CUENTA));
        assertThat(r.estado()).isEqualTo(Estado.COMPLETO);
        assertThat(r.totalComputable()).isEqualByComparingTo("0");
        assertThat(r.cuotaRedondeada()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("tarifa 09 o sin tarifa: línea excluida con motivo, INCOMPLETO y sin total de cuota")
    void tarifaSinCategoria() {
        tramo(true);
        compra("5.3.01", "08", "1000", "130");
        compra("5.3.01", "09", "1000", "0");
        compra("5.3.01", null, "1000", "0");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.estado()).isEqualTo(Estado.INCOMPLETO);
        assertThat(r.lineas().get(1).motivo()).isEqualTo("Tarifa 09 sin categoría D-105");
        assertThat(r.lineas().get(2).motivo()).isEqualTo(D105CalculoService.MOTIVO_SIN_TARIFA);
        assertThat(r.totalComputable()).isNull();
        assertThat(r.cuotaIva()).isNull();
        assertThat(r.renta()).isNull();
        assertThat(r.cuotaTotal()).isNull();
        assertThat(r.cuotaRedondeada()).isNull();
        assertThat(r.resumen().get(0).montoComputable()).isEqualByComparingTo("1130.00");
        assertThat(r.avisos()).extracting(D105Resultado.Aviso::tipo)
            .contains(D105Resultado.AVISO_TARIFA_SIN_CATEGORIA, D105Resultado.AVISO_SIN_TARIFA);
    }

    @Test
    @DisplayName("moneda extranjera sin tipo de cambio: excluida, aviso e INCOMPLETO")
    void sinTipoCambio() {
        tramo(true);
        linea(RegimenHacienda.GENERAL, MonedaFE.USD, null, LocalDate.of(2027, 2, 10), "5.3.01", "08", "100", "13");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.estado()).isEqualTo(Estado.INCOMPLETO);
        assertThat(r.lineas().get(0).motivo()).isEqualTo(D105CalculoService.MOTIVO_SIN_TIPO_CAMBIO);
        assertThat(r.lineas().get(0).montoComputableCrc()).isNull();
        assertThat(r.avisos()).extracting(D105Resultado.Aviso::tipo).contains(D105Resultado.AVISO_SIN_TIPO_CAMBIO);
        assertThat(r.cuotaRedondeada()).isNull();
    }

    @Test
    @DisplayName("un trimestre que cruza un tramo GENERAL excluye esos días, lo avisa y cuenta los días")
    void cruzaGeneral() {
        tramo(true);
        when(politica.intervalosSimplificado(DESDE, HASTA)).thenReturn(new Intervalos(
            List.of(new PoliticaRegimenReporte.Tramo(DESDE, LocalDate.of(2027, 2, 14), null)),
            List.of(new PoliticaRegimenReporte.Tramo(LocalDate.of(2027, 2, 15), HASTA, PoliticaRegimenReporte.MOTIVO_GENERAL))));
        linea(RegimenHacienda.GENERAL, MonedaFE.CRC, null, LocalDate.of(2027, 2, 10), "5.3.01", "08", "1000", "130");
        linea(RegimenHacienda.GENERAL, MonedaFE.CRC, null, LocalDate.of(2027, 3, 1), "5.3.01", "08", "1000", "130");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.lineas().get(0).incluida()).isTrue();
        assertThat(r.lineas().get(1).incluida()).isFalse();
        assertThat(r.lineas().get(1).motivo()).isEqualTo("Día en régimen general");
        assertThat(r.diasExcluidos()).isEqualTo(45);
        assertThat(r.avisos()).extracting(D105Resultado.Aviso::tipo).contains(D105Resultado.AVISO_DIAS_EXCLUIDOS);
        assertThat(r.totalComputable()).isEqualByComparingTo("1130.00");
    }

    @Test
    @DisplayName("un día sin régimen definido se excluye con motivo, sin error")
    void sinRegimenDefinido() {
        tramo(true);
        when(politica.intervalosSimplificado(DESDE, HASTA)).thenReturn(new Intervalos(List.of(), List.of(
            new PoliticaRegimenReporte.Tramo(DESDE, HASTA, PoliticaRegimenReporte.MOTIVO_SIN_REGIMEN))));
        compra("5.3.01", "08", "1000", "130");
        assertThat(servicio.calcular(DESDE, HASTA).lineas().get(0).motivo()).isEqualTo("Sin régimen definido");
    }

    @Test
    @DisplayName("si otro tramo de parámetros empieza dentro del rango, se avisa y se aplica el vigente en «hasta»")
    void tramoCambiaEnRango() {
        tramo(true);
        when(parametros.empiezaTramoEn(DESDE, HASTA)).thenReturn(true);
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.tramoCambiaEnRango()).isTrue();
        assertThat(r.avisos()).extracting(D105Resultado.Aviso::tipo).contains(D105Resultado.AVISO_TRAMO_CAMBIA);
    }

    @Test
    @DisplayName("los borradores sin confirmar se informan en el resultado")
    void borradores() {
        tramo(true);
        when(borradores.contarSinConfirmar(DESDE, HASTA)).thenReturn(3L);
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.borradoresSinConfirmar()).isEqualTo(3);
        assertThat(r.avisos()).anyMatch(a -> a.tipo().equals(D105Resultado.AVISO_BORRADORES) && a.mensaje().startsWith("3 "));
    }

    // ── T-072 (ADR-087): redondeo único por impuesto, parámetro del tramo ─────────────────────────────────────────────

    @Test
    @DisplayName("T-072 COLONES: la cuota IVA es el redondeo de la suma de categorías (5), no la suma de categorías redondeadas (3 + 1 = 4)")
    void redondeoColonesUnaSolaVez() {
        tramo(false, RedondeoRts.COLONES);
        compra("5.3.01", "03", "1010", "0");
        compra("5.3.01", "02", "1010", "0");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.resumen().get(1).cuota()).isEqualByComparingTo("3.333000");
        assertThat(r.resumen().get(2).cuota()).isEqualByComparingTo("1.262500");
        assertThat(r.resumen().get(1).cuota().scale()).isGreaterThanOrEqualTo(6);
        assertThat(r.resumen().get(2).cuota().scale()).isGreaterThanOrEqualTo(6);
        assertThat(r.cuotaIva()).isEqualByComparingTo("5"); // Σ = 4.5955; por categoría habría dado 3 + 1 = 4
        assertThat(r.renta()).isEqualByComparingTo("20"); // 0.010 × 2020 = 20.20
        assertThat(r.cuotaTotal()).isEqualByComparingTo("25");
        assertThat(r.cuotaTotal().scale()).isZero();
        assertThat(r.cuotaRedondeada()).isEqualByComparingTo(r.cuotaTotal());
    }

    @Test
    @DisplayName("T-072 CENTIMOS: la cuota IVA es el redondeo de la suma (4,60), no la suma de categorías a 2 decimales (3,33 + 1,26 = 4,59)")
    void redondeoCentimosUnaSolaVez() {
        tramo(false, RedondeoRts.CENTIMOS);
        compra("5.3.01", "03", "1010", "0");
        compra("5.3.01", "02", "1010", "0");
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.cuotaIva()).isEqualByComparingTo("4.60");
        assertThat(r.cuotaIva().scale()).isEqualTo(2);
        assertThat(r.renta()).isEqualByComparingTo("20.20");
        assertThat(r.cuotaTotal()).isEqualByComparingTo("24.80");
        assertThat(r.cuotaRedondeada()).isEqualByComparingTo("24.80");
    }

    @Test
    @DisplayName("T-072: cada impuesto se redondea por separado, mitad hacia arriba, y el total es la suma de ambos ya redondeados")
    void cadaImpuestoPorSeparado() {
        tramo(false, RedondeoRts.COLONES);
        compra("5.3.01", "08", "1025", "0"); // IVA 20.50 → 21; renta 0.010 × 1025 = 10.25 → 10
        D105Resultado r = servicio.calcular(DESDE, HASTA);
        assertThat(r.cuotaIva()).isEqualByComparingTo("21");
        assertThat(r.renta()).isEqualByComparingTo("10");
        assertThat(r.cuotaTotal()).isEqualByComparingTo("31");
    }

    @Test
    @DisplayName("T-072: un tramo sin regla de redondeo falla con un error explícito y no consulta ninguna línea")
    void sinRedondeo() {
        tramo(true, null);
        assertThatThrownBy(() -> servicio.calcular(DESDE, HASTA)).isInstanceOf(RedondeoRtsNoDefinidoException.class)
            .isInstanceOf(ParametrosRtsNoDefinidosException.class)
            .hasMessageContaining("vigente desde 2027-01-01").hasMessageContaining("regla de redondeo");
        verifyNoInteractions(lineas);
    }

    @Test
    @DisplayName("sin tramo de parámetros: error explícito y no se consulta ninguna línea")
    void sinTramo() {
        when(parametros.vigenteEn(HASTA)).thenThrow(new ParametrosRtsNoDefinidosException(HASTA));
        assertThatThrownBy(() -> servicio.calcular(DESDE, HASTA)).isInstanceOf(ParametrosRtsNoDefinidosException.class)
            .hasMessageContaining("Faltan los parámetros del D-105");
        verifyNoInteractions(lineas);
    }
}
