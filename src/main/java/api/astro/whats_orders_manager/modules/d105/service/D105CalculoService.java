package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import api.astro.whats_orders_manager.modules.d105.repository.D105LineaRepository;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Aviso;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Estado;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Linea;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.ResumenCategoria;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.TramoAplicado;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.util.ConversionMoneda;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte.Intervalos;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cálculo único del D-105 para un rango [desde, hasta] (T-070, ADR-075, ADR-084): lo usan la vista trimestral, la mensual y
 * las exportaciones. Solo lee: líneas de CxP no anuladas con fecha de comprobante en el rango, en los días SIMPLIFICADO
 * (decide {@link PoliticaRegimenReporte}), bajo las cuentas de compra del tramo vigente en {@code hasta}.
 *
 * Redondeo (T-072, ADR-087): la cuota de cada categoría se conserva con precisión completa (sin redondear); la cuota IVA es el
 * redondeo de la suma de categorías y la renta el redondeo de {@code factorRenta × computable}, una sola vez por impuesto según
 * el parámetro {@code redondeo} del tramo; {@code cuotaTotal = cuotaIva + renta} (ya redondeadas) y {@code cuotaRedondeada}
 * es igual a {@code cuotaTotal}. Los montos por línea en CRC siguen a 2 decimales (son montos de comprobante).
 *
 * Sin tramo de parámetros en {@code hasta} lanza {@link ParametrosRtsNoDefinidosException} y no calcula; si el tramo no tiene
 * la regla de redondeo, {@link RedondeoRtsNoDefinidoException}. Una línea sin tarifa,
 * con tarifa sin categoría o en moneda extranjera sin tipo de cambio se excluye con motivo y deja el resultado INCOMPLETO.
 */
@Service
@RequiredArgsConstructor
public class D105CalculoService {

    public static final String MOTIVO_CUENTA = "Cuenta fuera de las cuentas de compra";
    public static final String MOTIVO_SIN_TIPO_CAMBIO = "Moneda extranjera sin tipo de cambio";
    public static final String MOTIVO_SIN_TARIFA = "Línea sin tarifa";
    public static final String RECORDATORIO =
        "El cálculo no incluye compras hechas fuera del ERP (P-133) ni devoluciones a proveedores (P-135)";

    /** Escala mínima de la cuota por categoría: ensanchar no redondea (computable de 2 decimales × factor de 6). */
    static final int ESCALA_CUOTA_CATEGORIA = 6;

    private final ParametroRtsService parametros;
    private final D105LineaRepository lineas;
    private final PoliticaRegimenReporte politica;
    private final BorradoresCompraConsulta borradores;

    @Transactional(readOnly = true)
    public D105Resultado calcular(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw new IllegalArgumentException("Indique un rango de fechas válido (desde no puede ser posterior a hasta)");
        }
        ParametroRts tramo = parametros.vigenteEn(hasta);
        if (tramo.getRedondeo() == null) {
            throw new RedondeoRtsNoDefinidoException(hasta, tramo.getVigenteDesde());
        }
        boolean tramoCambia = parametros.empiezaTramoEn(desde, hasta);
        Intervalos intervalos = politica.intervalosSimplificado(desde, hasta);
        List<String> raices = tramo.codigosCuentas();
        boolean baseConIva = tramo.isBaseConIva();

        List<Linea> detalle = new ArrayList<>();
        int sinTarifa = 0;
        int tarifaSinCategoria = 0;
        int sinTipoCambio = 0;
        for (CuentaPorPagarLinea l : lineas.findParaD105(desde, hasta, EstadoCuentaPorPagar.ANULADA)) {
            CuentaPorPagar c = l.getCuentaPorPagar();
            LocalDate fecha = c.getFechaComprobante() != null ? c.getFechaComprobante() : c.getFechaEmision();
            boolean convertible = convertible(c);
            BigDecimal baseCrc = convertible ? aCrc(l.getBase(), c) : null;
            BigDecimal ivaCrc = convertible ? aCrc(l.getIva(), c) : null;
            BigDecimal totalCrc = convertible ? aCrc(suma(l.getBase(), l.getIva()), c) : null;
            BigDecimal computable = convertible ? aCrc(baseConIva ? suma(l.getBase(), l.getIva()) : nz(l.getBase()), c) : null;
            CategoriaD105 categoria = null;
            String motivo = null;

            String motivoDia = motivoDelDia(intervalos, fecha);
            if (motivoDia != null) {
                motivo = motivoDia;
            } else if (!bajoCuentas(l.getCuentaContable().getCodigo(), raices)) {
                motivo = MOTIVO_CUENTA;
            } else if (!convertible) {
                motivo = MOTIVO_SIN_TIPO_CAMBIO;
                sinTipoCambio++;
            } else {
                categoria = clasificar(c, l.getCodigoTarifa());
                if (categoria == null) {
                    if (l.getCodigoTarifa() == null || l.getCodigoTarifa().isBlank()) {
                        motivo = MOTIVO_SIN_TARIFA;
                        sinTarifa++;
                    } else {
                        motivo = "Tarifa " + l.getCodigoTarifa().trim() + " sin categoría D-105";
                        tarifaSinCategoria++;
                    }
                }
            }
            detalle.add(new Linea(fecha, c.getId(), c.getNumero(), c.getProveedor().getCedula(), c.getProveedor().getNombre(),
                c.getRegimenProveedor() == null ? null : c.getRegimenProveedor().name(), c.getNumeroComprobanteProveedor(),
                c.getClaveComprobante(), l.getCuentaContable().getCodigo(), l.getCuentaContable().getNombre(),
                l.getCodigoTarifa(), c.getMoneda() == null ? MonedaFE.CRC : c.getMoneda(), c.getTipoCambio(), l.getBase(),
                l.getIva(), baseCrc, ivaCrc, totalCrc, computable, categoria, motivo == null, motivo, l.getId()));
        }

        boolean incompleto = sinTarifa + tarifaSinCategoria + sinTipoCambio > 0;
        List<ResumenCategoria> resumen = resumir(detalle, tramo);
        BigDecimal totalComputable = null;
        BigDecimal cuotaIva = null;
        BigDecimal renta = null;
        BigDecimal cuotaTotal = null;
        BigDecimal cuotaRedondeada = null;
        if (!incompleto) {
            totalComputable = resumen.stream().map(ResumenCategoria::montoComputable).reduce(BigDecimal.ZERO, BigDecimal::add);
            cuotaIva = resumen.stream().map(ResumenCategoria::cuota).reduce(BigDecimal.ZERO, BigDecimal::add);
            cuotaIva = tramo.getRedondeo().redondear(cuotaIva);
            renta = tramo.getRedondeo().redondear(tramo.getFactorRenta().multiply(totalComputable));
            cuotaTotal = cuotaIva.add(renta);
            cuotaRedondeada = cuotaTotal;
        }

        long pendientes = borradores.contarSinConfirmar(desde, hasta);
        List<Aviso> avisos = new ArrayList<>();
        if (tramoCambia) {
            avisos.add(new Aviso(D105Resultado.AVISO_TRAMO_CAMBIA, "Otro tramo de parámetros empieza dentro del rango; se aplicó el "
                + "vigente al " + hasta + " (desde " + tramo.getVigenteDesde() + ") a todo el rango"));
        }
        if (intervalos.diasExcluidos() > 0) {
            avisos.add(new Aviso(D105Resultado.AVISO_DIAS_EXCLUIDOS, intervalos.diasExcluidos()
                + " día(s) del rango se excluyen por no estar en régimen simplificado"));
        }
        if (sinTarifa > 0) {
            avisos.add(new Aviso(D105Resultado.AVISO_SIN_TARIFA, sinTarifa + " línea(s) sin tarifa quedaron excluidas; el resultado está incompleto"));
        }
        if (tarifaSinCategoria > 0) {
            avisos.add(new Aviso(D105Resultado.AVISO_TARIFA_SIN_CATEGORIA,
                tarifaSinCategoria + " línea(s) con una tarifa sin categoría D-105 quedaron excluidas; el resultado está incompleto"));
        }
        if (sinTipoCambio > 0) {
            avisos.add(new Aviso(D105Resultado.AVISO_SIN_TIPO_CAMBIO,
                sinTipoCambio + " línea(s) en moneda extranjera sin tipo de cambio quedaron excluidas; el resultado está incompleto"));
        }
        avisos.add(new Aviso(D105Resultado.AVISO_BORRADORES, pendientes + " borrador(es) de compra sin confirmar en el rango"));
        avisos.add(new Aviso(D105Resultado.AVISO_RECORDATORIO, RECORDATORIO));

        Map<CategoriaD105, BigDecimal> factores = new LinkedHashMap<>();
        for (CategoriaD105 cat : CategoriaD105.ordenadas()) {
            factores.put(cat, tramo.factorDe(cat));
        }
        TramoAplicado aplicado = new TramoAplicado(tramo.getId(), tramo.getVigenteDesde(), tramo.getNota(), tramo.getFactorRenta(),
            baseConIva, List.copyOf(raices), java.util.Collections.unmodifiableMap(factores));
        return new D105Resultado(desde, hasta, aplicado, intervalos.simplificado(), intervalos.excluidos(),
            intervalos.diasExcluidos(), tramoCambia, incompleto ? Estado.INCOMPLETO : Estado.COMPLETO, List.copyOf(detalle),
            resumen, totalComputable, cuotaIva, renta, cuotaTotal, cuotaRedondeada, List.copyOf(avisos), pendientes);
    }

    private static List<ResumenCategoria> resumir(List<Linea> detalle, ParametroRts tramo) {
        Map<CategoriaD105, long[]> cantidades = new EnumMap<>(CategoriaD105.class);
        Map<CategoriaD105, BigDecimal[]> sumas = new EnumMap<>(CategoriaD105.class);
        for (CategoriaD105 c : CategoriaD105.ordenadas()) {
            cantidades.put(c, new long[1]);
            sumas.put(c, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (Linea l : detalle) {
            if (l.incluida()) {
                cantidades.get(l.categoria())[0]++;
                BigDecimal[] s = sumas.get(l.categoria());
                s[0] = s[0].add(l.baseCrc());
                s[1] = s[1].add(l.ivaCrc());
                s[2] = s[2].add(l.montoComputableCrc());
            }
        }
        List<ResumenCategoria> res = new ArrayList<>();
        for (CategoriaD105 c : CategoriaD105.ordenadas()) {
            BigDecimal[] s = sumas.get(c);
            BigDecimal factor = tramo.factorDe(c);
            BigDecimal cuota = s[2].multiply(factor);
            res.add(new ResumenCategoria(c, cantidades.get(c)[0], s[0], s[1], s[2], factor,
                cuota.scale() < ESCALA_CUOTA_CATEGORIA ? cuota.setScale(ESCALA_CUOTA_CATEGORIA) : cuota));
        }
        return List.copyOf(res);
    }

    private static String motivoDelDia(Intervalos intervalos, LocalDate fecha) {
        for (PoliticaRegimenReporte.Tramo t : intervalos.excluidos()) {
            if (t.contiene(fecha)) {
                return t.motivo();
            }
        }
        for (PoliticaRegimenReporte.Tramo t : intervalos.simplificado()) {
            if (t.contiene(fecha)) {
                return null;
            }
        }
        return PoliticaRegimenReporte.MOTIVO_SIN_REGIMEN;
    }

    private static boolean bajoCuentas(String codigo, List<String> raices) {
        if (codigo == null) {
            return false;
        }
        return raices.stream().anyMatch(r -> codigo.equals(r) || codigo.startsWith(r + "."));
    }

    /** Proveedor del régimen simplificado antes que la tarifa; si no, por código de tarifa. Null si no hay categoría. */
    static CategoriaD105 clasificar(CuentaPorPagar c, String tarifa) {
        if (c.getRegimenProveedor() == api.astro.whats_orders_manager.modules.proveedores.enums.RegimenHacienda.SIMPLIFICADO) {
            return CategoriaD105.PROVEEDOR_RTS;
        }
        if (tarifa == null || tarifa.isBlank()) {
            return null;
        }
        return switch (tarifa.trim()) {
            case "08" -> CategoriaD105.CAT_13;
            case "03" -> CategoriaD105.CAT_2;
            case "02" -> CategoriaD105.CAT_1;
            case "04", "06" -> CategoriaD105.CAT_4;
            case "01", "05", "10", "11" -> CategoriaD105.EXENTAS;
            default -> null;
        };
    }

    private static boolean convertible(CuentaPorPagar c) {
        MonedaFE m = c.getMoneda();
        return m == null || m == MonedaFE.CRC || (c.getTipoCambio() != null && c.getTipoCambio().signum() > 0);
    }

    private static BigDecimal aCrc(BigDecimal monto, CuentaPorPagar c) {
        return ConversionMoneda.montoEnCrcReporte(monto, c.getMoneda(), c.getTipoCambio()).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal suma(BigDecimal a, BigDecimal b) {
        return nz(a).add(nz(b));
    }
}
