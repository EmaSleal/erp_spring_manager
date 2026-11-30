package api.astro.whats_orders_manager.modules.d105.service;

import java.time.LocalDate;

/** Cantidad de borradores de compra sin confirmar en un rango (ADR-077 §4: no cuentan para el D-105, solo se avisan). */
public interface BorradoresCompraConsulta {

    long contarSinConfirmar(LocalDate desde, LocalDate hasta);
}
