package api.astro.whats_orders_manager.modules.d105.service;

import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Implementación por defecto: el modelo de borradores de compra de ADR-077 §4 todavía no existe, así que siempre hay 0.
 * Cuando exista, otra implementación de {@link BorradoresCompraConsulta} la reemplaza (marcarla {@code @Primary}).
 */
@Component
public class BorradoresCompraSinModelo implements BorradoresCompraConsulta {

    @Override
    public long contarSinConfirmar(LocalDate desde, LocalDate hasta) {
        return 0;
    }
}
