package api.astro.whats_orders_manager.modules.compras.service;

import api.astro.whats_orders_manager.modules.compras.model.EstadoBorradorCompra;
import api.astro.whats_orders_manager.modules.compras.repository.BorradorCompraRepository;
import api.astro.whats_orders_manager.modules.d105.service.BorradoresCompraConsulta;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Conteo real de borradores de compra para el aviso del D-105 (T-071 criterio 14, ADR-077 §4): los PENDIENTES cuya fecha del
 * comprobante —o, si no la tienen, la de recepción— cae en el rango. Reemplaza a BorradoresCompraSinModelo.
 */
@Primary
@Component
@RequiredArgsConstructor
public class BorradoresCompraPendientes implements BorradoresCompraConsulta {

    private final BorradorCompraRepository borradorRepository;

    @Override
    @Transactional(readOnly = true)
    public long contarSinConfirmar(LocalDate desde, LocalDate hasta) {
        return borradorRepository.contarPorEstadoEnRango(EstadoBorradorCompra.PENDIENTE, desde, hasta);
    }
}
