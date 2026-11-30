package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.Control;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.CuentaMayor;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.FilaDiario;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.IvaMes;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.repository.CierreAnualRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.service.CierreAnualService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableFoto;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableFotoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Controles de la hoja Conciliación (T-068, ADR-082 §2): cada uno compara dos valores calculados por caminos distintos y
 * queda OK o DIFERENCIA. Solo mide: no recalcula lo contable, usa los datos del paquete y el cálculo existente para la foto.
 */
@Component
@Transactional(readOnly = true)
public class ConciliacionContable {

    private final CalculoContableService calculo;
    private final PeriodoContableRepository periodoRepository;
    private final PeriodoContableFotoRepository fotoRepository;
    private final CierreAnualRepository cierreAnualRepository;
    private final CuentaContableRepository cuentaRepository;
    private final ParametroContableRepository parametroRepository;

    @Autowired
    public ConciliacionContable(
            CalculoContableService calculo,
            PeriodoContableRepository periodoRepository,
            PeriodoContableFotoRepository fotoRepository,
            CierreAnualRepository cierreAnualRepository,
            CuentaContableRepository cuentaRepository,
            ParametroContableRepository parametroRepository) {
        this.calculo = calculo;
        this.periodoRepository = periodoRepository;
        this.fotoRepository = fotoRepository;
        this.cierreAnualRepository = cierreAnualRepository;
        this.cuentaRepository = cuentaRepository;
        this.parametroRepository = parametroRepository;
    }

    public ConciliacionContable(
            CalculoContableService calculo,
            PeriodoContableRepository periodoRepository,
            PeriodoContableFotoRepository fotoRepository) {
        this(calculo, periodoRepository, fotoRepository, null, null, null);
    }

    public List<Control> controlar(PaqueteContableDatos d) {
        List<Control> controles = new ArrayList<>();
        BigDecimal debeDiario = sumar(d.diario().stream().map(FilaDiario::debe).toList());
        BigDecimal haberDiario = sumar(d.diario().stream().map(FilaDiario::haber).toList());
        BigDecimal debeComp = sumar(d.comprobacion().stream().map(SaldoCuenta::getDebe).toList());
        BigDecimal haberComp = sumar(d.comprobacion().stream().map(SaldoCuenta::getHaber).toList());

        controles.add(sinDetalle("Diario: debe = haber", debeDiario, haberDiario));
        controles.add(sinDetalle("Diario: total debe = total debe de la comprobación", debeDiario, debeComp));
        controles.add(sinDetalle("Diario: total haber = total haber de la comprobación", haberDiario, haberComp));
        controles.add(mayorContraComprobacion(d));
        List<SaldoCuenta> comprobacionOperativa = calculo.generarBalanceComprobacionSinCierreAnual(d.desde(), d.hasta());
        controles.add(sinDetalle("Resultado de las cuentas INGRESO/EGRESO de la comprobación = utilidad del Estado de Resultados",
            resultadoDeComprobacion(comprobacionOperativa), (BigDecimal) d.resultados().get("utilidad")));
        controles.add(sinDetalle("Balance General: total activos = pasivos + capital + resultados",
            (BigDecimal) d.balance().get("totalActivos"), (BigDecimal) d.balance().get("totalPasivosCapital")));
        controles.addAll(fotosDeCierre(d.desde(), d.hasta()));
        controles.addAll(controlesCierreAnual(d.desde(), d.hasta()));
        if (d.iva() != null) {
            for (IvaMes mes : d.iva().meses()) {
                controles.add(sinDetalle(controlIva(mes.mes()), mes.ivaVentasRecalculado(), mes.ivaVentasRegistrado()));
            }
        }
        return controles;
    }

    public static String controlIva(YearMonth mes) {
        return "IVA de ventas recalculado = IVA registrado en facturas " + etiqueta(mes);
    }

    private static Control sinDetalle(String nombre, BigDecimal a, BigDecimal b) {
        return new Control(nombre, a, b, List.of());
    }

    private Control mayorContraComprobacion(PaqueteContableDatos d) {
        Map<String, BigDecimal[]> comprobacion = new TreeMap<>();
        d.comprobacion().forEach(s -> comprobacion.put(s.getCuenta().getCodigo(), new BigDecimal[]{s.getDebe(), s.getHaber()}));
        BigDecimal totalMayor = BigDecimal.ZERO;
        List<String> detalle = new ArrayList<>();
        for (CuentaMayor m : d.mayor()) {
            totalMayor = totalMayor.add(m.totalDebe()).add(m.totalHaber());
            BigDecimal[] c = comprobacion.remove(m.codigo());
            BigDecimal debeComp = c != null ? c[0] : BigDecimal.ZERO;
            BigDecimal haberComp = c != null ? c[1] : BigDecimal.ZERO;
            if (m.totalDebe().compareTo(debeComp) != 0 || m.totalHaber().compareTo(haberComp) != 0) {
                detalle.add(m.codigo() + " " + m.nombre() + ": mayor " + m.totalDebe() + " / " + m.totalHaber()
                    + " vs comprobación " + debeComp + " / " + haberComp);
            }
        }
        comprobacion.forEach((codigo, c) -> detalle.add(codigo + ": sin mayor, comprobación " + c[0] + " / " + c[1]));
        BigDecimal totalComp = sumar(d.comprobacion().stream().map(s -> s.getDebe().add(s.getHaber())).toList());
        return new Control("Mayor: movimientos por cuenta = comprobación por cuenta", totalMayor, totalComp, detalle);
    }

    private static BigDecimal resultadoDeComprobacion(List<SaldoCuenta> comprobacion) {
        BigDecimal resultado = BigDecimal.ZERO;
        for (SaldoCuenta s : comprobacion) {
            TipoCuenta tipo = s.getCuenta().getTipo();
            if (tipo == TipoCuenta.INGRESO) {
                resultado = resultado.add(s.getHaber()).subtract(s.getDebe());
            } else if (tipo == TipoCuenta.EGRESO) {
                resultado = resultado.subtract(s.getDebe()).add(s.getHaber());
            }
        }
        return resultado;
    }

    /** «Foto del cierre MM-AAAA» de cada mes CERRADO del rango: totales recalculados contra periodos_contables_foto. */
    private List<Control> fotosDeCierre(LocalDate desde, LocalDate hasta) {
        List<Control> controles = new ArrayList<>();
        for (int anio = desde.getYear(); anio <= hasta.getYear(); anio++) {
            for (PeriodoContable periodo : periodoRepository.findByAnioOrderByMesAsc(anio)) {
                YearMonth mes = periodo.toYearMonth();
                if (periodo.estaCerrado() && !mes.isBefore(YearMonth.from(desde)) && !mes.isAfter(YearMonth.from(hasta))) {
                    controles.add(fotoDelMes(periodo, mes));
                }
            }
        }
        return controles;
    }

    private Control fotoDelMes(PeriodoContable periodo, YearMonth mes) {
        List<SaldoCuenta> recalculado = calculo.generarBalanceComprobacionSinCierreAnual(mes.atDay(1), mes.atEndOfMonth());
        Map<String, PeriodoContableFoto> foto = new TreeMap<>();
        PeriodoContableFoto total = null;
        for (PeriodoContableFoto f : fotoRepository.findByPeriodoIdOrderByEsTotalGeneralAscCuentaCodigoAsc(periodo.getId())) {
            if (f.isEsTotalGeneral()) {
                total = f;
            } else {
                foto.put(f.getCuentaCodigo(), f);
            }
        }
        BigDecimal totalRecalculado = sumar(recalculado.stream().map(s -> s.getDebe().add(s.getHaber())).toList());
        BigDecimal totalFoto = total != null ? total.getTotalDebe().add(total.getTotalHaber()) : BigDecimal.ZERO;
        List<String> detalle = new ArrayList<>();
        if (total == null) {
            detalle.add("El período cerrado no tiene fila de total general en la foto");
        }
        for (SaldoCuenta s : recalculado) {
            PeriodoContableFoto f = foto.remove(s.getCuenta().getCodigo());
            if (f == null) {
                detalle.add(s.getCuenta().getCodigo() + " " + s.getCuenta().getNombre() + ": recalculado "
                    + s.getDebe() + " / " + s.getHaber() + ", ausente de la foto");
            } else if (s.getDebe().compareTo(f.getTotalDebe()) != 0 || s.getHaber().compareTo(f.getTotalHaber()) != 0
                || s.getSaldo().compareTo(f.getSaldo()) != 0) {
                detalle.add(s.getCuenta().getCodigo() + " " + s.getCuenta().getNombre() + ": recalculado "
                    + s.getDebe() + " / " + s.getHaber() + " vs foto " + f.getTotalDebe() + " / " + f.getTotalHaber());
            }
        }
        foto.forEach((codigo, f) -> detalle.add(codigo + " " + f.getCuentaNombre() + ": en la foto "
            + f.getTotalDebe() + " / " + f.getTotalHaber() + ", sin movimientos recalculados"));
        return new Control("Foto del cierre " + etiqueta(mes), totalRecalculado, totalFoto, detalle);
    }

    /**
     * T-069 (ADR-083 §3): control «Cierre anual AAAA» cuando el rango incluye el 31-12 de un año con cierre VIGENTE.
     * Verifica cuentas INGRESO/EGRESO en cero al 31-12 y cuenta 3.3.01 en cero tras el traslado del 01-01.
     */
    private List<Control> controlesCierreAnual(LocalDate desde, LocalDate hasta) {
        if (cierreAnualRepository == null || cuentaRepository == null || parametroRepository == null) {
            return List.of();
        }
        List<Control> controles = new ArrayList<>();
        for (int anio = desde.getYear(); anio <= hasta.getYear(); anio++) {
            LocalDate finAnio = LocalDate.of(anio, 12, 31);
            if (!finAnio.isBefore(desde) && !finAnio.isAfter(hasta)
                    && cierreAnualRepository.existsByAnioAndEstado(anio, EstadoCierreAnual.VIGENTE)) {
                controles.add(controlCierreAnual(anio, finAnio));
            }
        }
        return controles;
    }

    private Control controlCierreAnual(int anio, LocalDate finAnio) {
        List<String> detalle = new ArrayList<>();
        BigDecimal desviacion = BigDecimal.ZERO;

        List<CuentaContable> resultado = new ArrayList<>();
        resultado.addAll(cuentaRepository.findByTipo(TipoCuenta.INGRESO));
        resultado.addAll(cuentaRepository.findByTipo(TipoCuenta.EGRESO));
        for (CuentaContable c : resultado) {
            BigDecimal saldo = calculo.calcularSaldoCuenta(c.getIdCuenta(), finAnio);
            if (saldo.compareTo(BigDecimal.ZERO) != 0) {
                desviacion = desviacion.add(saldo.abs());
                detalle.add(c.getCodigo() + " " + c.getNombre() + ": saldo al 31-12-" + anio + " = " + saldo);
            }
        }

        CuentaContable ctaResultado = parametroRepository.findByClave(CierreAnualService.CLAVE_RESULTADO_EJERCICIO)
            .map(ParametroContable::getCuentaContable).orElse(null);
        if (ctaResultado == null) {
            desviacion = desviacion.add(BigDecimal.ONE);
            detalle.add("Falta parámetro contable " + CierreAnualService.CLAVE_RESULTADO_EJERCICIO);
        } else {
            LocalDate diaTraslado = LocalDate.of(anio + 1, 1, 1);
            BigDecimal saldo3301 = calculo.calcularSaldoCuenta(ctaResultado.getIdCuenta(), diaTraslado);
            if (saldo3301.compareTo(BigDecimal.ZERO) != 0) {
                desviacion = desviacion.add(saldo3301.abs());
                detalle.add(ctaResultado.getCodigo() + " " + ctaResultado.getNombre()
                    + ": saldo tras traslado al 01-01-" + (anio + 1) + " = " + saldo3301);
            }
        }
        return new Control("Cierre anual " + anio, desviacion, BigDecimal.ZERO, detalle);
    }

    static String etiqueta(YearMonth mes) {
        return String.format("%02d-%04d", mes.getMonthValue(), mes.getYear());
    }

    private static BigDecimal sumar(List<BigDecimal> valores) {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
