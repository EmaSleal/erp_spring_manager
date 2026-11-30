package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.IvaMes;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.IvaPorTarifa;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.LineaCompra;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.LineaVenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaPorPagarRepository;
import api.astro.whats_orders_manager.modules.facturacion.dto.DesgloseImpuesto;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.enums.TipoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.LineaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.LineaNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.repository.NotaFacturaRepository;
import api.astro.whats_orders_manager.modules.facturacion.service.CalculadoraImpuestoService;
import api.astro.whats_orders_manager.modules.facturacion.service.TotalesFacturaService;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * IVA por tarifa de los meses en régimen general de un rango (T-068, ADR-082 §2): débito fiscal de las ventas por tarifa,
 * notas de crédito en su mes de atribución (ADR-050) y crédito de las compras por tarifa y tratamiento. Todo en la moneda
 * funcional. Las ventas no guardan la tarifa de cada línea: se recalcula con {@link CalculadoraImpuestoService}, la misma
 * que fijó el IVA de la factura, y el reporte lo verifica contra el IVA registrado de cada factura.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IvaPorTarifaService {

    private final PoliticaRegimenReporte regimenReporte;
    private final AsientoContableRepository asientoRepository;
    private final CalculadoraImpuestoService calculadora;
    private final NotaFacturaRepository notaRepository;
    private final CuentaPorPagarRepository cuentaPorPagarRepository;

    /** @return el IVA de cada mes general del rango, o null si ninguno lo es (la hoja no se genera) */
    public IvaPorTarifa calcular(LocalDate desde, LocalDate hasta) {
        List<IvaMes> meses = new ArrayList<>();
        for (YearMonth mes : regimenReporte.mesesGenerales(desde, hasta)) {
            meses.add(calcularMes(mes));
        }
        return meses.isEmpty() ? null : new IvaPorTarifa(meses);
    }

    private IvaMes calcularMes(YearMonth mes) {
        Map<BigDecimal, BigDecimal[]> ventas = new TreeMap<>();
        BigDecimal recalculado = BigDecimal.ZERO;
        BigDecimal registrado = BigDecimal.ZERO;
        for (Factura factura : asientoRepository.findFacturasConVentaVigente(mes.atDay(1), mes.atEndOfMonth())) {
            BigDecimal tc = tipoCambio(factura.getMonedaFE(), factura.getTipoCambio());
            Map<BigDecimal, BigDecimal[]> porTarifa = new TreeMap<>();
            BigDecimal ivaFactura = BigDecimal.ZERO;
            for (LineaFactura linea : factura.getLineas()) {
                BigDecimal importe = linea.getSubtotal() != null ? linea.getSubtotal()
                    : TotalesFacturaService.importeLinea(linea.getCantidad(), linea.getPrecioUnitario());
                DesgloseImpuesto d = calculadora.desglosarLinea(factura, linea.getProducto(), importe);
                acumular(porTarifa, d.tarifa(), d.base(), d.impuesto());
                ivaFactura = ivaFactura.add(d.impuesto());
            }
            porTarifa.forEach((tarifa, m) -> acumular(ventas, tarifa, convertir(m[0], tc), convertir(m[1], tc)));
            recalculado = recalculado.add(convertir(ivaFactura, tc));
            registrado = registrado.add(convertir(factura.getImpuesto(), tc));
        }
        return new IvaMes(mes, lineasVenta(ventas), recalculado, registrado, notasCredito(mes), compras(mes));
    }

    private List<LineaVenta> notasCredito(YearMonth mes) {
        Map<BigDecimal, BigDecimal[]> porTarifa = new TreeMap<>();
        for (NotaFactura nota : notaRepository.findByTipoAndEstadoAndPeriodoFiscalAtribucion(
            TipoNotaFactura.CREDITO, EstadoNotaFactura.APLICADA, mes.toString())) {
            BigDecimal tc = "CRC".equalsIgnoreCase(nota.getMoneda()) || nota.getMoneda() == null
                ? BigDecimal.ONE : positivoOUno(nota.getTipoCambio());
            for (LineaNotaFactura linea : nota.getLineas()) {
                acumular(porTarifa, linea.getTarifaIva(), convertir(linea.getSubtotal(), tc),
                    convertir(linea.getMontoIva(), tc));
            }
        }
        return lineasVenta(porTarifa);
    }

    private List<LineaCompra> compras(YearMonth mes) {
        Map<String, BigDecimal[]> grupos = new TreeMap<>();
        for (CuentaPorPagar cxp : cuentaPorPagarRepository.findParaIvaPorTarifa(
            mes.atDay(1), mes.atEndOfMonth(), EstadoCuentaPorPagar.ANULADA)) {
            BigDecimal tc = tipoCambio(cxp.getMoneda(), cxp.getTipoCambio());
            for (CuentaPorPagarLinea l : cxp.getLineas()) {
                String clave = (l.getCodigoTarifa() != null ? l.getCodigoTarifa() : "") + "|"
                    + (l.getTratamiento() != null ? l.getTratamiento().name() : "");
                BigDecimal[] acum = grupos.computeIfAbsent(clave, k -> ceros(4));
                BigDecimal[] valores = {l.getBase(), l.getIva(), l.getIvaAcreditable(), l.getIvaNoAcreditable()};
                for (int i = 0; i < 4; i++) {
                    acum[i] = acum[i].add(convertir(valores[i], tc));
                }
            }
        }
        List<LineaCompra> res = new ArrayList<>();
        grupos.forEach((clave, v) -> {
            String[] partes = clave.split("\\|", -1);
            res.add(new LineaCompra(partes[0], partes[1], v[0], v[1], v[2], v[3]));
        });
        return res;
    }

    private static void acumular(Map<BigDecimal, BigDecimal[]> mapa, BigDecimal tarifa, BigDecimal base, BigDecimal iva) {
        BigDecimal clave = (tarifa != null ? tarifa : BigDecimal.ZERO).stripTrailingZeros();
        if (clave.signum() == 0) {
            clave = BigDecimal.ZERO;
        }
        BigDecimal[] acum = mapa.computeIfAbsent(clave, k -> ceros(2));
        acum[0] = acum[0].add(base != null ? base : BigDecimal.ZERO);
        acum[1] = acum[1].add(iva != null ? iva : BigDecimal.ZERO);
    }

    private static List<LineaVenta> lineasVenta(Map<BigDecimal, BigDecimal[]> mapa) {
        List<LineaVenta> res = new ArrayList<>();
        mapa.forEach((tarifa, v) -> res.add(new LineaVenta(tarifa, v[0], v[1])));
        res.sort(Comparator.comparing(LineaVenta::tarifa));
        return res;
    }

    private static BigDecimal[] ceros(int n) {
        BigDecimal[] a = new BigDecimal[n];
        java.util.Arrays.fill(a, BigDecimal.ZERO);
        return a;
    }

    private static BigDecimal tipoCambio(MonedaFE moneda, BigDecimal tipoCambio) {
        return moneda == null || moneda == MonedaFE.CRC ? BigDecimal.ONE : positivoOUno(tipoCambio);
    }

    private static BigDecimal positivoOUno(BigDecimal valor) {
        return valor != null && valor.signum() > 0 ? valor : BigDecimal.ONE;
    }

    private static BigDecimal convertir(BigDecimal monto, BigDecimal tc) {
        return (monto != null ? monto : BigDecimal.ZERO).multiply(tc).setScale(2, RoundingMode.HALF_UP);
    }
}
