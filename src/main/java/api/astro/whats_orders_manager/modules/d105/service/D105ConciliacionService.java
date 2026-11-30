package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.repository.D105MayorRepository;
import api.astro.whats_orders_manager.modules.d105.service.D105Conciliacion.AsientoExplicativo;
import api.astro.whats_orders_manager.modules.d105.service.D105Conciliacion.FilaCategoria;
import api.astro.whats_orders_manager.modules.d105.service.D105Conciliacion.FilaCuenta;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Linea;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Concilia un {@link D105Resultado} contra su propio resumen y contra el mayor (T-070, criterio 14). Solo lee. */
@Service
@RequiredArgsConstructor
public class D105ConciliacionService {

    private final D105MayorRepository mayor;

    @Transactional(readOnly = true)
    public D105Conciliacion conciliar(D105Resultado r) {
        Map<CategoriaD105, BigDecimal> porCategoria = new EnumMap<>(CategoriaD105.class);
        Map<String, BigDecimal> porCuenta = new TreeMap<>();
        Map<String, String> nombres = new TreeMap<>();
        for (Linea l : r.lineas()) {
            if (!l.incluida() || l.categoria() == null || l.montoComputableCrc() == null) {
                continue;
            }
            porCategoria.merge(l.categoria(), l.montoComputableCrc(), BigDecimal::add);
            porCuenta.merge(l.cuentaCodigo(), l.montoComputableCrc(), BigDecimal::add);
            nombres.putIfAbsent(l.cuentaCodigo(), l.cuentaNombre());
        }

        boolean cuadra = true;
        List<FilaCategoria> categorias = new ArrayList<>();
        for (D105Resultado.ResumenCategoria rc : r.resumen()) {
            BigDecimal detalle = porCategoria.getOrDefault(rc.categoria(), BigDecimal.ZERO);
            BigDecimal diferencia = detalle.subtract(rc.montoComputable());
            cuadra &= diferencia.signum() == 0;
            categorias.add(new FilaCategoria(rc.categoria(), rc.montoComputable(), detalle, diferencia));
        }

        Map<String, BigDecimal> debitos = new TreeMap<>();
        List<AsientoExplicativo> asientos = new ArrayList<>();
        if (!porCuenta.isEmpty()) {
            // Solo los días SIMPLIFICADO: el detalle excluye los demás, así que el mayor también.
            for (PoliticaRegimenReporte.Tramo t : r.intervalosSimplificado()) {
                for (Object[] fila : mayor.debitosPorCuenta(porCuenta.keySet(), t.desde(), t.hasta(), EstadoAsiento.CONTABILIZADO)) {
                    debitos.merge((String) fila[0], fila[1] == null ? BigDecimal.ZERO : (BigDecimal) fila[1], BigDecimal::add);
                }
                for (DetalleAsiento d : mayor.debitosNoAutomaticosDeCompra(porCuenta.keySet(), t.desde(), t.hasta(),
                    EstadoAsiento.CONTABILIZADO, TipoAsiento.AUTOMATICO_COMPRA)) {
                    asientos.add(new AsientoExplicativo(d.getAsiento().getNumero(), d.getAsiento().getFecha(),
                        d.getAsiento().getTipo() == null ? null : d.getAsiento().getTipo().name(), d.getAsiento().getConcepto(),
                        d.getCuenta().getCodigo(), d.getDebe()));
                }
            }
        }

        List<FilaCuenta> cuentas = new ArrayList<>();
        BigDecimal totalDetalle = BigDecimal.ZERO;
        BigDecimal totalMayor = BigDecimal.ZERO;
        for (Map.Entry<String, BigDecimal> e : porCuenta.entrySet()) {
            BigDecimal deb = debitos.getOrDefault(e.getKey(), BigDecimal.ZERO);
            cuentas.add(new FilaCuenta(e.getKey(), nombres.get(e.getKey()), e.getValue(), deb, deb.subtract(e.getValue())));
            totalDetalle = totalDetalle.add(e.getValue());
            totalMayor = totalMayor.add(deb);
        }
        return new D105Conciliacion(cuadra, categorias, cuentas, totalDetalle, totalMayor, totalMayor.subtract(totalDetalle),
            asientos);
    }
}
