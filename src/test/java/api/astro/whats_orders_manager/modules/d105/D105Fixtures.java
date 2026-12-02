package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Estado;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Linea;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.ResumenCategoria;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.TramoAplicado;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Resultados del D-105 armados a mano para las pruebas de reconciliación y exportación (T-070). */
final class D105Fixtures {

    static final LocalDate DESDE = LocalDate.of(2027, 1, 1);
    static final LocalDate HASTA = LocalDate.of(2027, 3, 31);

    private D105Fixtures() {
    }

    static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    static Linea linea(String cxp, String cuenta, String tarifa, CategoriaD105 cat, String base, String iva, String computable,
                       boolean incluida, String motivo) {
        return new Linea(LocalDate.of(2027, 1, 15), 1L, cxp, "3-101-000001", "Proveedor, \"Uno\" S.A.", "GENERAL", "00100001010000000001",
            "50615012700310100000100100001010000000001100000001", cuenta, "Compras", tarifa, MonedaFE.CRC, null, bd(base), bd(iva),
            bd(base), bd(iva), bd(base).add(bd(iva)), computable == null ? null : bd(computable), cat, incluida, motivo, null);
    }

    /** Informe §2.2 con base con IVA: 2.260.000 al 13 % y 505.000 al 1 %; factores 0,020 y 0,00125; renta 0,010. */
    static D105Resultado completo() {
        List<Linea> lineas = List.of(
            linea("CXP-1", "5.3.01.001", "08", CategoriaD105.CAT_13, "2000000.00", "260000.00", "2260000.00", true, null),
            linea("CXP-2", "5.3.01.001", "02", CategoriaD105.CAT_1, "500000.00", "5000.00", "505000.00", true, null),
            linea("CXP-3", "5.1.01.001", "08", null, "100.00", "13.00", "113.00", false, "Cuenta fuera de las cuentas de compra"));
        Map<CategoriaD105, BigDecimal> factores = new EnumMap<>(CategoriaD105.class);
        factores.put(CategoriaD105.CAT_13, bd("0.020000"));
        factores.put(CategoriaD105.CAT_2, bd("0.003300"));
        factores.put(CategoriaD105.CAT_1, bd("0.001250"));
        factores.put(CategoriaD105.CAT_4, bd("0.000100"));
        factores.put(CategoriaD105.EXENTAS, bd("0.000200"));
        factores.put(CategoriaD105.PROVEEDOR_RTS, bd("0.000300"));
        TramoAplicado tramo = new TramoAplicado(1L, DESDE, "Factores de prueba", bd("0.010000"), true, List.of("5.3.01"), factores);
        List<ResumenCategoria> resumen = List.of(
            new ResumenCategoria(CategoriaD105.CAT_13, 1, bd("2000000.00"), bd("260000.00"), bd("2260000.00"), bd("0.020000"), bd("45200.00")),
            new ResumenCategoria(CategoriaD105.CAT_2, 0, bd("0.00"), bd("0.00"), bd("0.00"), bd("0.003300"), bd("0.00")),
            new ResumenCategoria(CategoriaD105.CAT_1, 1, bd("500000.00"), bd("5000.00"), bd("505000.00"), bd("0.001250"), bd("631.25")),
            new ResumenCategoria(CategoriaD105.CAT_4, 0, bd("0.00"), bd("0.00"), bd("0.00"), bd("0.000100"), bd("0.00")),
            new ResumenCategoria(CategoriaD105.EXENTAS, 0, bd("0.00"), bd("0.00"), bd("0.00"), bd("0.000200"), bd("0.00")),
            new ResumenCategoria(CategoriaD105.PROVEEDOR_RTS, 0, bd("0.00"), bd("0.00"), bd("0.00"), bd("0.000300"), bd("0.00")));
        return new D105Resultado(DESDE, HASTA, tramo,
            List.of(new api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte.Tramo(DESDE, HASTA, null)), List.of(), 0, false, Estado.COMPLETO, lineas, resumen,
            bd("2765000.00"), bd("45831.25"), bd("27650.00"), bd("73481.25"), bd("73481"),
            List.of(new D105Resultado.Aviso(D105Resultado.AVISO_BORRADORES, "Borradores de compra sin confirmar en el rango: 0"),
                new D105Resultado.Aviso(D105Resultado.AVISO_RECORDATORIO, "El cálculo no incluye compras fuera del ERP (P-133) ni devoluciones (P-135)")),
            0);
    }

    static D105Resultado incompleto() {
        D105Resultado c = completo();
        return new D105Resultado(c.desde(), c.hasta(), c.tramo(), c.intervalosSimplificado(), c.intervalosExcluidos(),
            c.diasExcluidos(), c.tramoCambiaEnRango(), Estado.INCOMPLETO, c.lineas(), c.resumen(), null, null, null, null, null,
            c.avisos(), c.borradoresSinConfirmar());
    }
}
