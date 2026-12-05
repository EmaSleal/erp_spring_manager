package api.astro.whats_orders_manager.modules.integraciones.gastos.service;

import api.astro.whats_orders_manager.modules.compras.dto.CompraContadoDTO;
import api.astro.whats_orders_manager.modules.compras.dto.CompraContadoResultadoDTO;
import api.astro.whats_orders_manager.modules.compras.dto.NuevoBorradorCompra;
import api.astro.whats_orders_manager.modules.compras.model.BorradorCompra;
import api.astro.whats_orders_manager.modules.compras.model.MotivoBorradorCompra;
import api.astro.whats_orders_manager.modules.compras.service.AdjuntoComprobante;
import api.astro.whats_orders_manager.modules.compras.service.BorradorCompraService;
import api.astro.whats_orders_manager.modules.compras.service.CompraContadoService;
import api.astro.whats_orders_manager.modules.configuracion.dto.HaciendaConsultaDTO;
import api.astro.whats_orders_manager.modules.configuracion.service.HaciendaApiService;
import api.astro.whats_orders_manager.modules.contabilidad.dto.CuentaPorPagarLineaDTO;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaPorPagarRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.ComprobanteProveedorDuplicadoException;
import api.astro.whats_orders_manager.modules.contabilidad.service.OrdenCompraNoAdmiteFacturaException;
import api.astro.whats_orders_manager.modules.contabilidad.service.ProrrataNoConfiguradaException;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.RevalidadorCompraGastos;
import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.SolicitudCompraGastos;
import api.astro.whats_orders_manager.modules.integraciones.gastos.model.CompraOrigenExterno;
import api.astro.whats_orders_manager.modules.integraciones.gastos.repository.CompraOrigenExternoRepository;
import api.astro.whats_orders_manager.modules.proveedores.dto.ProveedorDTO;
import api.astro.whats_orders_manager.modules.proveedores.enums.MetodoPagoProveedor;
import api.astro.whats_orders_manager.modules.proveedores.enums.TipoProveedor;
import api.astro.whats_orders_manager.modules.proveedores.exception.CedulaProveedorDuplicadaException;
import api.astro.whats_orders_manager.modules.proveedores.model.Proveedor;
import api.astro.whats_orders_manager.modules.proveedores.repository.ProveedorRepository;
import api.astro.whats_orders_manager.modules.proveedores.service.ProveedorService;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenNoDefinidoException;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;

/**
 * Lado ERP del contrato gastos_entradas v1 (§4; T-071 criterios 7-12; ADR-077 §3-4, ADR-085). Recibe una solicitud ya
 * validada contra el esquema y decide:
 * <ol>
 *   <li>Reintento: si el origen ya está registrado, devuelve la respuesta original con 200.</li>
 *   <li>Duplicado: clave, o proveedor + consecutivo, ya en una CxP no anulada (de otro origen) → 409 con su número.</li>
 *   <li>REGISTRADA si no hay ningún motivo: compra de contado por {@link CompraContadoService} (CxP y pago desde Caja General,
 *       cuenta 5.3.01.001 en cada línea, tratamiento según la política y el régimen del proveedor), con la foto adjunta.</li>
 *   <li>BORRADOR en cualquier otro caso: con los motivos del contrato; si la compra la rechaza una regla del ERP (fecha futura,
 *       tratamiento de IVA no fijado, IVA de un proveedor del RTS, régimen sin tramo...), el motivo es REGLA_ERP y el borrador
 *       guarda el mensaje en {@code observacion}, que no viaja en la respuesta. Ningún borrador responde con motivos vacíos.</li>
 * </ol>
 * La fila de idempotencia (índice único compartido) se inserta primero en la misma transacción que crea la CxP o el borrador:
 * una petición concurrente con el mismo origen espera ese bloqueo y, al fallar el índice, responde 200 con lo creado.
 * La consulta a /fe/ae ocurre fuera de toda transacción; si falla, el resultado es BORRADOR con PROVEEDOR_NO_ENCONTRADO.
 */
@Slf4j
@Service
public class CompraGastosService {

    public static final String ORIGEN = "gastos_entradas";
    public static final String CODIGO_CUENTA_COMPRA = "5.3.01.001";
    static final String ESTADO_REGISTRADA = "REGISTRADA";
    static final String ESTADO_BORRADOR = "BORRADOR";
    static final String MSG_SIN_CUENTA = "No existe la cuenta de compras 5.3.01.001";
    private static final int MAX_OBSERVACION = 300;
    private static final int MAX_REINTENTOS_CONCURRENCIA = 8;
    private static final long ESPERA_BASE_MS = 20L;

    /** Respuesta HTTP del endpoint: código y cuerpo JSON. */
    public record Respuesta(int status, Map<String, Object> cuerpo) {
    }

    private final CompraOrigenExternoRepository origenRepository;
    private final CompraContadoService compraContadoService;
    private final BorradorCompraService borradorService;
    private final ProveedorRepository proveedorRepository;
    private final ProveedorService proveedorService;
    private final HaciendaApiService haciendaApiService;
    private final CuentaPorPagarRepository cuentaPorPagarRepository;
    private final CuentaContableRepository cuentaContableRepository;
    private final ValidadorPeriodoAsiento validadorPeriodo;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final TransactionTemplate txRead;

    public CompraGastosService(CompraOrigenExternoRepository origenRepository, CompraContadoService compraContadoService,
                               BorradorCompraService borradorService, ProveedorRepository proveedorRepository,
                               ProveedorService proveedorService, HaciendaApiService haciendaApiService,
                               CuentaPorPagarRepository cuentaPorPagarRepository, CuentaContableRepository cuentaContableRepository,
                               ValidadorPeriodoAsiento validadorPeriodo, ObjectMapper objectMapper, Clock clock,
                               PlatformTransactionManager transactionManager) {
        this.origenRepository = origenRepository;
        this.compraContadoService = compraContadoService;
        this.borradorService = borradorService;
        this.proveedorRepository = proveedorRepository;
        this.proveedorService = proveedorService;
        this.haciendaApiService = haciendaApiService;
        this.cuentaPorPagarRepository = cuentaPorPagarRepository;
        this.cuentaContableRepository = cuentaContableRepository;
        this.validadorPeriodo = validadorPeriodo;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.txRead = new TransactionTemplate(transactionManager);
        this.txRead.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.txRead.setReadOnly(true);
    }

    public Respuesta procesar(SolicitudCompraGastos s, AdjuntoComprobante foto, Usuario tecnico) {
        Optional<Respuesta> previa = reintento(s.origenId());
        if (previa.isPresent()) {
            return previa.get();
        }
        Optional<Respuesta> duplicadaPorClave = duplicadoPorClave(s.clave());
        if (duplicadaPorClave.isPresent()) {
            return reintento(s.origenId()).orElse(duplicadaPorClave.get());
        }

        Set<MotivoBorradorCompra> motivos = EnumSet.noneOf(MotivoBorradorCompra.class);
        motivos.addAll(RevalidadorCompraGastos.motivos(s));
        // si la cédula de la clave contradice la identificación no se crea un proveedor con una cédula dudosa: solo se busca
        boolean cedulaConfiable = s.clave() == null || RevalidadorCompraGastos.cedulaDeClave(s.clave()).equals(s.identificacion());
        Proveedor proveedor = s.identificacion() == null ? null : resolverProveedor(s, cedulaConfiable).orElse(null);
        if (s.identificacion() != null && proveedor == null) {
            motivos.add(MotivoBorradorCompra.PROVEEDOR_NO_ENCONTRADO);
        }
        String numero = numeroComprobante(s);
        if (proveedor != null && numero != null) {
            Optional<Respuesta> existente = duplicadoPorProveedorYNumero(proveedor, numero);
            if (existente.isPresent()) {
                return reintento(s.origenId()).orElse(existente.get());
            }
        }
        if (s.fecha() != null && periodoCerrado(s)) {
            motivos.add(MotivoBorradorCompra.PERIODO_CERRADO);
        }

        String observacion = null;
        if (motivos.isEmpty()) {
            Optional<CuentaContable> cuenta = buscarCuentaCompra();
            if (cuenta.isEmpty()) {
                observacion = MSG_SIN_CUENTA;
            } else {
                try {
                    return registrarConReintentos(s, proveedor, cuenta.get(), numero, foto, tecnico);
                } catch (IllegalArgumentException | RegimenNoDefinidoException | ProrrataNoConfiguradaException
                         | PeriodoContableCerradoException | OrdenCompraNoAdmiteFacturaException | NoSuchElementException e) {
                    log.info("Compra de {} {} no registrada por una regla del ERP; queda como borrador: {}", ORIGEN, s.origenId(),
                        e.getMessage());
                    observacion = truncar(e.getMessage());
                }
            }
        }
        if (observacion != null) {
            motivos.add(MotivoBorradorCompra.REGLA_ERP);
        }
        return crearBorradorConReintentos(s, proveedor, motivos, observacion, foto);
    }

    private Respuesta registrarConReintentos(SolicitudCompraGastos s, Proveedor proveedor, CuentaContable cuenta,
                                             String numero, AdjuntoComprobante foto, Usuario tecnico) {
        for (int intento = 1; intento <= MAX_REINTENTOS_CONCURRENCIA; intento++) {
            if (intento > 1) {
                Optional<Respuesta> previa = reintento(s.origenId());
                if (previa.isPresent()) {
                    return previa.get();
                }
            }
            try {
                return registrar(s, proveedor, cuenta, foto, tecnico);
            } catch (DataIntegrityViolationException | ComprobanteProveedorDuplicadoException e) {
                Optional<Respuesta> resuelta = resolverConflicto(s, proveedor, numero);
                if (resuelta.isPresent()) {
                    return resuelta.get();
                }
                if (intento == MAX_REINTENTOS_CONCURRENCIA) {
                    throw e;
                }
                esperar(intento);
            } catch (TransientDataAccessException e) {
                Optional<Respuesta> previa = reintento(s.origenId());
                if (previa.isPresent()) {
                    return previa.get();
                }
                if (intento == MAX_REINTENTOS_CONCURRENCIA) {
                    throw e;
                }
                log.debug("Contención transitoria al registrar compra de {} {} (intento {}): {}", ORIGEN, s.origenId(),
                    intento, e.getClass().getSimpleName());
                esperar(intento);
            }
        }
        throw new IllegalStateException("No se pudo registrar la compra tras reintentos de concurrencia");
    }

    private Respuesta crearBorradorConReintentos(SolicitudCompraGastos s, Proveedor proveedor,
                                                 Set<MotivoBorradorCompra> motivos, String observacion,
                                                 AdjuntoComprobante foto) {
        for (int intento = 1; intento <= MAX_REINTENTOS_CONCURRENCIA; intento++) {
            if (intento > 1) {
                Optional<Respuesta> previa = reintento(s.origenId());
                if (previa.isPresent()) {
                    return previa.get();
                }
            }
            try {
                return crearBorrador(s, proveedor, motivos, observacion, foto);
            } catch (DataIntegrityViolationException | TransientDataAccessException e) {
                Optional<Respuesta> previa = reintento(s.origenId());
                if (previa.isPresent()) {
                    return previa.get();
                }
                if (intento == MAX_REINTENTOS_CONCURRENCIA) {
                    throw e;
                }
                log.debug("Contención transitoria al crear borrador de {} {} (intento {}): {}", ORIGEN, s.origenId(),
                    intento, e.getClass().getSimpleName());
                esperar(intento);
            }
        }
        throw new IllegalStateException("No se pudo crear el borrador tras reintentos de concurrencia");
    }

    private Respuesta registrar(SolicitudCompraGastos s, Proveedor proveedor, CuentaContable cuenta, AdjuntoComprobante foto,
                                Usuario tecnico) {
        CompraContadoDTO dto = CompraContadoDTO.builder()
            .proveedorId(proveedor.getId())
            .numeroComprobanteProveedor(numeroComprobante(s))
            .claveComprobante(s.clave())
            .fechaComprobante(s.fecha())
            .descripcion(truncar("Compra " + ORIGEN + ": " + s.nombreProveedor()))
            .moneda(MonedaFE.CRC)
            .lineas(s.lineas().stream().map(l -> new CuentaPorPagarLineaDTO(l.descripcion(), cuenta.getIdCuenta(),
                l.tarifaCodigo(), l.base(), l.iva(), null, null)).toList())
            .metodoPago(MetodoPagoProveedor.EFECTIVO)
            .notas(truncar("Enviada por " + ORIGEN + " (origen " + s.origenId() + ")"))
            .build();
        return tx.execute(status -> {
            CompraOrigenExterno registro = origenRepository.saveAndFlush(nuevoRegistro(s.origenId(), ESTADO_REGISTRADA));
            CompraContadoResultadoDTO r = compraContadoService.registrar(dto, foto, tecnico);
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("estado", ESTADO_REGISTRADA);
            cuerpo.put("cuenta_por_pagar", r.numeroCuentaPorPagar());
            cuerpo.put("id", r.cuentaPorPagarId());
            cuerpo.put("motivos", List.of());
            registro.setCuentaPorPagarId(r.cuentaPorPagarId());
            registro.setRespuesta(json(cuerpo));
            log.info("Compra de {} {} registrada como {}", ORIGEN, s.origenId(), r.numeroCuentaPorPagar());
            return new Respuesta(201, cuerpo);
        });
    }

    private Respuesta crearBorrador(SolicitudCompraGastos s, Proveedor proveedor, Set<MotivoBorradorCompra> motivos,
                                    String observacion, AdjuntoComprobante foto) {
        LocalDateTime recibido = s.recibidoEn().atZoneSameInstant(clock.getZone()).toLocalDateTime();
        NuevoBorradorCompra datos = new NuevoBorradorCompra(ORIGEN, s.origenId(), recibido, s.identificacion(), s.nombreProveedor(),
            proveedor == null ? null : proveedor.getId(), s.clave(), s.consecutivo(), s.fecha(), s.moneda(), s.subtotal(),
            s.descuento(), s.iva(), s.total(),
            s.lineas().stream().map(l -> new NuevoBorradorCompra.Linea(l.descripcion(), l.tarifaCodigo(), l.base(), l.iva(), l.total()))
                .toList(),
            motivos, observacion, s.datosJson());
        return tx.execute(status -> {
            CompraOrigenExterno registro = origenRepository.saveAndFlush(nuevoRegistro(s.origenId(), ESTADO_BORRADOR));
            BorradorCompra b = borradorService.crear(datos, foto);
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("estado", ESTADO_BORRADOR);
            cuerpo.put("id", b.getId());
            cuerpo.put("motivos", motivos.stream().sorted().map(Enum::name).toList());
            registro.setBorradorCompraId(b.getId());
            registro.setRespuesta(json(cuerpo));
            return new Respuesta(201, cuerpo);
        });
    }

    /** Proveedor por cédula; si no existe y se permite, se consulta /fe/ae y se crea. Vacío si no existe ni se pudo crear. */
    private Optional<Proveedor> resolverProveedor(SolicitudCompraGastos s, boolean puedeCrear) {
        String cedula = s.identificacion();
        Optional<Proveedor> existente = buscarProveedor(cedula);
        if (existente.isPresent() || !puedeCrear) {
            return existente;
        }
        HaciendaConsultaDTO consulta;
        try {
            consulta = haciendaApiService.consultarContribuyente(cedula);
        } catch (RuntimeException e) {
            log.warn("/fe/ae no respondió al buscar el proveedor de una compra de {}: {}", ORIGEN, e.getClass().getSimpleName());
            return Optional.empty();
        }
        if (consulta == null || !Boolean.TRUE.equals(consulta.getExitosa())) {
            return Optional.empty();
        }
        String nombre = consulta.getNombre() != null && !consulta.getNombre().isBlank() ? consulta.getNombre().trim() : s.nombreProveedor();
        ProveedorDTO dto = new ProveedorDTO();
        dto.setCedula(cedula);
        dto.setNombre(nombre.length() > 200 ? nombre.substring(0, 200) : nombre);
        dto.setTipoProveedor(TipoProveedor.NACIONAL);
        dto.setMoneda(MonedaFE.CRC);
        return crearOEncontrarProveedor(dto);
    }

    private Optional<Proveedor> crearOEncontrarProveedor(ProveedorDTO dto) {
        String cedula = dto.getCedula();
        for (int intento = 1; intento <= MAX_REINTENTOS_CONCURRENCIA; intento++) {
            if (intento > 1) {
                Optional<Proveedor> existente = buscarProveedor(cedula);
                if (existente.isPresent()) {
                    return existente;
                }
            }
            try {
                return Optional.of(proveedorService.crear(dto));
            } catch (CedulaProveedorDuplicadaException | DataIntegrityViolationException e) {
                Optional<Proveedor> existente = buscarProveedor(cedula);
                if (existente.isPresent()) {
                    return existente;
                }
                if (intento == MAX_REINTENTOS_CONCURRENCIA) {
                    log.warn("No se pudo crear ni releer el proveedor de una compra de {}: {}", ORIGEN, e.getClass().getSimpleName());
                    return Optional.empty();
                }
                esperar(intento);
            } catch (TransientDataAccessException e) {
                Optional<Proveedor> existente = buscarProveedor(cedula);
                if (existente.isPresent()) {
                    return existente;
                }
                if (intento == MAX_REINTENTOS_CONCURRENCIA) {
                    throw e;
                }
                esperar(intento);
            } catch (RuntimeException e) {
                log.warn("No se pudo crear el proveedor de una compra de {}: {}", ORIGEN, e.getClass().getSimpleName());
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    /** Consecutivo enviado o, si solo vino la clave, el que contiene la clave (posiciones 22–41). */
    static String numeroComprobante(SolicitudCompraGastos s) {
        if (s.consecutivo() != null) {
            return s.consecutivo();
        }
        return s.clave() == null ? null : RevalidadorCompraGastos.consecutivoDeClave(s.clave());
    }

    private Optional<Respuesta> reintento(String origenId) {
        return txRead.execute(status -> origenRepository.findByOrigenExternoAndOrigenExternoId(ORIGEN, origenId)
            .map(r -> new Respuesta(200, leerJson(r.getRespuesta()))));
    }

    private Optional<Proveedor> buscarProveedor(String cedula) {
        return txRead.execute(status -> proveedorRepository.findByCedula(cedula));
    }

    private Optional<CuentaContable> buscarCuentaCompra() {
        return txRead.execute(status -> cuentaContableRepository.findByCodigo(CODIGO_CUENTA_COMPRA));
    }

    private boolean periodoCerrado(SolicitudCompraGastos s) {
        return Boolean.TRUE.equals(txRead.execute(status -> validadorPeriodo.estaCerrado(s.fecha())));
    }

    private Optional<Respuesta> duplicadoPorClave(String clave) {
        if (clave == null) {
            return Optional.empty();
        }
        return txRead.execute(status -> cuentaPorPagarRepository
            .findFirstByClaveComprobanteAndEstadoNot(clave, EstadoCuentaPorPagar.ANULADA)
            .map(c -> conflicto(c.getNumero())));
    }

    private Optional<Respuesta> duplicadoPorProveedorYNumero(Proveedor proveedor, String numero) {
        return txRead.execute(status -> cuentaPorPagarRepository
            .findFirstByProveedorAndComprobanteNormalizado(proveedor, numero)
            .map(c -> conflicto(c.getNumero())));
    }

    private Optional<Respuesta> duplicado(SolicitudCompraGastos s, Proveedor proveedor, String numero) {
        return duplicadoPorClave(s.clave()).or(() -> proveedor == null || numero == null ? Optional.empty()
            : duplicadoPorProveedorYNumero(proveedor, numero));
    }

    private Optional<Respuesta> resolverConflicto(SolicitudCompraGastos s, Proveedor proveedor, String numero) {
        Optional<Respuesta> previa = reintento(s.origenId());
        if (previa.isPresent()) {
            return previa;
        }
        Optional<Respuesta> dup = duplicado(s, proveedor, numero);
        if (dup.isPresent()) {
            return reintento(s.origenId()).or(() -> dup);
        }
        return Optional.empty();
    }

    private static void esperar(int intento) {
        try {
            Thread.sleep(ESPERA_BASE_MS * intento);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    private static Respuesta conflicto(String numeroCxp) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("cuenta_por_pagar", numeroCxp);
        return new Respuesta(409, cuerpo);
    }

    private CompraOrigenExterno nuevoRegistro(String origenId, String estado) {
        return CompraOrigenExterno.builder()
            .origenExterno(ORIGEN)
            .origenExternoId(origenId)
            .estado(estado)
            .respuesta("{}")
            .creadoEn(LocalDateTime.now(clock))
            .build();
    }

    private String json(Map<String, Object> cuerpo) {
        try {
            return objectMapper.writeValueAsString(cuerpo);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo serializar la respuesta", e);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> leerJson(String json) {
        try {
            return objectMapper.readValue(json, LinkedHashMap.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Respuesta guardada ilegible", e);
        }
    }

    private static String truncar(String texto) {
        if (texto == null) {
            return null;
        }
        return texto.length() > MAX_OBSERVACION ? texto.substring(0, MAX_OBSERVACION) : texto;
    }
}
