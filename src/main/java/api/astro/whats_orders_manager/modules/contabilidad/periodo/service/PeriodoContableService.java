package api.astro.whats_orders_manager.modules.contabilidad.periodo.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.repository.CierreAnualRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PeriodoFotoDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PeriodoHistorialDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PeriodoMensualDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PrevalidacionCierreDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.AccionPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableOperacionException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableFoto;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableHistorial;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionBalanceCuadrado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionCierre;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionOmitible;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableFotoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableHistorialRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.repository.UsuarioRepository;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Orquestación del ciclo de vida de períodos contables mensuales: consulta anual, prevalidación,
 * cierre con foto de totales e historial inmutable, y reapertura con motivo (ADR-079).
 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class PeriodoContableService {

    public static final int MOTIVO_MIN = 10;
    public static final int MOTIVO_MAX = 300;
    public static final String MOTIVO_CIERRE_DEFECTO = "Cierre mensual";
    public static final String MSG_EXCEPCION_NO_APLICA = "La excepción solo aplica cuando el D-105 bloquea el cierre";

    private final PeriodoContableRepository periodoRepository;
    private final PeriodoContableFotoRepository fotoRepository;
    private final PeriodoContableHistorialRepository historialRepository;
    private final AsientoContableRepository asientoRepository;
    private final DetalleAsientoRepository detalleRepository;
    private final CalculoContableService calculoContableService;
    private final List<PrevalidacionCierre> prevalidaciones;
    private final UsuarioRepository usuarioRepository;
    private final UsuarioActividadService actividadService;
    private final Clock clock;
    private final CierreAnualRepository cierreAnualRepository;

    @Autowired
    public PeriodoContableService(
            PeriodoContableRepository periodoRepository,
            PeriodoContableFotoRepository fotoRepository,
            PeriodoContableHistorialRepository historialRepository,
            AsientoContableRepository asientoRepository,
            DetalleAsientoRepository detalleRepository,
            CalculoContableService calculoContableService,
            List<PrevalidacionCierre> prevalidaciones,
            UsuarioRepository usuarioRepository,
            UsuarioActividadService actividadService,
            Clock clock,
            CierreAnualRepository cierreAnualRepository) {
        this.periodoRepository = periodoRepository;
        this.fotoRepository = fotoRepository;
        this.historialRepository = historialRepository;
        this.asientoRepository = asientoRepository;
        this.detalleRepository = detalleRepository;
        this.calculoContableService = calculoContableService;
        this.prevalidaciones = prevalidaciones;
        this.usuarioRepository = usuarioRepository;
        this.actividadService = actividadService;
        this.clock = clock;
        this.cierreAnualRepository = cierreAnualRepository;
    }

    /** Constructor de compatibilidad para pruebas unitarias previas a T-069. */
    public PeriodoContableService(
            PeriodoContableRepository periodoRepository,
            PeriodoContableFotoRepository fotoRepository,
            PeriodoContableHistorialRepository historialRepository,
            AsientoContableRepository asientoRepository,
            DetalleAsientoRepository detalleRepository,
            CalculoContableService calculoContableService,
            List<PrevalidacionCierre> prevalidaciones,
            UsuarioRepository usuarioRepository,
            UsuarioActividadService actividadService,
            Clock clock) {
        this(periodoRepository, fotoRepository, historialRepository, asientoRepository, detalleRepository,
            calculoContableService, prevalidaciones, usuarioRepository, actividadService, clock, null);
    }

    /** Lista los 12 meses de un año con su estado, totales y acciones habilitadas. */
    public List<PeriodoMensualDTO> listarAnio(int anio) {
        validarAnio(anio);
        LocalDate hoy = LocalDate.now(clock);
        YearMonth mesActual = YearMonth.from(hoy);
        Map<Integer, PeriodoContable> porMes = new HashMap<>();
        for (PeriodoContable p : periodoRepository.findByAnioOrderByMesAsc(anio)) {
            porMes.put(p.getMes(), p);
        }
        Optional<PeriodoContable> ultimoCerrado = periodoRepository
            .findFirstByEstadoOrderByAnioDescMesDesc(EstadoPeriodoContable.CERRADO);

        List<PeriodoMensualDTO> lista = new ArrayList<>(12);
        for (int mes = 1; mes <= 12; mes++) {
            YearMonth ym = YearMonth.of(anio, mes);
            PeriodoContable entidad = porMes.get(mes);
            EstadoPeriodoContable estado = entidad != null ? entidad.getEstado() : EstadoPeriodoContable.ABIERTO;
            long contabilizados = asientoRepository.countByEstadoAndFechaBetweenAndCierreAnualIdIsNull(
                EstadoAsiento.CONTABILIZADO, ym.atDay(1), ym.atEndOfMonth());
            long borradores = asientoRepository.countByEstadoAndFechaBetween(
                EstadoAsiento.BORRADOR, ym.atDay(1), ym.atEndOfMonth());
            TotalesMes totales = calcularTotalesContabilizados(ym);

            boolean esUltimoCerrado = ultimoCerrado.isPresent()
                && ultimoCerrado.get().getAnio() == anio
                && ultimoCerrado.get().getMes() == mes;
            boolean bloqueadoPorCierreAnual = mes == 12 && tieneCierreAnualVigente(anio);
            boolean puedeCerrar = estado == EstadoPeriodoContable.ABIERTO && ym.isBefore(mesActual);
            boolean puedeReabrir = estado == EstadoPeriodoContable.CERRADO && esUltimoCerrado && !bloqueadoPorCierreAnual;

            lista.add(new PeriodoMensualDTO(
                entidad != null ? entidad.getId() : null,
                anio, mes, PeriodoContableCerradoException.formatearPeriodo(ym), estado,
                contabilizados, borradores, totales.debe(), totales.haber(),
                entidad != null ? entidad.getFechaCierre() : null,
                entidad != null ? nombreUsuario(entidad.getCerradoPor()) : null,
                entidad != null ? entidad.getFechaReapertura() : null,
                entidad != null ? entidad.getMotivoReapertura() : null,
                puedeCerrar, puedeReabrir
            ));
        }
        return lista;
    }

    /** Ejecuta todas las prevalidaciones registradas para un período sin modificar estado. */
    public PrevalidacionCierreDTO prevalidarCierre(int anio, int mes) {
        YearMonth ym = validarYearMonth(anio, mes);
        LocalDate hoy = LocalDate.now(clock);
        List<String> bloqueantes = evaluarPrevalidaciones(ym, hoy, false);
        boolean bloqueoD105 = !evaluarOmitibles(ym, hoy).isEmpty();
        if (periodoRepository.existsByAnioAndMesAndEstado(anio, mes, EstadoPeriodoContable.CERRADO)) {
            bloqueantes.add("El periodo " + PeriodoContableCerradoException.formatearPeriodo(ym) + " ya está cerrado");
        }
        long contabilizados = asientoRepository.countByEstadoAndFechaBetweenAndCierreAnualIdIsNull(
            EstadoAsiento.CONTABILIZADO, ym.atDay(1), ym.atEndOfMonth());
        TotalesMes totales = calcularTotalesContabilizados(ym);
        return new PrevalidacionCierreDTO(
            anio, mes, PeriodoContableCerradoException.formatearPeriodo(ym),
            bloqueantes.isEmpty(), List.copyOf(bloqueantes), contabilizados, totales.debe(), totales.haber(),
            bloqueoD105, false
        );
    }

    /**
     * Cierra un período mensual: revalida todas las reglas, persiste la foto de totales por cuenta y
     * del balance de comprobación, y registra una fila inmutable en el historial (ADR-079 §1 y §5).
     */
    @Transactional
    public PeriodoContable cerrarPeriodo(int anio, int mes, Integer usuarioId, String usuarioNombre) {
        return cerrarPeriodo(anio, mes, usuarioId, usuarioNombre, false, null);
    }

    /**
     * Cierra un período; con {@code sinD105} omite solo las prevalidaciones {@link PrevalidacionOmitible} (el D-105 del
     * trimestre) y exige un motivo de 10 a 300 caracteres que queda en el historial como {@code CIERRE_SIN_D105}. La
     * excepción solo se acepta si el D-105 bloquea el cierre (T-073, ADR-087 §5). El permiso lo verifica el controlador.
     */
    @Transactional
    public PeriodoContable cerrarPeriodo(int anio, int mes, Integer usuarioId, String usuarioNombre, boolean sinD105,
                                         String motivoSinD105) {
        YearMonth ym = validarYearMonth(anio, mes);
        LocalDate hoy = LocalDate.now(clock);
        LocalDateTime ahora = LocalDateTime.now(clock);

        Optional<PeriodoContable> existente = periodoRepository.findByAnioAndMesForUpdate(anio, mes);
        if (existente.isPresent() && existente.get().estaCerrado()) {
            throw new PeriodoContableOperacionException(
                "El periodo " + PeriodoContableCerradoException.formatearPeriodo(ym) + " ya está cerrado");
        }

        String motivoExcepcion = null;
        if (sinD105) {
            motivoExcepcion = validarMotivoExcepcion(motivoSinD105);
            if (evaluarOmitibles(ym, hoy).isEmpty()) {
                throw new IllegalArgumentException(MSG_EXCEPCION_NO_APLICA);
            }
        }
        List<String> bloqueantes = evaluarPrevalidaciones(ym, hoy, sinD105);
        if (!bloqueantes.isEmpty()) {
            throw new PeriodoContableOperacionException(bloqueantes);
        }

        long contabilizados = asientoRepository.countByEstadoAndFechaBetweenAndCierreAnualIdIsNull(
            EstadoAsiento.CONTABILIZADO, ym.atDay(1), ym.atEndOfMonth());
        List<CalculoContableService.SaldoCuenta> balance = calculoContableService.generarBalanceComprobacionSinCierreAnual(
            ym.atDay(1), ym.atEndOfMonth());

        BigDecimal totalDebe = BigDecimal.ZERO;
        BigDecimal totalHaber = BigDecimal.ZERO;
        BigDecimal totalDeudor = BigDecimal.ZERO;
        BigDecimal totalAcreedor = BigDecimal.ZERO;
        for (CalculoContableService.SaldoCuenta s : balance) {
            totalDebe = totalDebe.add(s.getDebe());
            totalHaber = totalHaber.add(s.getHaber());
            totalDeudor = totalDeudor.add(s.getSaldoDeudor());
            totalAcreedor = totalAcreedor.add(s.getSaldoAcreedor());
        }

        PeriodoContable periodo = existente.orElseGet(() -> PeriodoContable.builder().anio(anio).mes(mes).build());
        periodo.setEstado(EstadoPeriodoContable.CERRADO);
        periodo.setCerradoPor(usuarioId);
        periodo.setFechaCierre(ahora);
        periodo.setTotalDebeCierre(totalDebe);
        periodo.setTotalHaberCierre(totalHaber);
        periodo.setCantidadAsientosCierre((int) contabilizados);
        periodo = periodoRepository.save(periodo);

        fotoRepository.deleteByPeriodoId(periodo.getId());
        List<PeriodoContableFoto> filasFoto = new ArrayList<>(balance.size() + 1);
        for (CalculoContableService.SaldoCuenta s : balance) {
            filasFoto.add(PeriodoContableFoto.builder()
                .periodo(periodo)
                .cuentaId(s.getCuenta().getIdCuenta())
                .cuentaCodigo(s.getCuenta().getCodigo())
                .cuentaNombre(s.getCuenta().getNombre())
                .esTotalGeneral(false)
                .totalDebe(s.getDebe())
                .totalHaber(s.getHaber())
                .saldo(s.getSaldo())
                .saldoDeudor(s.getSaldoDeudor())
                .saldoAcreedor(s.getSaldoAcreedor())
                .fechaFoto(ahora)
                .build());
        }
        filasFoto.add(PeriodoContableFoto.builder()
            .periodo(periodo)
            .cuentaNombre("TOTAL BALANCE DE COMPROBACIÓN")
            .esTotalGeneral(true)
            .totalDebe(totalDebe)
            .totalHaber(totalHaber)
            .saldo(totalDebe.subtract(totalHaber))
            .saldoDeudor(totalDeudor)
            .saldoAcreedor(totalAcreedor)
            .fechaFoto(ahora)
            .build());
        fotoRepository.saveAll(filasFoto);

        String actor = normalizarUsuario(usuarioNombre);
        historialRepository.save(PeriodoContableHistorial.builder()
            .periodo(periodo)
            .accion(sinD105 ? AccionPeriodoContable.CIERRE_SIN_D105 : AccionPeriodoContable.CIERRE)
            .usuarioId(usuarioId)
            .usuarioNombre(actor)
            .fechaHora(ahora)
            .motivo(sinD105 ? motivoExcepcion : MOTIVO_CIERRE_DEFECTO)
            .totalDebe(totalDebe)
            .totalHaber(totalHaber)
            .cantidadAsientos((int) contabilizados)
            .build());

        if (sinD105) {
            registrarActividad(usuarioId, "CIERRE_PERIODO_SIN_D105",
                "Cierre del periodo " + PeriodoContableCerradoException.formatearPeriodo(ym) + " sin D-105: " + motivoExcepcion,
                periodo.getId());
        } else {
            registrarActividad(usuarioId, "CIERRE_PERIODO_CONTABLE",
                "Cierre del periodo " + PeriodoContableCerradoException.formatearPeriodo(ym), periodo.getId());
        }
        log.info("Período {} cerrado por {} (asientos={}, debe={}, haber={})",
            PeriodoContableCerradoException.formatearPeriodo(ym), actor, contabilizados, totalDebe, totalHaber);
        return periodo;
    }

    /**
     * Reabre el último período cerrado con motivo obligatorio de 10 a 300 caracteres (ADR-079 §6).
     */
    @Transactional
    public PeriodoContable reabrirPeriodo(int anio, int mes, String motivo, Integer usuarioId, String usuarioNombre) {
        YearMonth ym = validarYearMonth(anio, mes);
        String motivoLimpio = validarMotivoReapertura(motivo);
        LocalDateTime ahora = LocalDateTime.now(clock);

        PeriodoContable periodo = periodoRepository.findByAnioAndMesForUpdate(anio, mes)
            .filter(PeriodoContable::estaCerrado)
            .orElseThrow(() -> new PeriodoContableOperacionException(
                "El periodo " + PeriodoContableCerradoException.formatearPeriodo(ym) + " no está cerrado"));

        PeriodoContable ultimoCerrado = periodoRepository
            .findFirstByEstadoOrderByAnioDescMesDesc(EstadoPeriodoContable.CERRADO)
            .orElseThrow(() -> new PeriodoContableOperacionException("No existe ningún periodo cerrado"));

        if (ultimoCerrado.getAnio() != anio || ultimoCerrado.getMes() != mes) {
            throw new PeriodoContableOperacionException("Solo se puede reabrir el último periodo cerrado ("
                + PeriodoContableCerradoException.formatearPeriodo(ultimoCerrado.toYearMonth()) + ")");
        }
        if (mes == 12 && tieneCierreAnualVigente(anio)) {
            throw new PeriodoContableOperacionException(
                "No se puede reabrir diciembre de " + anio + " mientras el cierre anual " + anio
                    + " esté vigente. Revierta primero el cierre anual.");
        }

        periodo.setEstado(EstadoPeriodoContable.ABIERTO);
        periodo.setReabiertoPor(usuarioId);
        periodo.setFechaReapertura(ahora);
        periodo.setMotivoReapertura(motivoLimpio);
        periodo = periodoRepository.save(periodo);

        String actor = normalizarUsuario(usuarioNombre);
        historialRepository.save(PeriodoContableHistorial.builder()
            .periodo(periodo)
            .accion(AccionPeriodoContable.REAPERTURA)
            .usuarioId(usuarioId)
            .usuarioNombre(actor)
            .fechaHora(ahora)
            .motivo(motivoLimpio)
            .totalDebe(periodo.getTotalDebeCierre())
            .totalHaber(periodo.getTotalHaberCierre())
            .cantidadAsientos(periodo.getCantidadAsientosCierre())
            .build());

        registrarActividad(usuarioId, "REAPERTURA_PERIODO_CONTABLE",
            "Reapertura del periodo " + PeriodoContableCerradoException.formatearPeriodo(ym) + ": " + motivoLimpio,
            periodo.getId());
        log.info("Período {} reabierto por {}: {}",
            PeriodoContableCerradoException.formatearPeriodo(ym), actor, motivoLimpio);
        return periodo;
    }

    public List<PeriodoFotoDTO> obtenerFoto(int anio, int mes) {
        validarYearMonth(anio, mes);
        return periodoRepository.findByAnioAndMes(anio, mes)
            .map(p -> fotoRepository.findByPeriodoIdOrderByEsTotalGeneralAscCuentaCodigoAsc(p.getId()).stream()
                .map(f -> new PeriodoFotoDTO(
                    f.getCuentaId(), f.getCuentaCodigo(), f.getCuentaNombre(), f.isEsTotalGeneral(),
                    f.getTotalDebe(), f.getTotalHaber(), f.getSaldo(), f.getSaldoDeudor(), f.getSaldoAcreedor(),
                    f.getFechaFoto()))
                .toList())
            .orElse(List.of());
    }

    public List<PeriodoHistorialDTO> obtenerHistorial(int anio, int mes) {
        validarYearMonth(anio, mes);
        return periodoRepository.findByAnioAndMes(anio, mes)
            .map(p -> historialRepository.findByPeriodoIdOrderByFechaHoraDescIdDesc(p.getId()).stream()
                .map(this::toHistorialDTO)
                .toList())
            .orElse(List.of());
    }

    public List<PeriodoHistorialDTO> obtenerHistorialGeneral() {
        return historialRepository.findAllWithPeriodoOrderByFechaHoraDescIdDesc().stream()
            .map(this::toHistorialDTO)
            .toList();
    }

    private List<String> evaluarPrevalidaciones(YearMonth ym, LocalDate hoy, boolean omitirOmitibles) {
        List<String> bloqueantes = new ArrayList<>();
        for (PrevalidacionCierre regla : prevalidaciones) {
            if (omitirOmitibles && regla instanceof PrevalidacionOmitible) {
                continue;
            }
            regla.validar(ym, hoy).ifPresent(bloqueantes::add);
        }
        return bloqueantes;
    }

    /** Bloqueos de las prevalidaciones que la excepción «cerrar sin D-105» puede omitir. */
    private List<String> evaluarOmitibles(YearMonth ym, LocalDate hoy) {
        List<String> bloqueantes = new ArrayList<>();
        for (PrevalidacionCierre regla : prevalidaciones) {
            if (regla instanceof PrevalidacionOmitible) {
                regla.validar(ym, hoy).ifPresent(bloqueantes::add);
            }
        }
        return bloqueantes;
    }

    private static String validarMotivoExcepcion(String motivo) {
        String limpio = motivo != null ? motivo.trim() : "";
        if (limpio.length() < MOTIVO_MIN || limpio.length() > MOTIVO_MAX) {
            throw new IllegalArgumentException(
                "El motivo para cerrar sin D-105 es obligatorio y debe tener entre " + MOTIVO_MIN + " y "
                    + MOTIVO_MAX + " caracteres");
        }
        return limpio;
    }

    private boolean tieneCierreAnualVigente(int anio) {
        return cierreAnualRepository != null
            && cierreAnualRepository.existsByAnioAndEstado(anio, EstadoCierreAnual.VIGENTE);
    }

    private TotalesMes calcularTotalesContabilizados(YearMonth ym) {
        Object[] fila = PrevalidacionBalanceCuadrado.extraerFilaTotales(
            detalleRepository.calcularTotalesPeriodoSinCierreAnual(ym.atDay(1), ym.atEndOfMonth()));
        BigDecimal debe = PrevalidacionBalanceCuadrado.aBigDecimal(fila != null && fila.length > 0 ? fila[0] : null);
        BigDecimal haber = PrevalidacionBalanceCuadrado.aBigDecimal(fila != null && fila.length > 1 ? fila[1] : null);
        return new TotalesMes(debe, haber);
    }

    private PeriodoHistorialDTO toHistorialDTO(PeriodoContableHistorial h) {
        PeriodoContable p = h.getPeriodo();
        return new PeriodoHistorialDTO(
            h.getId(), p.getAnio(), p.getMes(),
            PeriodoContableCerradoException.formatearPeriodo(p.toYearMonth()),
            h.getAccion(), h.getUsuarioId(), h.getUsuarioNombre(), h.getFechaHora(),
            h.getMotivo(), h.getTotalDebe(), h.getTotalHaber(), h.getCantidadAsientos()
        );
    }

    private String nombreUsuario(Integer usuarioId) {
        if (usuarioId == null) {
            return "sistema";
        }
        return usuarioRepository.findById(usuarioId).map(Usuario::getNombre).orElse("Usuario #" + usuarioId);
    }

    private void registrarActividad(Integer usuarioId, String tipo, String descripcion, Long periodoId) {
        if (usuarioId == null || actividadService == null) {
            return;
        }
        try {
            actividadService.registrarActividad(usuarioId, tipo, descripcion, "PERIODO_CONTABLE",
                periodoId != null ? periodoId.intValue() : null);
        } catch (Exception e) {
            log.warn("No se pudo registrar actividad {}: {}", tipo, e.getMessage());
        }
    }

    private static String validarMotivoReapertura(String motivo) {
        String limpio = motivo != null ? motivo.trim() : "";
        if (limpio.length() < MOTIVO_MIN || limpio.length() > MOTIVO_MAX) {
            throw new IllegalArgumentException(
                "El motivo de reapertura es obligatorio y debe tener entre " + MOTIVO_MIN + " y "
                    + MOTIVO_MAX + " caracteres");
        }
        return limpio;
    }

    private static String normalizarUsuario(String usuarioNombre) {
        return (usuarioNombre != null && !usuarioNombre.isBlank()) ? usuarioNombre.trim() : "sistema";
    }

    private static void validarAnio(int anio) {
        if (anio < 2000 || anio > 2100) {
            throw new IllegalArgumentException("Año inválido: " + anio);
        }
    }

    private static YearMonth validarYearMonth(int anio, int mes) {
        validarAnio(anio);
        if (mes < 1 || mes > 12) {
            throw new IllegalArgumentException("Mes inválido: " + mes);
        }
        return YearMonth.of(anio, mes);
    }

    private record TotalesMes(BigDecimal debe, BigDecimal haber) {}
}
