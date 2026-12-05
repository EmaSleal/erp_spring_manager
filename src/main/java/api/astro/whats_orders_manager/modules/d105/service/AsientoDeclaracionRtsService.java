package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoAutomaticoService;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.service.SolicitudAsientoAutomatico;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Construye los asientos de la declaración D-105 (T-072, ADR-087, criterios 11 a 13 y 17): cuota, pago y diferencia de una
 * rectificativa. Crea los asientos directamente como {@link TipoAsiento#AUTOMATICO_IMPUESTO} a través de
 * {@link AsientoAutomaticoService} (T-079 / P-151) y usa {@link AsientoContableService} para revertir, de modo que el
 * período cerrado se rechaza en un único lugar (ADR-079). Las cuentas salen de {@code parametros_contables}.
 *
 * <p>Ese tipo no se ofrece en el formulario manual ni se puede revertir desde Contabilidad; la reversión es solo de la
 * declaración.
 */
@Service
@RequiredArgsConstructor
public class AsientoDeclaracionRtsService {

    public static final String CLAVE_IVA_POR_PAGAR = "RTS_IVA_POR_PAGAR";
    public static final String CLAVE_RENTA_POR_PAGAR = "RTS_RENTA_POR_PAGAR";
    public static final String CLAVE_GASTO_CUOTA_IVA = "RTS_GASTO_CUOTA_IVA";
    public static final String CLAVE_GASTO_RENTA = "RTS_GASTO_RENTA";

    private static final int LARGO_CONCEPTO = 500;

    private final AsientoAutomaticoService asientosAutomaticos;
    private final AsientoContableService asientos;
    private final ParametroContableRepository parametros;

    /** Las cuatro cuentas del RTS, resueltas por clave. */
    public record Cuentas(CuentaContable ivaPorPagar, CuentaContable rentaPorPagar, CuentaContable gastoIva,
                          CuentaContable gastoRenta) {
    }

    @Transactional(readOnly = true)
    public Cuentas cuentas() {
        return new Cuentas(resolver(CLAVE_IVA_POR_PAGAR), resolver(CLAVE_RENTA_POR_PAGAR), resolver(CLAVE_GASTO_CUOTA_IVA),
            resolver(CLAVE_GASTO_RENTA));
    }

    private CuentaContable resolver(String clave) {
        return parametros.findByClave(clave).map(p -> p.getCuentaContable())
            .orElseThrow(() -> new IllegalStateException("Falta el parámetro contable " + clave
                + " (cuenta del régimen simplificado); configúrelo antes de declarar el D-105"));
    }

    /**
     * Asiento de la cuota (o de la diferencia de una rectificativa): por cada impuesto con monto distinto de cero,
     * {@code DR gasto / CR pasivo} si es positivo o {@code DR pasivo / CR gasto} si es negativo, en un solo asiento.
     *
     * @return el asiento contabilizado, o null si ambos montos son cero (no hay nada que registrar)
     */
    @Transactional
    public AsientoContable asientoCuota(String concepto, LocalDate fecha, BigDecimal cuotaIva, BigDecimal renta) {
        Cuentas c = cuentas();
        List<DetalleAsiento> lineas = new ArrayList<>();
        agregarCuota(lineas, cuotaIva, c.gastoIva(), c.ivaPorPagar(), "Cuota de IVA del régimen simplificado");
        agregarCuota(lineas, renta, c.gastoRenta(), c.rentaPorPagar(), "Impuesto sobre la renta del régimen simplificado");
        return lineas.isEmpty() ? null : crearContabilizado(concepto, fecha, lineas);
    }

    /**
     * Asiento del pago de una declaración: lleva a cero su pasivo en cada cuenta y acredita al origen solo el neto. Los montos
     * llevan signo: positivo → {@code DR pasivo}; negativo → {@code CR pasivo} (el IVA a favor se compensa dentro del mismo
     * formulario). {@code CR origen} = montoIva + montoRenta, que debe ser positivo.
     */
    @Transactional
    public AsientoContable asientoPago(String concepto, LocalDate fecha, CuentaContable origen, BigDecimal montoIva,
                                       BigDecimal montoRenta) {
        BigDecimal neto = montoIva.add(montoRenta);
        if (neto.signum() <= 0) {
            throw new IllegalStateException("No hay monto por pagar");
        }
        Cuentas c = cuentas();
        List<DetalleAsiento> lineas = new ArrayList<>();
        agregarPasivo(lineas, c.ivaPorPagar(), montoIva, "IVA del régimen simplificado");
        agregarPasivo(lineas, c.rentaPorPagar(), montoRenta, "Impuesto sobre la renta del régimen simplificado");
        lineas.add(linea(origen, BigDecimal.ZERO, neto, "Pago del D-105"));
        return crearContabilizado(concepto, fecha, lineas);
    }

    private static void agregarPasivo(List<DetalleAsiento> lineas, CuentaContable pasivo, BigDecimal monto, String que) {
        if (monto.signum() > 0) {
            lineas.add(linea(pasivo, monto, BigDecimal.ZERO, "Pago: " + que));
        } else if (monto.signum() < 0) {
            lineas.add(linea(pasivo, BigDecimal.ZERO, monto.abs(), "Compensación dentro del D-105: " + que));
        }
    }

    /** Revierte un asiento de la declaración con la fecha del original (mismo día), con el motivo dado. */
    @Transactional
    public AsientoContable revertir(AsientoContable asiento, String motivo) {
        return asientos.generarAsientoReversion(asiento, motivo, asiento.getFecha(), null);
    }

    private static void agregarCuota(List<DetalleAsiento> lineas, BigDecimal monto, CuentaContable gasto, CuentaContable pasivo,
                                     String descripcion) {
        if (monto.signum() > 0) {
            lineas.add(linea(gasto, monto, BigDecimal.ZERO, descripcion));
            lineas.add(linea(pasivo, BigDecimal.ZERO, monto, descripcion));
        } else if (monto.signum() < 0) {
            BigDecimal abs = monto.abs();
            lineas.add(linea(pasivo, abs, BigDecimal.ZERO, descripcion + " (disminución)"));
            lineas.add(linea(gasto, BigDecimal.ZERO, abs, descripcion + " (disminución)"));
        }
    }

    private static DetalleAsiento linea(CuentaContable cuenta, BigDecimal debe, BigDecimal haber, String descripcion) {
        DetalleAsiento d = new DetalleAsiento();
        d.setCuenta(cuenta);
        d.setDebe(debe);
        d.setHaber(haber);
        d.setDescripcion(descripcion);
        return d;
    }

    private AsientoContable crearContabilizado(String concepto, LocalDate fecha, List<DetalleAsiento> lineas) {
        String conceptoAjustado = concepto != null && concepto.length() > LARGO_CONCEPTO
            ? concepto.substring(0, LARGO_CONCEPTO) : concepto;
        return asientosAutomaticos.crearContabilizado(SolicitudAsientoAutomatico.builder()
            .tipo(TipoAsiento.AUTOMATICO_IMPUESTO)
            .origenDocumento(origenDocumento(conceptoAjustado))
            .fecha(fecha)
            .concepto(conceptoAjustado)
            .detalles(lineas)
            .build());
    }

    private static String origenDocumento(String concepto) {
        if (concepto == null || concepto.isBlank()) {
            return "Declaración D-105";
        }
        int separador = concepto.indexOf(':');
        String prefijo = separador > 0 ? concepto.substring(0, separador).trim() : concepto.trim();
        return prefijo.startsWith("D-105") ? "Declaración " + prefijo : prefijo;
    }
}
