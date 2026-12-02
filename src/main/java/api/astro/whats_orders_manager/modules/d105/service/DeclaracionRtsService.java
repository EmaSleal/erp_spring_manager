package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionRtsDTO;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionesRtsVistaDTO;
import api.astro.whats_orders_manager.modules.d105.model.DeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.DeclaracionRtsCategoria;
import api.astro.whats_orders_manager.modules.d105.model.DeclaracionRtsLinea;
import api.astro.whats_orders_manager.modules.d105.model.EstadoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.RedondeoRts;
import api.astro.whats_orders_manager.modules.d105.model.TipoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.repository.D105LineaRepository;
import api.astro.whats_orders_manager.modules.d105.repository.DeclaracionRtsRepository;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Estado;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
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
import java.util.NoSuchElementException;

/**
 * Declaración D-105 del régimen simplificado (T-072, ADR-087, docs/diseno/DECLARACION_D105.md): congela el cálculo de
 * {@link D105CalculoService} y lleva el ciclo CALCULADA → PRESENTADA → PAGADA con rectificativas, generando los asientos de
 * cuota, pago y diferencia con {@link AsientoDeclaracionRtsService}.
 *
 * Coexistencia con el régimen general: solo actúa sobre trimestres con días SIMPLIFICADO, y eso lo decide la política
 * ({@link PoliticaRegimenReporte}); este servicio nunca consulta el régimen directamente ni toca cuentas o asientos del
 * régimen general.
 *
 * Errores: IllegalArgumentException (400, datos inválidos), {@link DeclaracionRtsConflictoException} y demás
 * IllegalStateException (409, estado o período), NoSuchElementException (404). Las fechas salen del Clock inyectado.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeclaracionRtsService {

    public static final String CUENTA_PAGO_POR_DEFECTO = "1.1.01.001";
    public static final String MSG_SIN_DIAS_SIMPLIFICADO = "El trimestre no tuvo días en régimen simplificado; no hay D-105 que declarar";
    public static final String MSG_SIN_DIFERENCIA = "No hay diferencia que rectificar";
    public static final String MSG_SIN_MONTO_POR_PAGAR =
        "La declaración no tiene monto por pagar (el total neto es cero o a favor); el saldo a favor se compensa fuera del ERP";
    public static final String MSG_CAMBIO = "El cálculo cambió desde que se contabilizó; recalcule antes de presentar";
    public static final String MSG_INCOMPLETO = "El cálculo del D-105 está incompleto (líneas sin tarifa, con tarifa sin categoría o "
        + "en moneda extranjera sin tipo de cambio); corrija las compras antes de declarar";
    public static final String MSG_AVISO_RECALCULAR = "Los parámetros del trimestre cambiaron desde que se contabilizó; recalcule";
    public static final int MOTIVO_MIN = 10;
    public static final int MOTIVO_MAX = 300;
    public static final int NUMERO_TRIBU_MAX = 50;

    public static final String ACCION_CALCULAR = "CALCULAR";
    public static final String ACCION_RECALCULAR = "RECALCULAR";
    public static final String ACCION_ANULAR = "ANULAR";
    public static final String ACCION_PRESENTAR = "PRESENTAR";
    public static final String ACCION_PAGAR = "PAGAR";
    public static final String ACCION_RECTIFICAR = "RECTIFICAR";

    private static final String ENTIDAD = "DeclaracionRts";

    private final DeclaracionRtsRepository repository;
    private final D105CalculoService calculo;
    private final ParametroRtsService parametros;
    private final PoliticaRegimenReporte politica;
    private final AsientoDeclaracionRtsService asientos;
    private final ValidadorPeriodoAsiento validadorPeriodo;
    private final CuentaContableRepository cuentas;
    private final D105LineaRepository lineasCxp;
    private final UsuarioActividadService actividad;
    private final Clock clock;

    // ── Consulta ─────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public DeclaracionesRtsVistaDTO consultar(Integer anio, Integer trimestre, boolean puedeDeclarar) {
        LocalDate hoy = hoy();
        D105Periodo p = D105Periodo.resolver("trimestral", anio, trimestre, null, hoy);
        List<DeclaracionRts> cadena = repository.findByAnioAndTrimestreOrderByIdAsc(p.anio(), p.trimestre());
        DeclaracionRts vigente = vigenteDe(cadena);

        D105Resultado resultado = null;
        String hoyError = null;
        try {
            if (politica.intervalosSimplificado(p.desde(), p.hasta()).simplificado().isEmpty()) {
                hoyError = MSG_SIN_DIAS_SIMPLIFICADO;
            } else {
                resultado = calculo.calcular(p.desde(), p.hasta());
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            hoyError = e.getMessage();
        }
        boolean completo = resultado != null && resultado.estado() == Estado.COMPLETO;
        boolean difiere = vigente != null && resultado != null && difiere(vigente, resultado);

        DeclaracionesRtsVistaDTO.Hoy hoyDto = resultado == null ? null : new DeclaracionesRtsVistaDTO.Hoy(resultado.estado().name(),
            DeclaracionRtsDTO.texto(resultado.totalComputable()), DeclaracionRtsDTO.texto(resultado.cuotaIva()),
            DeclaracionRtsDTO.texto(resultado.renta()), DeclaracionRtsDTO.texto(resultado.cuotaTotal()));
        List<String> acciones = puedeDeclarar ? acciones(p, vigente, resultado, completo, difiere, hoy) : List.of();
        boolean declarada = vigente != null
            && (vigente.getEstado() == EstadoDeclaracionRts.PRESENTADA || vigente.getEstado() == EstadoDeclaracionRts.PAGADA);
        List<DeclaracionesRtsVistaDTO.Cambio> cambios = declarada && resultado != null ? cambiosDesdeLaPresentacion(vigente, resultado) : null;
        DeclaracionesRtsVistaDTO.DiferenciaCambios diferencia = cambios != null && completo
            ? new DeclaracionesRtsVistaDTO.DiferenciaCambios(
                DeclaracionRtsDTO.texto(resultado.cuotaIva().subtract(vigente.getCuotaIva())),
                DeclaracionRtsDTO.texto(resultado.renta().subtract(vigente.getRenta()))) : null;
        return new DeclaracionesRtsVistaDTO(p.anio(), p.trimestre(), p.desde(), p.hasta(), puedeDeclarar,
            vigente == null ? null : DeclaracionRtsDTO.de(vigente), cadena.stream().map(DeclaracionRtsDTO::de).toList(), hoyDto,
            hoyError, difiere, saldoAFavor(cadena), acciones, avisoRecalcular(vigente, p), cambios, diferencia,
            resultado == null ? 0 : resultado.borradoresSinConfirmar());
    }

    /** La vigente CALCULADA se congeló con un tramo que ya no es el vigente en el último día del trimestre (P-145). */
    private String avisoRecalcular(DeclaracionRts vigente, D105Periodo p) {
        if (vigente == null || vigente.getEstado() != EstadoDeclaracionRts.CALCULADA) {
            return null;
        }
        try {
            return parametros.vigenteEn(p.hasta()).getId().equals(vigente.getParametroRtsId()) ? null : MSG_AVISO_RECALCULAR;
        } catch (IllegalStateException e) {
            return null;
        }
    }

    /**
     * Compara las líneas incluidas de hoy con las congeladas en la declaración vigente (clave: línea de CxP): NUEVA, ANULADA
     * (ya no entra: CxP anulada o línea que dejó de cumplir) o CAMBIADA (monto computable o categoría distintos).
     */
    private List<DeclaracionesRtsVistaDTO.Cambio> cambiosDesdeLaPresentacion(DeclaracionRts vigente, D105Resultado hoy) {
        Map<Long, DeclaracionRtsLinea> congeladas = new java.util.TreeMap<>();
        for (DeclaracionRtsLinea l : vigente.getLineas()) {
            if (l.isIncluida()) {
                congeladas.put(l.getCxpLineaId(), l);
            }
        }
        Map<Long, D105Resultado.Linea> actuales = new java.util.TreeMap<>();
        for (D105Resultado.Linea l : hoy.lineas()) {
            if (l.incluida() && l.lineaId() != null) {
                actuales.put(l.lineaId(), l);
            }
        }
        List<Long> soloCongeladas = congeladas.keySet().stream().filter(k -> !actuales.containsKey(k)).toList();
        Map<Long, api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea> detalle = new HashMap<>();
        if (!soloCongeladas.isEmpty()) {
            for (var l : lineasCxp.findAllById(soloCongeladas)) {
                detalle.put(l.getId(), l);
            }
        }
        List<DeclaracionesRtsVistaDTO.Cambio> cambios = new ArrayList<>();
        for (Map.Entry<Long, D105Resultado.Linea> e : actuales.entrySet()) {
            D105Resultado.Linea h = e.getValue();
            DeclaracionRtsLinea c = congeladas.get(e.getKey());
            if (c == null) {
                cambios.add(new DeclaracionesRtsVistaDTO.Cambio("NUEVA", h.cxpId(), h.lineaId(), h.cxpNumero(), h.fechaComprobante(),
                    null, nombre(h.categoria()), null, DeclaracionRtsDTO.texto(h.montoComputableCrc())));
            } else if (c.getMontoComputable().compareTo(h.montoComputableCrc()) != 0 || c.getCategoria() != h.categoria()) {
                cambios.add(new DeclaracionesRtsVistaDTO.Cambio("CAMBIADA", h.cxpId(), h.lineaId(), h.cxpNumero(), h.fechaComprobante(),
                    nombre(c.getCategoria()), nombre(h.categoria()), DeclaracionRtsDTO.texto(c.getMontoComputable()),
                    DeclaracionRtsDTO.texto(h.montoComputableCrc())));
            }
        }
        for (Long id : soloCongeladas) {
            DeclaracionRtsLinea c = congeladas.get(id);
            var linea = detalle.get(id);
            var cxp = linea != null ? linea.getCuentaPorPagar() : null;
            cambios.add(new DeclaracionesRtsVistaDTO.Cambio("ANULADA", c.getCxpId(), c.getCxpLineaId(),
                cxp != null ? cxp.getNumero() : null,
                cxp != null ? (cxp.getFechaComprobante() != null ? cxp.getFechaComprobante() : cxp.getFechaEmision()) : null,
                nombre(c.getCategoria()), null, DeclaracionRtsDTO.texto(c.getMontoComputable()), null));
        }
        cambios.sort(java.util.Comparator.comparing(DeclaracionesRtsVistaDTO.Cambio::cxpId)
            .thenComparing(DeclaracionesRtsVistaDTO.Cambio::cxpLineaId));
        return cambios;
    }

    private static String nombre(Enum<?> e) {
        return e == null ? null : e.name();
    }

    private List<String> acciones(D105Periodo p, DeclaracionRts vigente, D105Resultado resultado, boolean completo,
                                  boolean difiere, LocalDate hoy) {
        List<String> a = new ArrayList<>();
        if (vigente == null) {
            if (hoy.isAfter(p.hasta()) && completo && !validadorPeriodo.estaCerrado(p.hasta())) {
                a.add(ACCION_CALCULAR);
            }
            return a;
        }
        switch (vigente.getEstado()) {
            case CALCULADA -> {
                LocalDate fechaAsiento = vigente.getAsientoCuota() != null ? vigente.getAsientoCuota().getFecha()
                    : (vigente.esRectificativa() ? hoy : p.hasta());
                if (!validadorPeriodo.estaCerrado(fechaAsiento)) {
                    if (completo) {
                        a.add(ACCION_RECALCULAR);
                    }
                    a.add(ACCION_ANULAR);
                }
                if (completo && !difiere) {
                    a.add(ACCION_PRESENTAR);
                }
            }
            case PRESENTADA -> {
                if (montoIva(vigente).add(montoRenta(vigente)).signum() > 0) {
                    a.add(ACCION_PAGAR);
                }
                agregarRectificar(a, vigente, resultado, completo, hoy);
            }
            case PAGADA -> agregarRectificar(a, vigente, resultado, completo, hoy);
            default -> { }
        }
        return a;
    }

    private void agregarRectificar(List<String> a, DeclaracionRts vigente, D105Resultado resultado, boolean completo,
                                   LocalDate hoy) {
        if (completo && !validadorPeriodo.estaCerrado(hoy)
            && (resultado.cuotaIva().compareTo(vigente.getCuotaIva()) != 0 || resultado.renta().compareTo(vigente.getRenta()) != 0)) {
            a.add(ACCION_RECTIFICAR);
        }
    }

    /**
     * Saldo deudor de 2.1.02.003 y 2.1.02.004 en los asientos de cuota y pago vigentes de las declaraciones no anuladas del
     * trimestre (un asiento revertido deja de estar enlazado, así que el par reversado no cuenta). {@code iva} y {@code renta}
     * llevan signo (positivo = saldo deudor); {@code neto} es su suma y solo se informa si es mayor que cero.
     */
    private DeclaracionesRtsVistaDTO.SaldoAFavor saldoAFavor(List<DeclaracionRts> cadena) {
        List<Long> ids = new ArrayList<>();
        for (DeclaracionRts d : cadena) {
            if (d.getEstado() == EstadoDeclaracionRts.ANULADA) {
                continue;
            }
            if (d.getAsientoCuota() != null) {
                ids.add(d.getAsientoCuota().getIdAsiento());
            }
            if (d.getAsientoPago() != null) {
                ids.add(d.getAsientoPago().getIdAsiento());
            }
        }
        if (ids.isEmpty()) {
            return null;
        }
        AsientoDeclaracionRtsService.Cuentas c = asientos.cuentas();
        BigDecimal iva = repository.saldoDeudor(ids, c.ivaPorPagar().getIdCuenta());
        BigDecimal renta = repository.saldoDeudor(ids, c.rentaPorPagar().getIdCuenta());
        BigDecimal neto = iva.add(renta);
        if (neto.signum() <= 0) {
            return null;
        }
        return new DeclaracionesRtsVistaDTO.SaldoAFavor(DeclaracionRtsDTO.texto(iva), DeclaracionRtsDTO.texto(renta),
            DeclaracionRtsDTO.texto(neto));
    }

    // ── Acciones ─────────────────────────────────────────────────────────────

    /** Calcular y contabilizar: congela el cálculo del trimestre y genera el asiento de la cuota (CALCULADA). */
    @Transactional
    public DeclaracionRtsDTO calcular(Integer anio, Integer trimestre, Usuario usuario) {
        return calcular(anio, trimestre, false, null, usuario);
    }

    /**
     * Con borradores de compra PENDIENTES en el trimestre exige {@code confirmarBorradores} y un motivo de 10 a 300
     * caracteres, que queda en la declaración (T-073, P-145); sin borradores no se pide nada y esos datos se ignoran.
     */
    @Transactional
    public DeclaracionRtsDTO calcular(Integer anio, Integer trimestre, Boolean confirmarBorradores, String motivoBorradores,
                                      Usuario usuario) {
        if (anio == null || trimestre == null) {
            throw new IllegalArgumentException("Indique el año y el trimestre");
        }
        LocalDate hoy = hoy();
        D105Periodo p = D105Periodo.resolver("trimestral", anio, trimestre, null, hoy);
        if (!hoy.isAfter(p.hasta())) {
            throw new DeclaracionRtsConflictoException("El trimestre " + p.etiqueta() + " aún no termina (termina el " + p.hasta()
                + "); el D-105 se calcula cuando el trimestre ya terminó");
        }
        exigirDiasSimplificado(p);
        if (repository.existsByAnioAndTrimestreAndTipoAndEstadoNot(p.anio(), p.trimestre(), TipoDeclaracionRts.ORIGINAL,
            EstadoDeclaracionRts.ANULADA)) {
            throw new DeclaracionRtsConflictoException("Ya existe una declaración original del trimestre " + p.etiqueta()
                + "; recalcúlela, anúlela o rectifíquela");
        }
        exigirUltimoMesAbierto(p.hasta());
        D105Resultado r = calcularCompleto(p.desde(), p.hasta());
        String motivoBorradoresValido = null;
        if (r.borradoresSinConfirmar() > 0) {
            String m = motivoBorradores == null ? "" : motivoBorradores.trim();
            if (!Boolean.TRUE.equals(confirmarBorradores) || m.length() < MOTIVO_MIN || m.length() > MOTIVO_MAX) {
                throw new BorradoresPendientesException(r.borradoresSinConfirmar());
            }
            motivoBorradoresValido = m;
        }

        DeclaracionRts d = DeclaracionRts.builder().anio(p.anio()).trimestre(p.trimestre()).tipo(TipoDeclaracionRts.ORIGINAL)
            .estado(EstadoDeclaracionRts.CALCULADA).usuarioId(idDe(usuario)).motivoBorradores(motivoBorradoresValido).build();
        congelar(d, r);
        try {
            repository.saveAndFlush(d);
        } catch (DataIntegrityViolationException e) {
            throw new DeclaracionRtsConflictoException("Ya existe una declaración original del trimestre " + p.etiqueta()
                + "; recalcúlela, anúlela o rectifíquela");
        }
        AsientoContable asiento = asientos.asientoCuota(concepto("cuota del trimestre", d), p.hasta(), d.getCuotaIva(), d.getRenta());
        d.setAsientoCuota(asiento);
        repository.saveAndFlush(d);
        auditar(usuario, "D105_CALCULADA", "D-105 " + p.etiqueta() + " calculado y contabilizado", d);
        return DeclaracionRtsDTO.de(d);
    }

    /** Recalcular una declaración CALCULADA: revierte su asiento con el motivo y rehace el cálculo y el asiento. */
    @Transactional
    public DeclaracionRtsDTO recalcular(Long id, String motivo, Usuario usuario) {
        String m = motivoValido(motivo);
        DeclaracionRts d = bloquear(id);
        exigirEstado(d, "recalcular", EstadoDeclaracionRts.CALCULADA);
        D105Periodo p = periodoDe(d);
        exigirModificable(d, p);
        D105Resultado r = calcularCompleto(p.desde(), p.hasta());
        BigDecimal difIva = null;
        BigDecimal difRenta = null;
        if (d.esRectificativa()) {
            DeclaracionRts anterior = anteriorA(d);
            difIva = r.cuotaIva().subtract(anterior.getCuotaIva());
            difRenta = r.renta().subtract(anterior.getRenta());
            exigirDiferencia(difIva, difRenta);
        }
        revertirCuota(d, m);
        d.getCategorias().clear();
        d.getLineas().clear();
        repository.saveAndFlush(d);
        congelar(d, r);
        d.setDiferenciaIva(difIva);
        d.setDiferenciaRenta(difRenta);
        LocalDate fecha = d.esRectificativa() ? hoy() : p.hasta();
        BigDecimal montoIva = d.esRectificativa() ? difIva : d.getCuotaIva();
        BigDecimal montoRenta = d.esRectificativa() ? difRenta : d.getRenta();
        d.setAsientoCuota(asientos.asientoCuota(concepto("cuota recalculada", d), fecha, montoIva, montoRenta));
        tocar(d, usuario);
        repository.saveAndFlush(d);
        auditar(usuario, "D105_RECALCULADA", "D-105 " + p.etiqueta() + " recalculado: " + m, d);
        return DeclaracionRtsDTO.de(d);
    }

    /** Anular una declaración CALCULADA: revierte su asiento y libera el trimestre. */
    @Transactional
    public DeclaracionRtsDTO anular(Long id, String motivo, Usuario usuario) {
        String m = motivoValido(motivo);
        DeclaracionRts d = bloquear(id);
        exigirEstado(d, "anular", EstadoDeclaracionRts.CALCULADA);
        D105Periodo p = periodoDe(d);
        exigirModificable(d, p);
        revertirCuota(d, m);
        d.setEstado(EstadoDeclaracionRts.ANULADA);
        d.setMotivoAnulacion(m);
        tocar(d, usuario);
        repository.saveAndFlush(d);
        auditar(usuario, "D105_ANULADA", "D-105 " + p.etiqueta() + " anulado: " + m, d);
        return DeclaracionRtsDTO.de(d);
    }

    /** Presentar: registra el número de TRIBU-CR y la fecha; el cálculo de hoy debe coincidir con lo congelado. */
    @Transactional
    public DeclaracionRtsDTO presentar(Long id, String numeroTribu, LocalDate fechaPresentacion, Usuario usuario) {
        String numero = numeroTribu == null ? "" : numeroTribu.trim();
        if (numero.isEmpty()) {
            throw new IllegalArgumentException("Indique el número de declaración de TRIBU-CR");
        }
        if (numero.length() > NUMERO_TRIBU_MAX) {
            throw new IllegalArgumentException("El número de declaración no puede exceder " + NUMERO_TRIBU_MAX + " caracteres");
        }
        if (fechaPresentacion == null) {
            throw new IllegalArgumentException("Indique la fecha de presentación");
        }
        DeclaracionRts d = bloquear(id);
        exigirEstado(d, "presentar", EstadoDeclaracionRts.CALCULADA);
        D105Periodo p = periodoDe(d);
        if (fechaPresentacion.isAfter(hoy())) {
            throw new IllegalArgumentException("La fecha de presentación no puede ser futura");
        }
        if (fechaPresentacion.isBefore(p.hasta())) {
            throw new IllegalArgumentException("La fecha de presentación no puede ser anterior al fin del trimestre (" + p.hasta() + ")");
        }
        D105Resultado r = calcularCompleto(p.desde(), p.hasta());
        if (difiere(d, r)) {
            throw new DeclaracionRtsConflictoException(MSG_CAMBIO);
        }
        d.setNumeroTribu(numero);
        d.setFechaPresentacion(fechaPresentacion);
        d.setEstado(EstadoDeclaracionRts.PRESENTADA);
        tocar(d, usuario);
        repository.saveAndFlush(d);
        auditar(usuario, "D105_PRESENTADA", "D-105 " + p.etiqueta() + " presentado (TRIBU-CR " + numero + ")", d);
        return DeclaracionRtsDTO.de(d);
    }

    /** Pagar: registra fecha y cuenta de origen y genera el asiento de pago (la rectificativa paga solo sus diferencias positivas). */
    @Transactional
    public DeclaracionRtsDTO pagar(Long id, LocalDate fechaPago, String cuentaOrigenCodigo, Usuario usuario) {
        if (fechaPago == null) {
            throw new IllegalArgumentException("Indique la fecha de pago");
        }
        DeclaracionRts d = bloquear(id);
        exigirEstado(d, "pagar", EstadoDeclaracionRts.PRESENTADA);
        D105Periodo p = periodoDe(d);
        if (fechaPago.isAfter(hoy())) {
            throw new IllegalArgumentException("La fecha de pago no puede ser futura");
        }
        if (fechaPago.isBefore(d.getFechaPresentacion())) {
            throw new IllegalArgumentException("La fecha de pago no puede ser anterior a la de presentación (" + d.getFechaPresentacion() + ")");
        }
        CuentaContable origen = cuentaOrigen(cuentaOrigenCodigo);
        BigDecimal pagoIva = montoIva(d);
        BigDecimal pagoRenta = montoRenta(d);
        if (pagoIva.add(pagoRenta).signum() <= 0) {
            throw new DeclaracionRtsConflictoException(MSG_SIN_MONTO_POR_PAGAR);
        }
        if (validadorPeriodo.estaCerrado(fechaPago)) {
            throw new PeriodoContableCerradoException(YearMonth.from(fechaPago));
        }
        d.setAsientoPago(asientos.asientoPago(concepto("pago", d), fechaPago, origen, pagoIva, pagoRenta));
        d.setFechaPago(fechaPago);
        d.setCuentaPago(origen);
        d.setEstado(EstadoDeclaracionRts.PAGADA);
        tocar(d, usuario);
        repository.saveAndFlush(d);
        auditar(usuario, "D105_PAGADA", "D-105 " + p.etiqueta() + " pagado el " + fechaPago, d);
        return DeclaracionRtsDTO.de(d);
    }

    /**
     * Rectificar: crea una RECTIFICATIVA con el cálculo de hoy y un asiento solo por la diferencia de cada impuesto frente a la
     * declaración vigente (la más reciente no anulada del trimestre, que debe estar PRESENTADA o PAGADA), fechado hoy.
     */
    @Transactional
    public DeclaracionRtsDTO rectificar(Long id, Usuario usuario) {
        DeclaracionRts base = bloquear(id);
        D105Periodo p = periodoDe(base);
        DeclaracionRts vigente = vigenteDe(repository.findByAnioAndTrimestreOrderByIdAsc(base.getAnio(), base.getTrimestre()));
        if (vigente == null || !vigente.getId().equals(base.getId())) {
            throw new DeclaracionRtsConflictoException("Solo se rectifica la declaración vigente del trimestre (la más reciente no "
                + "anulada)" + (vigente != null ? ": #" + vigente.getId() : ""));
        }
        if (base.getEstado() != EstadoDeclaracionRts.PRESENTADA && base.getEstado() != EstadoDeclaracionRts.PAGADA) {
            throw new DeclaracionRtsConflictoException("Solo se rectifica una declaración PRESENTADA o PAGADA; esta está "
                + base.getEstado() + (base.getEstado() == EstadoDeclaracionRts.CALCULADA ? " (recalcúlela en lugar de rectificarla)" : ""));
        }
        LocalDate hoy = hoy();
        D105Resultado r = calcularCompleto(p.desde(), p.hasta());
        BigDecimal difIva = r.cuotaIva().subtract(base.getCuotaIva());
        BigDecimal difRenta = r.renta().subtract(base.getRenta());
        exigirDiferencia(difIva, difRenta);
        if (validadorPeriodo.estaCerrado(hoy)) {
            throw new PeriodoContableCerradoException(YearMonth.from(hoy));
        }
        DeclaracionRts d = DeclaracionRts.builder().anio(base.getAnio()).trimestre(base.getTrimestre())
            .tipo(TipoDeclaracionRts.RECTIFICATIVA)
            .declaracionOriginal(base.esRectificativa() ? base.getDeclaracionOriginal() : base)
            .estado(EstadoDeclaracionRts.CALCULADA).usuarioId(idDe(usuario)).build();
        congelar(d, r);
        d.setDiferenciaIva(difIva);
        d.setDiferenciaRenta(difRenta);
        repository.saveAndFlush(d);
        d.setAsientoCuota(asientos.asientoCuota(concepto("rectificativa (diferencia)", d), hoy, difIva, difRenta));
        repository.saveAndFlush(d);
        auditar(usuario, "D105_RECTIFICADA", "D-105 " + p.etiqueta() + " rectificado sobre #" + base.getId(), d);
        return DeclaracionRtsDTO.de(d);
    }

    // ── Reglas ───────────────────────────────────────────────────────────────

    /** Monto del IVA de la declaración que se paga: la cuota (original) o la diferencia con signo (rectificativa). */
    static BigDecimal montoIva(DeclaracionRts d) {
        return d.esRectificativa() ? d.getDiferenciaIva() : d.getCuotaIva();
    }

    static BigDecimal montoRenta(DeclaracionRts d) {
        return d.esRectificativa() ? d.getDiferenciaRenta() : d.getRenta();
    }

    private D105Resultado calcularCompleto(LocalDate desde, LocalDate hasta) {
        D105Resultado r = calculo.calcular(desde, hasta);
        if (r.estado() == Estado.INCOMPLETO) {
            throw new DeclaracionRtsConflictoException(MSG_INCOMPLETO);
        }
        return r;
    }

    private void exigirDiasSimplificado(D105Periodo p) {
        if (politica.intervalosSimplificado(p.desde(), p.hasta()).simplificado().isEmpty()) {
            throw new DeclaracionRtsConflictoException(MSG_SIN_DIAS_SIMPLIFICADO);
        }
    }

    private void exigirUltimoMesAbierto(LocalDate hasta) {
        if (validadorPeriodo.estaCerrado(hasta)) {
            throw new DeclaracionRtsConflictoException("El último mes del trimestre (" + YearMonth.from(hasta)
                + ") está cerrado; la declaración ya no se puede calcular ni cambiar");
        }
    }

    /** Recalcular y anular: el mes del asiento de la cuota debe estar abierto (el último del trimestre en la original). */
    private void exigirModificable(DeclaracionRts d, D105Periodo p) {
        if (d.esRectificativa()) {
            if (d.getAsientoCuota() != null && validadorPeriodo.estaCerrado(d.getAsientoCuota().getFecha())) {
                throw new PeriodoContableCerradoException(YearMonth.from(d.getAsientoCuota().getFecha()));
            }
        } else {
            exigirUltimoMesAbierto(p.hasta());
        }
    }

    private static void exigirDiferencia(BigDecimal difIva, BigDecimal difRenta) {
        if (difIva.signum() == 0 && difRenta.signum() == 0) {
            throw new DeclaracionRtsConflictoException(MSG_SIN_DIFERENCIA);
        }
    }

    private static void exigirEstado(DeclaracionRts d, String accion, EstadoDeclaracionRts requerido) {
        if (d.getEstado() != requerido) {
            throw new DeclaracionRtsConflictoException("Solo se puede " + accion + " una declaración " + requerido
                + "; la declaración #" + d.getId() + " está " + d.getEstado());
        }
    }

    private static String motivoValido(String motivo) {
        String m = motivo == null ? "" : motivo.trim();
        if (m.length() < MOTIVO_MIN || m.length() > MOTIVO_MAX) {
            throw new IllegalArgumentException("El motivo es obligatorio y debe tener entre " + MOTIVO_MIN + " y " + MOTIVO_MAX
                + " caracteres");
        }
        return m;
    }

    private void revertirCuota(DeclaracionRts d, String motivo) {
        if (d.getAsientoCuota() != null) {
            asientos.revertir(d.getAsientoCuota(), motivo);
        }
    }

    private CuentaContable cuentaOrigen(String codigo) {
        String c = codigo == null || codigo.isBlank() ? CUENTA_PAGO_POR_DEFECTO : codigo.trim();
        CuentaContable cuenta = cuentas.findByCodigo(c).orElseThrow(() -> new IllegalArgumentException("La cuenta de origen " + c
            + " no existe"));
        if (!Boolean.TRUE.equals(cuenta.getActiva()) || !Boolean.TRUE.equals(cuenta.getAceptaMovimientos())) {
            throw new IllegalArgumentException("La cuenta de origen " + c + " debe estar activa y aceptar movimientos");
        }
        if (cuenta.getTipo() != TipoCuenta.ACTIVO) {
            throw new IllegalArgumentException("La cuenta de origen " + c + " debe ser una cuenta de activo (caja o banco)");
        }
        return cuenta;
    }

    /** Copia el cálculo al registro: totales, categorías (precisión completa) y todas las líneas evaluadas. */
    private void congelar(DeclaracionRts d, D105Resultado r) {
        RedondeoRts redondeo = parametros.vigenteEn(r.hasta()).getRedondeo();
        d.setParametroRtsId(r.tramo().id());
        d.setRedondeo(redondeo);
        d.setTotalComputable(r.totalComputable());
        d.setCuotaIva(r.cuotaIva());
        d.setRenta(r.renta());
        d.setCuotaTotal(r.cuotaTotal());
        d.setFechaCalculo(LocalDateTime.now(clock));
        for (D105Resultado.ResumenCategoria c : r.resumen()) {
            d.getCategorias().add(DeclaracionRtsCategoria.builder().declaracion(d).categoria(c.categoria())
                .lineas((int) c.lineas()).baseCrc(c.baseCrc()).ivaCrc(c.ivaCrc()).montoComputable(c.montoComputable())
                .factor(c.factor()).cuota(c.cuota()).build());
        }
        for (D105Resultado.Linea l : r.lineas()) {
            if (l.lineaId() == null) {
                continue;
            }
            d.getLineas().add(DeclaracionRtsLinea.builder().declaracion(d).cxpId(l.cxpId()).cxpLineaId(l.lineaId())
                .categoria(l.categoria()).montoComputable(l.montoComputableCrc()).incluida(l.incluida())
                .motivo(l.motivo() == null ? null : l.motivo().length() > 200 ? l.motivo().substring(0, 200) : l.motivo()).build());
        }
    }

    /**
     * El cálculo de hoy no coincide con lo congelado: difiere algún total, o el conjunto de líneas incluidas, o el monto
     * computable de alguna. Un cálculo de hoy incompleto siempre difiere.
     */
    static boolean difiere(DeclaracionRts d, D105Resultado hoy) {
        if (hoy.estado() == Estado.INCOMPLETO) {
            return true;
        }
        if (hoy.totalComputable().compareTo(d.getTotalComputable()) != 0 || hoy.cuotaIva().compareTo(d.getCuotaIva()) != 0
            || hoy.renta().compareTo(d.getRenta()) != 0) {
            return true;
        }
        Map<Long, BigDecimal> congeladas = new HashMap<>();
        for (DeclaracionRtsLinea l : d.getLineas()) {
            if (l.isIncluida()) {
                congeladas.put(l.getCxpLineaId(), l.getMontoComputable());
            }
        }
        Map<Long, BigDecimal> actuales = new HashMap<>();
        for (D105Resultado.Linea l : hoy.lineas()) {
            if (l.incluida() && l.lineaId() != null) {
                actuales.put(l.lineaId(), l.montoComputableCrc());
            }
        }
        if (!congeladas.keySet().equals(actuales.keySet())) {
            return true;
        }
        return congeladas.entrySet().stream().anyMatch(e -> e.getValue().compareTo(actuales.get(e.getKey())) != 0);
    }

    /** La última declaración no anulada de la cadena, o null. */
    private static DeclaracionRts vigenteDe(List<DeclaracionRts> cadena) {
        DeclaracionRts vigente = null;
        for (DeclaracionRts d : cadena) {
            if (d.getEstado() != EstadoDeclaracionRts.ANULADA) {
                vigente = d;
            }
        }
        return vigente;
    }

    /** La declaración no anulada inmediatamente anterior a {@code d} en la cadena del trimestre. */
    private DeclaracionRts anteriorA(DeclaracionRts d) {
        DeclaracionRts anterior = null;
        for (DeclaracionRts x : repository.findByAnioAndTrimestreOrderByIdAsc(d.getAnio(), d.getTrimestre())) {
            if (x.getId() < d.getId() && x.getEstado() != EstadoDeclaracionRts.ANULADA) {
                anterior = x;
            }
        }
        if (anterior == null) {
            throw new DeclaracionRtsConflictoException("La rectificativa #" + d.getId() + " no tiene una declaración anterior que rectificar");
        }
        return anterior;
    }

    private DeclaracionRts bloquear(Long id) {
        return repository.findParaActualizar(id)
            .orElseThrow(() -> new NoSuchElementException("La declaración del D-105 no existe"));
    }

    private static D105Periodo periodoDe(DeclaracionRts d) {
        return D105Periodo.resolver("trimestral", d.getAnio(), d.getTrimestre(), null, LocalDate.of(d.getAnio(), 1, 1));
    }

    private void tocar(DeclaracionRts d, Usuario usuario) {
        d.setFechaModificacion(LocalDateTime.now(clock));
        d.setModificadoPor(idDe(usuario));
    }

    private static String concepto(String que, DeclaracionRts d) {
        return "D-105 " + d.getAnio() + "-T" + d.getTrimestre() + ": " + que + (d.getId() != null ? " (declaración #" + d.getId() + ")" : "");
    }

    private LocalDate hoy() {
        return LocalDate.now(clock);
    }

    private static Integer idDe(Usuario usuario) {
        return usuario != null ? usuario.getIdUsuario() : null;
    }

    private void auditar(Usuario usuario, String tipo, String descripcion, DeclaracionRts d) {
        if (usuario != null && usuario.getIdUsuario() != null) {
            actividad.registrarActividad(usuario.getIdUsuario(), tipo, descripcion, ENTIDAD, d.getId().intValue());
        }
        log.info(descripcion);
    }
}
