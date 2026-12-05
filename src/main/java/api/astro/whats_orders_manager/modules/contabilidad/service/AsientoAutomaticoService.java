package api.astro.whats_orders_manager.modules.contabilidad.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.PoliticaPeriodoCerrado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Creación directa de asientos contables automáticos con su tipo y documento de origen (T-079 / P-151,
 * ADR-092, ADR-093).
 *
 * <p>A diferencia de {@link AsientoContableService#crear(AsientoContable)} (reservado a borradores manuales),
 * este servicio exige un {@link TipoAsiento#esAutomatico()} y un documento de origen, aplica las mismas
 * validaciones de fecha, período contable, cuentas hoja activas, detalles y cuadre, y persiste el asiento ya
 * contabilizado en una única operación — ningún evento, listener, registro de actividad ni consulta ve el
 * asiento como {@link TipoAsiento#MANUAL}.
 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class AsientoAutomaticoService {

    private static final int LARGO_CONCEPTO = 500;

    private final AsientoContableRepository asientoRepository;
    private final CuentaContableRepository cuentaRepository;
    private final ValidadorPeriodoAsiento validadorPeriodo;
    private final NumeracionDocumentos numeracion;

    @Autowired
    public AsientoAutomaticoService(AsientoContableRepository asientoRepository,
                                    CuentaContableRepository cuentaRepository,
                                    @Nullable ValidadorPeriodoAsiento validadorPeriodo,
                                    @Nullable NumeracionDocumentos numeracion) {
        this.asientoRepository = asientoRepository;
        this.cuentaRepository = cuentaRepository;
        this.validadorPeriodo = validadorPeriodo != null ? validadorPeriodo : ValidadorPeriodoAsiento.sinCierres();
        this.numeracion = numeracion != null ? numeracion : NumeracionDocumentos.enMemoria();
    }

    /**
     * Crea y contabiliza un asiento automático con su tipo y documento de origen en una sola persistencia.
     *
     * @param solicitud datos del asiento automático a crear
     * @return el asiento contabilizado y persistido
     * @throws IllegalArgumentException si falla alguna validación de tipo, origen, concepto, fecha, cuentas, detalles o cuadre
     * @throws api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException
     *         si la fecha cae en período cerrado bajo {@link PoliticaPeriodoCerrado#RECHAZAR}
     */
    @Transactional
    public AsientoContable crearContabilizado(SolicitudAsientoAutomatico solicitud) {
        if (solicitud == null) {
            throw new IllegalArgumentException("La solicitud de asiento automático es obligatoria");
        }
        TipoAsiento tipo = validarTipoAutomatico(solicitud.getTipo());
        String origenDocumento = validarTextoObligatorio(solicitud.getOrigenDocumento(),
            "El documento de origen del asiento automático es obligatorio");
        String concepto = truncar(validarTextoObligatorio(solicitud.getConcepto(),
            "El concepto del asiento es obligatorio"), LARGO_CONCEPTO);
        LocalDate fecha = validarFechaPresente(solicitud.getFecha());
        List<DetalleAsiento> detalles = validarLineasYCuadre(solicitud.getDetalles());

        AsientoContable asiento = AsientoContable.builder()
            .tipo(tipo)
            .estado(EstadoAsiento.BORRADOR)
            .fecha(fecha)
            .concepto(concepto)
            .detalles(new ArrayList<>())
            .factura(solicitud.getFactura())
            .notaFactura(solicitud.getNotaFactura())
            .pago(solicitud.getPago())
            .cuentaPorPagar(solicitud.getCuentaPorPagar())
            .pagoProveedor(solicitud.getPagoProveedor())
            .nomina(solicitud.getNomina())
            .cierreAnualId(solicitud.getCierreAnualId())
            .build();

        PoliticaPeriodoCerrado politica = solicitud.getPoliticaPeriodo() != null
            ? solicitud.getPoliticaPeriodo() : PoliticaPeriodoCerrado.RECHAZAR;
        LocalDate fechaEfectiva = validadorPeriodo.aplicar(
            fecha, solicitud.getFechaOriginal(), politica, asiento, origenDocumento);

        List<CuentaContable> cuentasResueltas = validarYResolverCuentas(detalles);
        for (int i = 0; i < detalles.size(); i++) {
            DetalleAsiento detalle = detalles.get(i);
            detalle.setCuenta(cuentasResueltas.get(i));
            asiento.agregarDetalle(detalle);
        }

        asiento.setNumero(numeracion.asiento(fechaEfectiva));
        asiento.contabilizar();

        AsientoContable guardado = asientoRepository.saveAndFlush(asiento);
        log.info("Asiento automático {} ({}) contabilizado para {}: {}",
            guardado.getNumero(), tipo, origenDocumento, guardado.getConcepto());
        return guardado;
    }

    private static TipoAsiento validarTipoAutomatico(TipoAsiento tipo) {
        if (tipo == null || !tipo.esAutomatico()) {
            throw new IllegalArgumentException(
                "El tipo de asiento debe ser automático" + (tipo != null ? "; recibido: " + tipo.getNombre() : ""));
        }
        return tipo;
    }

    private static String validarTextoObligatorio(String valor, String mensaje) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(mensaje);
        }
        return valor.trim();
    }

    private static LocalDate validarFechaPresente(LocalDate fecha) {
        if (fecha == null) {
            throw new IllegalArgumentException("La fecha del asiento es obligatoria");
        }
        return fecha;
    }

    private static List<DetalleAsiento> validarLineasYCuadre(List<DetalleAsiento> detalles) {
        if (detalles == null || detalles.size() < 2) {
            throw new IllegalArgumentException("El asiento debe tener al menos 2 movimientos");
        }
        BigDecimal totalDebe = BigDecimal.ZERO;
        BigDecimal totalHaber = BigDecimal.ZERO;
        for (DetalleAsiento detalle : detalles) {
            if (detalle == null) {
                throw new IllegalArgumentException("Los detalles del asiento no pueden contener elementos nulos");
            }
            BigDecimal debe = detalle.getDebe();
            BigDecimal haber = detalle.getHaber();
            if (debe == null || haber == null) {
                throw new IllegalArgumentException("Los montos debe y haber de cada detalle son obligatorios");
            }
            if (debe.signum() < 0 || haber.signum() < 0) {
                throw new IllegalArgumentException("Los montos debe y haber no pueden ser negativos");
            }
            if (debe.signum() > 0 && haber.signum() > 0) {
                throw new IllegalArgumentException(
                    "Un detalle no puede tener debe y haber simultáneamente. Solo uno puede ser mayor a cero.");
            }
            if (debe.signum() == 0 && haber.signum() == 0) {
                throw new IllegalArgumentException("Debe o haber debe ser mayor a cero.");
            }
            totalDebe = totalDebe.add(debe);
            totalHaber = totalHaber.add(haber);
        }
        if (totalDebe.compareTo(totalHaber) != 0) {
            throw new IllegalArgumentException(
                String.format("El asiento no está cuadrado. Debe: %s, Haber: %s", totalDebe, totalHaber));
        }
        return detalles;
    }

    private List<CuentaContable> validarYResolverCuentas(List<DetalleAsiento> detalles) {
        List<CuentaContable> cuentas = new ArrayList<>(detalles.size());
        for (DetalleAsiento detalle : detalles) {
            if (detalle.getCuenta() == null || detalle.getCuenta().getIdCuenta() == null) {
                throw new IllegalArgumentException("Todos los detalles deben tener una cuenta");
            }
            Long idCuenta = detalle.getCuenta().getIdCuenta();
            CuentaContable cuenta = cuentaRepository.findById(idCuenta)
                .orElseThrow(() -> new IllegalArgumentException("Cuenta no encontrada: " + idCuenta));
            String etiqueta = cuenta.getCodigo() + " - " + cuenta.getNombre();
            if (!Boolean.TRUE.equals(cuenta.getActiva())) {
                throw new IllegalArgumentException("La cuenta " + etiqueta + " está inactiva");
            }
            if (!Boolean.TRUE.equals(cuenta.getAceptaMovimientos())) {
                throw new IllegalArgumentException("La cuenta " + etiqueta + " no acepta movimientos directos");
            }
            if (tieneSubcuentas(cuenta)) {
                throw new IllegalArgumentException("La cuenta " + etiqueta
                    + " tiene subcuentas (es agrupadora); un asiento solo admite cuentas hoja");
            }
            cuentas.add(cuenta);
        }
        return cuentas;
    }

    private boolean tieneSubcuentas(CuentaContable cuenta) {
        if (cuenta.getIdCuenta() == null) {
            return cuenta.esCuentaDeAgrupacion();
        }
        Long subcuentas = cuentaRepository.countSubcuentas(cuenta.getIdCuenta());
        return subcuentas != null && subcuentas > 0;
    }

    private static String truncar(String texto, int max) {
        return texto.length() > max ? texto.substring(0, max) : texto;
    }
}
