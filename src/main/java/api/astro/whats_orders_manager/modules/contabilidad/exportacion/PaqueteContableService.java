package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.CuentaMayor;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.FilaDiario;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.MovimientoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reúne los datos del paquete contable de un rango (T-068, ADR-082 §2) con los cálculos que ya usan las vistas de
 * reportes ({@link CalculoContableService}); no hace contabilidad propia.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaqueteContableService {

    private static final LocalDate FECHA_ORIGEN = LocalDate.of(1900, 1, 1);

    private final CalculoContableService calculo;
    private final DetalleAsientoRepository detalleRepository;
    private final AsientoContableRepository asientoRepository;
    private final IvaPorTarifaService ivaService;
    private final ConciliacionContable conciliacion;
    private final ObjectProvider<ProveedorResumenD105> resumenD105;

    /** @throws IllegalArgumentException si {@code desde} es posterior a {@code hasta} */
    public PaqueteContableDatos armar(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha de inicio no puede ser posterior a la fecha de fin");
        }
        List<SaldoCuenta> comprobacion = calculo.generarBalanceComprobacion(desde, hasta);
        PaqueteContableDatos datos = new PaqueteContableDatos(desde, hasta,
            asientoRepository.countByEstadoAndFechaBetween(EstadoAsiento.CONTABILIZADO, desde, hasta),
            diario(desde, hasta), mayor(desde, hasta, comprobacion), comprobacion,
            calculo.generarEstadoResultados(desde, hasta), calculo.generarBalanceGeneral(hasta),
            ivaService.calcular(desde, hasta), List.of());
        ProveedorResumenD105 proveedor = resumenD105.getIfAvailable();
        if (proveedor != null) {
            datos = datos.conD105(proveedor.resumenDelUltimoMes(desde, hasta).orElse(null));
        }
        return datos.conControles(conciliacion.controlar(datos));
    }

    private List<FilaDiario> diario(LocalDate desde, LocalDate hasta) {
        List<FilaDiario> filas = new ArrayList<>();
        for (DetalleAsiento d : detalleRepository.obtenerDiarioPeriodo(desde, hasta)) {
            filas.add(new FilaDiario(d.getAsiento().getFecha(), d.getAsiento().getNumero(),
                d.getAsiento().getTipo().name(), d.getAsiento().getConcepto(), d.getCuenta().getCodigo(),
                d.getCuenta().getNombre(), d.getDebe(), d.getHaber()));
        }
        return filas;
    }

    /** Cuentas con movimiento en el rango o con saldo al día anterior; saldos y movimientos son los del libro mayor. */
    private List<CuentaMayor> mayor(LocalDate desde, LocalDate hasta, List<SaldoCuenta> comprobacion) {
        Map<String, CuentaContable> cuentas = new TreeMap<>();
        comprobacion.forEach(s -> cuentas.put(s.getCuenta().getCodigo(), s.getCuenta()));
        calculo.generarBalanceComprobacion(FECHA_ORIGEN, desde.minusDays(1)).stream()
            .filter(s -> s.getSaldo().signum() != 0)
            .forEach(s -> cuentas.putIfAbsent(s.getCuenta().getCodigo(), s.getCuenta()));

        List<CuentaMayor> mayor = new ArrayList<>();
        for (CuentaContable cuenta : cuentas.values()) {
            BigDecimal saldoInicial = calculo.calcularSaldoCuenta(cuenta.getIdCuenta(), desde.minusDays(1));
            List<MovimientoCuenta> movimientos = calculo.obtenerLibroMayor(cuenta.getIdCuenta(), desde, hasta).stream()
                .filter(m -> !"".equals(m.getAsientoNumero()))
                .toList();
            BigDecimal saldoFinal = movimientos.isEmpty() ? saldoInicial : movimientos.get(movimientos.size() - 1).getSaldo();
            mayor.add(new CuentaMayor(cuenta.getCodigo(), cuenta.getNombre(), saldoInicial, movimientos, saldoFinal));
        }
        return mayor;
    }
}
