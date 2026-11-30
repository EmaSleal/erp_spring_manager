package api.astro.whats_orders_manager.modules.contabilidad.periodo.service;

import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.PoliticaPeriodoCerrado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;

/**
 * Validación central de período contable y aplicación de {@link PoliticaPeriodoCerrado} (ADR-079 §2 y §3).
 * Toda la lógica de verificación y corrimiento vive aquí; {@code AsientoContableService} solo invoca este servicio.
 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class ValidadorPeriodoAsiento {

    private static final int MAX_MESES_BUSQUEDA = 1200;

    private final PeriodoContableRepository periodoRepository;

    @Autowired
    public ValidadorPeriodoAsiento(PeriodoContableRepository periodoRepository) {
        this.periodoRepository = periodoRepository;
    }

    /** Instancia sin cierres (todos los períodos abiertos), para constructores heredados de pruebas unitarias. */
    public static ValidadorPeriodoAsiento sinCierres() {
        return new ValidadorPeriodoAsiento(null);
    }

    /** Un mes sin fila en {@code periodos_contables} se considera ABIERTO (ADR-079 §1a). */
    public boolean estaCerrado(YearMonth periodo) {
        if (periodoRepository == null || periodo == null) {
            return false;
        }
        return periodoRepository.existsByAnioAndMesAndEstado(
            periodo.getYear(), periodo.getMonthValue(), EstadoPeriodoContable.CERRADO);
    }

    public boolean estaCerrado(LocalDate fecha) {
        return fecha != null && estaCerrado(YearMonth.from(fecha));
    }

    /**
     * Si el mes de {@code fecha} está abierto, devuelve {@code fecha}; si está cerrado, avanza mes a mes
     * hasta el primer período abierto y devuelve su día 1 (ADR-050 §1, ADR-079 §3b).
     */
    public LocalDate primerDiaAbiertoDesde(LocalDate fecha) {
        if (fecha == null) {
            throw new IllegalArgumentException("La fecha es obligatoria");
        }
        YearMonth mes = YearMonth.from(fecha);
        if (!estaCerrado(mes)) {
            return fecha;
        }
        for (int i = 0; i < MAX_MESES_BUSQUEDA; i++) {
            mes = mes.plusMonths(1);
            if (!estaCerrado(mes)) {
                return mes.atDay(1);
            }
        }
        throw new IllegalStateException("No se encontró un período contable abierto posterior a " + fecha);
    }

    /**
     * Aplica la política ante período cerrado sobre un asiento y devuelve la fecha contable efectiva.
     */
    public LocalDate aplicar(LocalDate fecha, PoliticaPeriodoCerrado politica,
                             AsientoContable asiento, String origenDocumento) {
        return aplicar(fecha, fecha, politica, asiento, origenDocumento);
    }

    /**
     * Igual que {@link #aplicar(LocalDate, PoliticaPeriodoCerrado, AsientoContable, String)}, conservando
     * {@code fechaDocumentoOriginal} para registrar trazabilidad incluso si la fecha contable ya se corrió
     * previamente en {@code AtribucionFiscalService.fechaContable}.
     */
    public LocalDate aplicar(LocalDate fechaContable, LocalDate fechaDocumentoOriginal,
                             PoliticaPeriodoCerrado politica, AsientoContable asiento, String origenDocumento) {
        if (fechaContable == null) {
            throw new IllegalArgumentException("La fecha del asiento es obligatoria");
        }
        PoliticaPeriodoCerrado regla = politica != null ? politica : PoliticaPeriodoCerrado.RECHAZAR;
        YearMonth mesContable = YearMonth.from(fechaContable);

        if (regla == PoliticaPeriodoCerrado.EXCEPCION_CIERRE_ANUAL) {
            boolean esFinDeAnio = fechaContable.getMonth() == Month.DECEMBER && fechaContable.getDayOfMonth() == 31;
            boolean esInicioDeAnio = fechaContable.getMonth() == Month.JANUARY && fechaContable.getDayOfMonth() == 1;
            if (!esFinDeAnio && !esInicioDeAnio) {
                throw new IllegalArgumentException(
                    "La política EXCEPCION_CIERRE_ANUAL solo aplica a fechas 31-12 o 01-01; recibida: " + fechaContable);
            }
            if (asiento != null) {
                asiento.setFecha(fechaContable);
            }
            return fechaContable;
        }

        if (regla == PoliticaPeriodoCerrado.RECHAZAR) {
            if (estaCerrado(mesContable)) {
                throw new PeriodoContableCerradoException(mesContable);
            }
            if (asiento != null) {
                asiento.setFecha(fechaContable);
            }
            return fechaContable;
        }

        LocalDate efectiva = primerDiaAbiertoDesde(fechaContable);
        LocalDate origen = fechaDocumentoOriginal != null ? fechaDocumentoOriginal : fechaContable;

        if (asiento != null) {
            asiento.setFecha(efectiva);
        }
        if (!efectiva.equals(origen)) {
            String mesCerrado = PeriodoContableCerradoException.formatearPeriodo(YearMonth.from(origen));
            String mesDestino = PeriodoContableCerradoException.formatearPeriodo(YearMonth.from(efectiva));
            String prefijo = (origenDocumento != null && !origenDocumento.isBlank()) ? origenDocumento + ": " : "";
            String motivo = truncar(prefijo + "fecha original " + origen + " en periodo cerrado "
                + mesCerrado + ", corrido al primer periodo abierto (" + mesDestino + ")", 300);
            if (asiento != null) {
                asiento.setFechaOriginal(origen);
                asiento.setMotivoCorrimiento(motivo);
            }
            log.info("Corrimiento de asiento por periodo cerrado: {} -> {} ({})", origen, efectiva, motivo);
        }
        return efectiva;
    }

    private static String truncar(String texto, int max) {
        return texto != null && texto.length() > max ? texto.substring(0, max) : texto;
    }
}
