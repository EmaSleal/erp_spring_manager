package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto.CierreAnualCuentaPreviewDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto.CierreAnualHistorialDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto.CierreAnualMesEstadoDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto.CierreAnualResumenDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.model.CierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.repository.CierreAnualRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.PoliticaPeriodoCerrado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableOperacionException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.PeriodoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;

/**
 * Orquestación del cierre anual (ADR-080 §2–5, ADR-083):
 * <ul>
 *   <li>Cierra las cuentas {@code INGRESO} y {@code EGRESO} al {@code 31-12-N} contra {@code 3.3.01}
 *       ({@code CIERRE_RESULTADO_EJERCICIO}) usando el saldo algebraico.</li>
 *   <li>Traslada {@code 3.3.01} a {@code 3.2.01} ({@code CIERRE_UTILIDADES_RETENIDAS}) el {@code 01-01-(N+1)}.</li>
 *   <li>Marca ambos asientos y sus reversiones con {@code cierre_anual_id} (ADR-083 §1) y usa en exclusiva
 *       {@link PoliticaPeriodoCerrado#EXCEPCION_CIERRE_ANUAL} (ADR-083 §4).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class CierreAnualService {

    public static final String CLAVE_RESULTADO_EJERCICIO = "CIERRE_RESULTADO_EJERCICIO";
    public static final String CLAVE_UTILIDADES_RETENIDAS = "CIERRE_UTILIDADES_RETENIDAS";

    private static final LocalDate FECHA_ORIGEN = LocalDate.of(1900, 1, 1);

    private final CierreAnualRepository cierreRepository;
    private final PeriodoContableRepository periodoRepository;
    private final AsientoContableRepository asientoRepository;
    private final DetalleAsientoRepository detalleRepository;
    private final CuentaContableRepository cuentaRepository;
    private final ParametroContableRepository parametroRepository;
    private final ValidadorPeriodoAsiento validadorPeriodo;
    private final NumeracionDocumentos numeracion;
    private final UsuarioActividadService actividadService;
    private final Clock clock;

    /** Devuelve el estado del cierre anual, los 12 meses, vista previa de cuentas e historial. */
    public CierreAnualResumenDTO obtenerResumen(int anio) {
        validarAnio(anio);
        Optional<CierreAnual> vigenteOpt = cierreRepository.findByAnioAndEstado(anio, EstadoCierreAnual.VIGENTE);
        Optional<CierreAnual> ultimoVigente = cierreRepository.findFirstByEstadoOrderByAnioDesc(EstadoCierreAnual.VIGENTE);

        List<CierreAnualMesEstadoDTO> meses = construirEstadoMeses(anio);
        List<CierreAnualCuentaPreviewDTO> cuentas = calcularVistaPreviaCuentas(anio, vigenteOpt.isPresent());
        BigDecimal totalIngresos = sumarPorTipo(cuentas, TipoCuenta.INGRESO);
        BigDecimal totalEgresos = sumarPorTipo(cuentas, TipoCuenta.EGRESO);
        BigDecimal resultadoNeto = vigenteOpt.map(CierreAnual::getResultadoNeto)
            .orElseGet(() -> totalIngresos.subtract(totalEgresos));

        List<String> bloqueantes = vigenteOpt.isPresent() ? List.of() : evaluarPrecondiciones(anio, cuentas);
        boolean puedeCerrar = vigenteOpt.isEmpty() && bloqueantes.isEmpty();
        boolean puedeRevertir = vigenteOpt.isPresent()
            && ultimoVigente.isPresent()
            && ultimoVigente.get().getAnio() == anio;

        CuentaContable ctaResultado = parametroRepository.findByClave(CLAVE_RESULTADO_EJERCICIO)
            .map(ParametroContable::getCuentaContable).orElse(null);
        CuentaContable ctaRetenidas = parametroRepository.findByClave(CLAVE_UTILIDADES_RETENIDAS)
            .map(ParametroContable::getCuentaContable).orElse(null);

        List<CierreAnualHistorialDTO> historial = cierreRepository.findByAnioOrderByFechaCierreDescIdDesc(anio)
            .stream().map(this::toHistorialDTO).toList();

        return new CierreAnualResumenDTO(
            anio,
            vigenteOpt.isPresent(),
            vigenteOpt.map(CierreAnual::getId).orElse(null),
            vigenteOpt.map(c -> numeroAsiento(c.getAsientoCierreId())).orElse(null),
            vigenteOpt.map(c -> numeroAsiento(c.getAsientoTrasladoId())).orElse(null),
            puedeCerrar,
            puedeRevertir,
            bloqueantes,
            meses,
            cuentas,
            totalIngresos,
            totalEgresos,
            resultadoNeto,
            ctaResultado != null ? ctaResultado.getCodigo() : "3.3.01",
            ctaResultado != null ? ctaResultado.getNombre() : "Utilidad (pérdida) del ejercicio",
            ctaRetenidas != null ? ctaRetenidas.getCodigo() : "3.2.01",
            ctaRetenidas != null ? ctaRetenidas.getNombre() : "Utilidades Retenidas",
            historial
        );
    }

    /** Ejecuta el cierre anual de {@code anio} en una única transacción (ADR-080 §3, ADR-083). */
    @Transactional
    public CierreAnual cerrar(int anio, Integer usuarioId, String usuarioNombre) {
        validarAnio(anio);
        List<CierreAnualCuentaPreviewDTO> cuentas = calcularVistaPreviaCuentas(anio, false);
        List<String> bloqueantes = evaluarPrecondiciones(anio, cuentas);
        if (!bloqueantes.isEmpty()) {
            throw new PeriodoContableOperacionException(bloqueantes);
        }

        CuentaContable cuentaResultado = resolverCuentaHoja(CLAVE_RESULTADO_EJERCICIO);
        CuentaContable cuentaRetenidas = resolverCuentaHoja(CLAVE_UTILIDADES_RETENIDAS);

        BigDecimal totalDebeCuentas = cuentas.stream().map(CierreAnualCuentaPreviewDTO::montoDebeCierre)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalHaberCuentas = cuentas.stream().map(CierreAnualCuentaPreviewDTO::montoHaberCierre)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        // Utilidad > 0 cuando las cuentas con saldo acreedor (cerradas al DEBE) superan a las de saldo deudor (al HABER)
        BigDecimal resultadoNeto = totalDebeCuentas.subtract(totalHaberCuentas);

        LocalDateTime ahora = LocalDateTime.now(clock);
        String actor = normalizarUsuario(usuarioNombre);
        CierreAnual cierre = cierreRepository.save(CierreAnual.builder()
            .anio(anio)
            .estado(EstadoCierreAnual.VIGENTE)
            .resultadoNeto(resultadoNeto)
            .cerradoPor(usuarioId)
            .cerradoPorNombre(actor)
            .fechaCierre(ahora)
            .build());

        AsientoContable asientoCierre = generarAsientoCierre(anio, cierre.getId(), cuentas, resultadoNeto, cuentaResultado);
        AsientoContable asientoTraslado = resultadoNeto.signum() != 0
            ? generarAsientoTraslado(anio, cierre.getId(), resultadoNeto, cuentaResultado, cuentaRetenidas)
            : null;

        cierre.setAsientoCierreId(asientoCierre.getIdAsiento());
        cierre.setAsientoTrasladoId(asientoTraslado != null ? asientoTraslado.getIdAsiento() : null);
        cierre = cierreRepository.save(cierre);

        registrarActividad(usuarioId, "CIERRE_ANUAL_CONTABLE",
            "Cierre anual " + anio + " (" + asientoCierre.getNumero()
                + (asientoTraslado != null ? " / " + asientoTraslado.getNumero() : "") + ")",
            cierre.getId());
        log.info("Cierre anual {} ejecutado por {}: resultado={}, cierre={}, traslado={}",
            anio, actor, resultadoNeto, asientoCierre.getNumero(),
            asientoTraslado != null ? asientoTraslado.getNumero() : "N/A");
        return cierre;
    }

    /** Revierte el cierre anual del último año cerrado generando reversiones espejo con sus mismas fechas (ADR-080 §4). */
    @Transactional
    public CierreAnual revertir(int anio, String motivo, Integer usuarioId, String usuarioNombre) {
        validarAnio(anio);
        String motivoLimpio = validarMotivo(motivo);

        CierreAnual cierre = cierreRepository.findByAnioAndEstado(anio, EstadoCierreAnual.VIGENTE)
            .orElseThrow(() -> new PeriodoContableOperacionException(
                "No existe un cierre anual vigente para el año " + anio));

        CierreAnual ultimoVigente = cierreRepository.findFirstByEstadoOrderByAnioDesc(EstadoCierreAnual.VIGENTE)
            .orElseThrow(() -> new PeriodoContableOperacionException("No existe ningún cierre anual vigente"));
        if (ultimoVigente.getAnio() != anio) {
            throw new PeriodoContableOperacionException(
                "Solo se puede revertir el cierre anual del último año cerrado (" + ultimoVigente.getAnio() + ")");
        }

        Long asientoCierreId = cierre.getAsientoCierreId();
        AsientoContable asientoCierre = asientoRepository.findById(asientoCierreId)
            .orElseThrow(() -> new IllegalStateException("Asiento de cierre no encontrado: " + asientoCierreId));
        AsientoContable revCierre = generarReversionCierre(asientoCierre, cierre.getId(),
            "Reversión cierre anual " + anio + ": " + motivoLimpio);

        AsientoContable revTraslado = null;
        Long asientoTrasladoId = cierre.getAsientoTrasladoId();
        if (asientoTrasladoId != null) {
            AsientoContable asientoTraslado = asientoRepository.findById(asientoTrasladoId)
                .orElseThrow(() -> new IllegalStateException("Asiento de traslado no encontrado: " + asientoTrasladoId));
            revTraslado = generarReversionCierre(asientoTraslado, cierre.getId(),
                "Reversión traslado cierre anual " + anio + ": " + motivoLimpio);
        }

        String actor = normalizarUsuario(usuarioNombre);
        cierre.setEstado(EstadoCierreAnual.REVERTIDO);
        cierre.setAsientoReversionCierreId(revCierre.getIdAsiento());
        cierre.setAsientoReversionTrasladoId(revTraslado != null ? revTraslado.getIdAsiento() : null);
        cierre.setRevertidoPor(usuarioId);
        cierre.setRevertidoPorNombre(actor);
        cierre.setFechaReversion(LocalDateTime.now(clock));
        cierre.setMotivoReversion(motivoLimpio);
        cierre = cierreRepository.save(cierre);

        registrarActividad(usuarioId, "REVERSION_CIERRE_ANUAL",
            "Reversión del cierre anual " + anio + ": " + motivoLimpio, cierre.getId());
        log.info("Cierre anual {} revertido por {}: revCierre={}, revTraslado={}",
            anio, actor, revCierre.getNumero(), revTraslado != null ? revTraslado.getNumero() : "N/A");
        return cierre;
    }

    private List<String> evaluarPrecondiciones(int anio, List<CierreAnualCuentaPreviewDTO> cuentas) {
        List<String> errores = new ArrayList<>();
        if (cierreRepository.existsByAnioAndEstado(anio, EstadoCierreAnual.VIGENTE)) {
            errores.add("El año " + anio + " ya tiene un cierre anual vigente");
        }
        if (!periodoRepository.existsByAnioAndMesAndEstado(anio, 12, EstadoPeriodoContable.CERRADO)) {
            errores.add("Diciembre de " + anio + " (12-" + anio + ") debe estar cerrado antes del cierre anual");
        }
        LocalDate inicioAnio = LocalDate.of(anio, 1, 1);
        LocalDate finAnio = LocalDate.of(anio, 12, 31);
        Optional<LocalDate> minFecha = asientoRepository.findMinFechaOperativaEnRango(inicioAnio, finAnio);
        if (minFecha.isPresent()) {
            for (int mes = minFecha.get().getMonthValue(); mes <= 11; mes++) {
                if (!periodoRepository.existsByAnioAndMesAndEstado(anio, mes, EstadoPeriodoContable.CERRADO)) {
                    errores.add("El periodo " + PeriodoContableCerradoException.formatearPeriodo(YearMonth.of(anio, mes))
                        + " está abierto; todos los meses desde el primer asiento del año deben estar cerrados");
                }
            }
        }
        int anioAnterior = anio - 1;
        long asientosAnioAnterior = asientoRepository.countByFechaBetweenAndCierreAnualIdIsNull(
            LocalDate.of(anioAnterior, 1, 1), LocalDate.of(anioAnterior, 12, 31));
        if (asientosAnioAnterior > 0
                && !cierreRepository.existsByAnioAndEstado(anioAnterior, EstadoCierreAnual.VIGENTE)) {
            errores.add("El año anterior (" + anioAnterior + ") tiene asientos y no tiene cierre anual vigente");
        }
        validarParametroEnPrecondicion(CLAVE_RESULTADO_EJERCICIO, errores);
        validarParametroEnPrecondicion(CLAVE_UTILIDADES_RETENIDAS, errores);
        if (cuentas.isEmpty()) {
            errores.add("No hay saldos en cuentas de ingresos o egresos para cerrar en el año " + anio);
        }
        return errores;
    }

    private void validarParametroEnPrecondicion(String clave, List<String> errores) {
        Optional<ParametroContable> param = parametroRepository.findByClave(clave);
        if (param.isEmpty() || param.get().getCuentaContable() == null) {
            errores.add("Falta configurar el parámetro contable " + clave);
            return;
        }
        CuentaContable c = param.get().getCuentaContable();
        if (!Boolean.TRUE.equals(c.getActiva()) || !Boolean.TRUE.equals(c.getAceptaMovimientos())) {
            errores.add("La cuenta configurada en " + clave + " (" + c.getCodigo() + ") debe estar activa y aceptar movimientos");
        }
    }

    private List<CierreAnualCuentaPreviewDTO> calcularVistaPreviaCuentas(int anio, boolean yaVigente) {
        LocalDate desde = yaVigente ? LocalDate.of(anio, 1, 1) : FECHA_ORIGEN;
        LocalDate hasta = LocalDate.of(anio, 12, 31);
        List<CuentaContable> cuentas = new ArrayList<>();
        cuentas.addAll(cuentaRepository.findByTipo(TipoCuenta.INGRESO));
        cuentas.addAll(cuentaRepository.findByTipo(TipoCuenta.EGRESO));
        cuentas.sort(Comparator.comparing(CuentaContable::getCodigo));

        List<CierreAnualCuentaPreviewDTO> resultado = new ArrayList<>();
        for (CuentaContable c : cuentas) {
            BigDecimal saldoDeudor = yaVigente
                ? detalleRepository.calcularSaldoCuentaPeriodoSinCierreAnual(c.getIdCuenta(), desde, hasta)
                : detalleRepository.calcularSaldoCuentaPeriodo(c.getIdCuenta(), desde, hasta);
            if (saldoDeudor == null || saldoDeudor.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            // Saldo por naturaleza de sección: INGRESO = haber - debe (-saldoDeudor); EGRESO = debe - haber (saldoDeudor)
            BigDecimal saldoNaturaleza = c.getTipo() == TipoCuenta.INGRESO ? saldoDeudor.negate() : saldoDeudor;
            // Para dejar la cuenta en 0: saldoDeudor < 0 (acreedor) se cierra al DEBE; saldoDeudor > 0 (deudor) al HABER
            BigDecimal debeCierre = saldoDeudor.signum() < 0 ? saldoDeudor.negate() : BigDecimal.ZERO;
            BigDecimal haberCierre = saldoDeudor.signum() > 0 ? saldoDeudor : BigDecimal.ZERO;
            resultado.add(new CierreAnualCuentaPreviewDTO(
                c.getIdCuenta(), c.getCodigo(), c.getNombre(), c.getTipo().name(),
                saldoNaturaleza, debeCierre, haberCierre));
        }
        return resultado;
    }

    private AsientoContable generarAsientoCierre(int anio, Long cierreAnualId,
            List<CierreAnualCuentaPreviewDTO> cuentas, BigDecimal resultadoNeto, CuentaContable cuentaResultado) {
        LocalDate fechaCierre = LocalDate.of(anio, 12, 31);
        AsientoContable asiento = new AsientoContable();
        asiento.setTipo(TipoAsiento.CIERRE);
        asiento.setEstado(EstadoAsiento.BORRADOR);
        asiento.setConcepto("Cierre anual " + anio + " — resultado del ejercicio");
        asiento.setCierreAnualId(cierreAnualId);
        validadorPeriodo.aplicar(fechaCierre, null, PoliticaPeriodoCerrado.EXCEPCION_CIERRE_ANUAL, asiento,
            "Cierre anual " + anio);
        asiento.setNumero(numeracion.asiento(fechaCierre));

        List<DetalleAsiento> detalles = new ArrayList<>();
        for (CierreAnualCuentaPreviewDTO c : cuentas) {
            CuentaContable cta = cuentaRepository.findById(c.cuentaId())
                .orElseThrow(() -> new IllegalStateException("Cuenta no encontrada: " + c.cuentaId()));
            detalles.add(crearDetalle(asiento, cta, c.montoDebeCierre(), c.montoHaberCierre(),
                "Cierre anual " + anio + " — " + cta.getCodigo() + " " + cta.getNombre()));
        }
        if (resultadoNeto.signum() > 0) {
            detalles.add(crearDetalle(asiento, cuentaResultado, BigDecimal.ZERO, resultadoNeto,
                "Utilidad del ejercicio " + anio));
        } else if (resultadoNeto.signum() < 0) {
            detalles.add(crearDetalle(asiento, cuentaResultado, resultadoNeto.negate(), BigDecimal.ZERO,
                "Pérdida del ejercicio " + anio));
        }
        asiento.setDetalles(detalles);
        asiento.contabilizar();
        return asientoRepository.save(asiento);
    }

    private AsientoContable generarAsientoTraslado(int anio, Long cierreAnualId, BigDecimal resultadoNeto,
            CuentaContable cuentaResultado, CuentaContable cuentaRetenidas) {
        LocalDate fechaTraslado = LocalDate.of(anio + 1, 1, 1);
        AsientoContable asiento = new AsientoContable();
        asiento.setTipo(TipoAsiento.CIERRE);
        asiento.setEstado(EstadoAsiento.BORRADOR);
        asiento.setConcepto("Traslado de resultado del ejercicio " + anio + " a utilidades retenidas");
        asiento.setCierreAnualId(cierreAnualId);
        validadorPeriodo.aplicar(fechaTraslado, null, PoliticaPeriodoCerrado.EXCEPCION_CIERRE_ANUAL, asiento,
            "Traslado cierre anual " + anio);
        asiento.setNumero(numeracion.asiento(fechaTraslado));

        List<DetalleAsiento> detalles = new ArrayList<>();
        if (resultadoNeto.signum() > 0) {
            detalles.add(crearDetalle(asiento, cuentaResultado, resultadoNeto, BigDecimal.ZERO,
                "Traslado utilidad " + anio + " desde " + cuentaResultado.getCodigo()));
            detalles.add(crearDetalle(asiento, cuentaRetenidas, BigDecimal.ZERO, resultadoNeto,
                "Traslado utilidad " + anio + " a " + cuentaRetenidas.getCodigo()));
        } else {
            BigDecimal perdida = resultadoNeto.negate();
            detalles.add(crearDetalle(asiento, cuentaRetenidas, perdida, BigDecimal.ZERO,
                "Traslado pérdida " + anio + " a " + cuentaRetenidas.getCodigo()));
            detalles.add(crearDetalle(asiento, cuentaResultado, BigDecimal.ZERO, perdida,
                "Traslado pérdida " + anio + " desde " + cuentaResultado.getCodigo()));
        }
        asiento.setDetalles(detalles);
        asiento.contabilizar();
        return asientoRepository.save(asiento);
    }

    private AsientoContable generarReversionCierre(AsientoContable original, Long cierreAnualId, String concepto) {
        LocalDate fecha = original.getFecha();
        AsientoContable reversion = new AsientoContable();
        reversion.setTipo(TipoAsiento.CIERRE);
        reversion.setEstado(EstadoAsiento.BORRADOR);
        reversion.setConcepto(concepto.length() > 500 ? concepto.substring(0, 500) : concepto);
        reversion.setAsientoRevertido(original);
        reversion.setCierreAnualId(cierreAnualId);
        validadorPeriodo.aplicar(fecha, null, PoliticaPeriodoCerrado.EXCEPCION_CIERRE_ANUAL, reversion,
            "Reversión cierre anual");
        reversion.setNumero(numeracion.asiento(fecha));

        List<DetalleAsiento> detallesOriginales = detalleRepository.findByAsientoId(original.getIdAsiento());
        if (detallesOriginales.isEmpty() && original.getDetalles() != null) {
            detallesOriginales = original.getDetalles();
        }
        List<DetalleAsiento> espejo = new ArrayList<>(detallesOriginales.size());
        for (DetalleAsiento d : detallesOriginales) {
            espejo.add(crearDetalle(reversion, d.getCuenta(), d.getHaber(), d.getDebe(),
                "Reversión: " + d.getDescripcion()));
        }
        reversion.setDetalles(espejo);
        reversion.contabilizar();
        return asientoRepository.save(reversion);
    }

    private List<CierreAnualMesEstadoDTO> construirEstadoMeses(int anio) {
        Map<Integer, PeriodoContable> porMes = new HashMap<>();
        for (PeriodoContable p : periodoRepository.findByAnioOrderByMesAsc(anio)) {
            porMes.put(p.getMes(), p);
        }
        List<CierreAnualMesEstadoDTO> lista = new ArrayList<>(12);
        for (int mes = 1; mes <= 12; mes++) {
            YearMonth ym = YearMonth.of(anio, mes);
            PeriodoContable p = porMes.get(mes);
            EstadoPeriodoContable estado = p != null ? p.getEstado() : EstadoPeriodoContable.ABIERTO;
            boolean tieneAsientos = asientoRepository.countByFechaBetweenAndCierreAnualIdIsNull(
                ym.atDay(1), ym.atEndOfMonth()) > 0;
            lista.add(new CierreAnualMesEstadoDTO(mes, PeriodoContableCerradoException.formatearPeriodo(ym), estado, tieneAsientos));
        }
        return lista;
    }

    private CuentaContable resolverCuentaHoja(String clave) {
        ParametroContable p = parametroRepository.findByClave(clave)
            .orElseThrow(() -> new PeriodoContableOperacionException("Falta configurar el parámetro contable " + clave));
        CuentaContable c = p.getCuentaContable();
        if (c == null || !Boolean.TRUE.equals(c.getActiva()) || !Boolean.TRUE.equals(c.getAceptaMovimientos())) {
            throw new PeriodoContableOperacionException(
                "La cuenta configurada en " + clave + " debe estar activa y aceptar movimientos");
        }
        return c;
    }

    private DetalleAsiento crearDetalle(AsientoContable asiento, CuentaContable cuenta,
            BigDecimal debe, BigDecimal haber, String descripcion) {
        DetalleAsiento d = new DetalleAsiento();
        d.setAsiento(asiento);
        d.setCuenta(cuenta);
        d.setDebe(debe != null ? debe : BigDecimal.ZERO);
        d.setHaber(haber != null ? haber : BigDecimal.ZERO);
        d.setDescripcion(descripcion != null && descripcion.length() > 500 ? descripcion.substring(0, 500) : descripcion);
        return d;
    }

    private CierreAnualHistorialDTO toHistorialDTO(CierreAnual c) {
        return new CierreAnualHistorialDTO(
            c.getId(), c.getAnio(), c.getEstado(), c.getResultadoNeto(),
            numeroAsiento(c.getAsientoCierreId()),
            numeroAsiento(c.getAsientoTrasladoId()),
            numeroAsiento(c.getAsientoReversionCierreId()),
            numeroAsiento(c.getAsientoReversionTrasladoId()),
            c.getCerradoPorNombre(), c.getFechaCierre(),
            c.getRevertidoPorNombre(), c.getFechaReversion(), c.getMotivoReversion()
        );
    }

    private String numeroAsiento(Long asientoId) {
        return asientoId == null ? null
            : asientoRepository.findById(asientoId).map(AsientoContable::getNumero).orElse(null);
    }

    private static BigDecimal sumarPorTipo(List<CierreAnualCuentaPreviewDTO> cuentas, TipoCuenta tipo) {
        return cuentas.stream()
            .filter(c -> tipo.name().equals(c.tipo()))
            .map(CierreAnualCuentaPreviewDTO::saldoPorNaturaleza)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void registrarActividad(Integer usuarioId, String tipo, String descripcion, Long cierreId) {
        if (usuarioId == null || actividadService == null) {
            return;
        }
        try {
            actividadService.registrarActividad(usuarioId, tipo, descripcion, "CIERRE_ANUAL",
                cierreId != null ? cierreId.intValue() : null);
        } catch (Exception e) {
            log.warn("No se pudo registrar actividad {}: {}", tipo, e.getMessage());
        }
    }

    private static String validarMotivo(String motivo) {
        String limpio = motivo != null ? motivo.trim() : "";
        if (limpio.length() < PeriodoContableService.MOTIVO_MIN || limpio.length() > PeriodoContableService.MOTIVO_MAX) {
            throw new IllegalArgumentException(
                "El motivo de reversión es obligatorio y debe tener entre "
                    + PeriodoContableService.MOTIVO_MIN + " y " + PeriodoContableService.MOTIVO_MAX + " caracteres");
        }
        return limpio;
    }

    private static String normalizarUsuario(String nombre) {
        return (nombre != null && !nombre.isBlank()) ? nombre.trim() : "sistema";
    }

    private static void validarAnio(int anio) {
        if (anio < 2000 || anio > 2100) {
            throw new IllegalArgumentException("Año inválido: " + anio);
        }
    }
}
