package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.Control;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.CuentaMayor;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.FilaDiario;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.IvaMes;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableFoto;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableFotoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConciliacionContable {

    private final CalculoContableService calculo;
    private final PeriodoContableRepository periodoRepository;
    private final PeriodoContableFotoRepository fotoRepository;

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
        controles.add(sinDetalle("Resultado de las cuentas INGRESO/EGRESO de la comprobación = utilidad del Estado de Resultados",
            resultadoDeComprobacion(d.comprobacion()), (BigDecimal) d.resultados().get("utilidad")));
        controles.add(sinDetalle("Balance General: total activos = pasivos + capital + resultados",
            (BigDecimal) d.balance().get("totalActivos"), (BigDecimal) d.balance().get("totalPasivosCapital")));
        controles.addAll(fotosDeCierre(d.desde(), d.hasta()));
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
        List<SaldoCuenta> recalculado = calculo.generarBalanceComprobacion(mes.atDay(1), mes.atEndOfMonth());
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

    static String etiqueta(YearMonth mes) {
        return String.format("%02d-%04d", mes.getMonthValue(), mes.getYear());
    }

    private static BigDecimal sumar(List<BigDecimal> valores) {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
