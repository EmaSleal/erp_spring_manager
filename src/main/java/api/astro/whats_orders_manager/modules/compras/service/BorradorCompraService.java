package api.astro.whats_orders_manager.modules.compras.service;

import api.astro.whats_orders_manager.modules.compras.dto.BorradorCompraDTO;
import api.astro.whats_orders_manager.modules.compras.dto.CompraContadoDTO;
import api.astro.whats_orders_manager.modules.compras.dto.CompraContadoResultadoDTO;
import api.astro.whats_orders_manager.modules.compras.dto.NuevoBorradorCompra;
import api.astro.whats_orders_manager.modules.compras.model.BorradorCompra;
import api.astro.whats_orders_manager.modules.compras.model.BorradorCompraLinea;
import api.astro.whats_orders_manager.modules.compras.model.EstadoBorradorCompra;
import api.astro.whats_orders_manager.modules.compras.repository.BorradorCompraRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaPorPagarRepository;
import api.astro.whats_orders_manager.modules.proveedores.repository.ProveedorRepository;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * Borradores de compra (T-071, ADR-077 §4). Se crean desde una integración (el bot gastos_entradas) sin asiento, CxP, tope ni
 * D-105; se confirman en el ERP con {@link CompraContadoService} —las mismas validaciones del formulario /compras/contado— y la
 * foto pasa a ser el adjunto de la CxP; o se descartan con motivo. Confirmado o descartado, ya no se modifica.
 *
 * <p>Bloqueos al confirmar: el borrador FOR UPDATE primero y luego, dentro de la compra, el proveedor. Ninguna otra operación
 * bloquea un borrador después de un proveedor.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BorradorCompraService {

    public static final int MAX_MOTIVO_DESCARTE = 300;

    private final BorradorCompraRepository borradorRepository;
    private final ProveedorRepository proveedorRepository;
    private final CuentaPorPagarRepository cuentaPorPagarRepository;
    private final CompraContadoService compraContadoService;
    private final AdjuntoComprobanteService adjuntoService;
    private final Clock clock;

    /** Crea el borrador con su foto dentro de la transacción de quien llama; si esa transacción se revierte, la foto se borra. */
    @Transactional(propagation = Propagation.MANDATORY)
    public BorradorCompra crear(NuevoBorradorCompra d, AdjuntoComprobante foto) {
        BorradorCompra b = BorradorCompra.builder()
            .origenExterno(d.origenExterno())
            .origenExternoId(d.origenExternoId())
            .recibidoEn(d.recibidoEn())
            .fechaRecepcion(d.recibidoEn().toLocalDate())
            .identificacion(d.identificacion())
            .nombreProveedor(d.nombreProveedor())
            .proveedor(d.proveedorId() == null ? null : proveedorRepository.getReferenceById(d.proveedorId()))
            .claveComprobante(d.claveComprobante())
            .consecutivo(d.consecutivo())
            .fechaComprobante(d.fechaComprobante())
            .moneda(d.moneda())
            .subtotal(d.subtotal())
            .descuento(d.descuento())
            .iva(d.iva())
            .total(d.total())
            .observacion(d.observacion())
            .datosJson(d.datosJson())
            .creadoEn(LocalDateTime.now(clock))
            .build();
        b.setMotivosSet(d.motivos());
        int n = 1;
        for (NuevoBorradorCompra.Linea l : d.lineas()) {
            b.getLineas().add(BorradorCompraLinea.builder().borrador(b).numeroLinea(n++).descripcion(l.descripcion())
                .tarifaCodigo(l.tarifaCodigo()).base(l.base()).iva(l.iva()).total(l.total()).build());
        }
        BorradorCompra guardado = borradorRepository.saveAndFlush(b);
        if (foto != null) {
            String ruta = adjuntoService.guardarBorrador(guardado.getId(), foto);
            borrarSiNoConfirma(ruta);
            guardado.setAdjuntoRuta(ruta);
            guardado.setAdjuntoNombreOriginal(foto.nombreOriginal());
            guardado.setAdjuntoTipo(foto.tipo());
        }
        log.info("Borrador de compra {} creado desde {} con motivos [{}]", guardado.getId(), d.origenExterno(), guardado.getMotivos());
        return guardado;
    }

    /** Borradores del mes (por fecha del comprobante o, si no hay, de recepción), con estado opcional. */
    @Transactional(readOnly = true)
    public List<BorradorCompraDTO> listar(YearMonth mes, EstadoBorradorCompra estado) {
        return borradorRepository.buscar(mes.atDay(1), mes.atEndOfMonth(), estado).stream()
            .map(b -> BorradorCompraDTO.de(b, false))
            .toList();
    }

    @Transactional(readOnly = true)
    public BorradorCompraDTO detalle(Long id) {
        return BorradorCompraDTO.de(buscar(id), true);
    }

    /** Foto del borrador, si la tiene y está en su lugar. */
    @Transactional(readOnly = true)
    public Optional<AdjuntoComprobanteService.Descarga> foto(Long id) {
        BorradorCompra b = buscar(id);
        return b.getAdjuntoRuta() == null ? Optional.empty() : adjuntoService.cargarBorrador(b.getAdjuntoRuta(), b.getAdjuntoNombreOriginal());
    }

    /**
     * Confirma el borrador: registra la compra de contado con los datos completados en la pantalla (mismas validaciones y
     * errores que /api/compras/contado), con la foto como adjunto de la CxP, y deja el borrador CONFIRMADO enlazado a la CxP.
     *
     * @throws BorradorNoModificableException el borrador no está PENDIENTE (409)
     */
    @Transactional
    public CompraContadoResultadoDTO confirmar(Long id, CompraContadoDTO datos, Usuario usuario) {
        BorradorCompra b = borradorRepository.findByIdForUpdate(id).orElseThrow(() -> new NoSuchElementException("Borrador no encontrado"));
        if (!b.esPendiente()) {
            throw new BorradorNoModificableException();
        }
        AdjuntoComprobante foto = b.getAdjuntoRuta() == null ? null
            : adjuntoService.leerBorrador(b.getAdjuntoRuta(), b.getAdjuntoNombreOriginal()).orElse(null);
        CompraContadoResultadoDTO r = compraContadoService.registrar(datos, foto, usuario);
        b.setEstado(EstadoBorradorCompra.CONFIRMADO);
        b.setCuentaPorPagar(cuentaPorPagarRepository.getReferenceById(r.cuentaPorPagarId()));
        b.setResueltoPorId(usuario == null ? null : usuario.getIdUsuario());
        b.setResueltoEn(LocalDateTime.now(clock));
        log.info("Borrador de compra {} confirmado como {}", id, r.numeroCuentaPorPagar());
        return r;
    }

    /** Descarta el borrador con un motivo obligatorio; no genera nada. */
    @Transactional
    public void descartar(Long id, String motivo, Usuario usuario) {
        String m = motivo == null ? "" : motivo.trim();
        if (m.isEmpty() || m.length() > MAX_MOTIVO_DESCARTE) {
            throw new IllegalArgumentException("El motivo del descarte es obligatorio (máximo " + MAX_MOTIVO_DESCARTE + " caracteres)");
        }
        BorradorCompra b = borradorRepository.findByIdForUpdate(id).orElseThrow(() -> new NoSuchElementException("Borrador no encontrado"));
        if (!b.esPendiente()) {
            throw new BorradorNoModificableException();
        }
        b.setEstado(EstadoBorradorCompra.DESCARTADO);
        b.setMotivoDescarte(m);
        b.setResueltoPorId(usuario == null ? null : usuario.getIdUsuario());
        b.setResueltoEn(LocalDateTime.now(clock));
        log.info("Borrador de compra {} descartado", id);
    }

    private BorradorCompra buscar(Long id) {
        return borradorRepository.findById(id).orElseThrow(() -> new NoSuchElementException("Borrador no encontrado"));
    }

    private void borrarSiNoConfirma(String ruta) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    adjuntoService.eliminar(ruta);
                }
            }
        });
    }
}
