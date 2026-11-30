package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.cliente.model.Cliente;
import api.astro.whats_orders_manager.modules.configuracion.model.ConfiguracionEmpresa;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.EstadoComprobante;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.TipoComprobanteElectronico;
import api.astro.whats_orders_manager.modules.facturacion.electronica.model.ComprobanteElectronico;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.enums.TipoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-068 (ADR-050, ADR-082 §2): la población de «Ventas» del IVA por tarifa es la de las ventas del mes en bruto. La
 * reversión espejo de una nota de crédito histórica no saca la venta (la nota se resta en su mes de atribución); la de una
 * anulación sí.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-only",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        // misma configuración que PanelFacturacionContadoresJpaTest: comparte su contexto y no deja el auditor de JPA
        // enlazado a un contexto que otras pruebas (BootstrapAdminInitializerJpaTest) no usan
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@DisplayName("T-068 — facturas de ventas del mes para el IVA: reversión por nota vs anulación (H2)")
class IvaVentasVigentesJpaTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 11, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 11, 30);

    @Autowired private TestEntityManager em;
    @Autowired private AsientoContableRepository asientos;

    private int n;

    @Test
    @DisplayName("la factura con venta revertida por una nota cuenta en Ventas; la anulada (reversión sin nota) no")
    void ventasDelMes() {
        CuentaContable caja = cuenta("1.1.01", TipoCuenta.ACTIVO);
        CuentaContable ventas = cuenta("4.1.01", TipoCuenta.INGRESO);
        Cliente cliente = new Cliente();
        em.persist(cliente);

        Factura vigente = factura(cliente);
        venta(vigente, caja, ventas);
        Factura conNota = factura(cliente);
        AsientoContable ventaConNota = venta(conNota, caja, ventas);
        NotaFactura nota = nota(conNota);
        reversion(ventaConNota, nota);
        Factura anulada = factura(cliente);
        reversion(venta(anulada, caja, ventas), null);
        em.flush();
        em.clear();

        assertThat(asientos.findFacturasConVentaVigente(DESDE, HASTA)).extracting(Factura::getNumeroFactura)
            .containsExactlyInAnyOrder(vigente.getNumeroFactura(), conNota.getNumeroFactura());
    }

    private Factura factura(Cliente cliente) {
        Factura f = new Factura();
        f.setCliente(cliente);
        f.setNumeroFactura("F-" + (++n));
        em.persist(f);
        return f;
    }

    private NotaFactura nota(Factura f) {
        ConfiguracionEmpresa empresa = em.persist(ConfiguracionEmpresa.builder().razonSocial("Empresa").build());
        ComprobanteElectronico ref = em.persist(ComprobanteElectronico.builder().factura(f).empresa(empresa)
            .tipoComprobante(TipoComprobanteElectronico.FACTURA_ELECTRONICA).claveNumerica("clave-" + (++n))
            .consecutivo("c" + n).fechaEmision(LocalDateTime.now()).estado(EstadoComprobante.ACEPTADO).vigente(true)
            .consultasErrorHacienda(0).build());
        NotaFactura nota = NotaFactura.builder().factura(f).comprobanteReferencia(ref).tipo(TipoNotaFactura.CREDITO).codigoReferencia("01").razon("devolución")
            .estado(EstadoNotaFactura.APLICADA).fechaEmision(LocalDateTime.now()).claveReferencia("clave")
            .fechaContable(DESDE).periodoFiscalAtribucion("2026-11").fechaEmisionReferencia(LocalDateTime.now())
            .moneda("CRC").tipoCambio(BigDecimal.ONE).subtotal(BigDecimal.ONE).descuento(BigDecimal.ZERO)
            .impuesto(BigDecimal.ZERO).total(BigDecimal.ONE).usuarioCreador("t068").createDate(LocalDateTime.now()).build();
        em.persist(nota);
        return nota;
    }

    private AsientoContable venta(Factura f, CuentaContable debe, CuentaContable haber) {
        AsientoContable a = asiento("ASI-V" + (++n), TipoAsiento.AUTOMATICO_VENTA, LocalDate.of(2026, 11, 10), debe, haber);
        a.setFactura(f);
        return em.persist(a);
    }

    private void reversion(AsientoContable original, NotaFactura nota) {
        AsientoContable r = asiento("ASI-R" + (++n), TipoAsiento.AUTOMATICO_VENTA, LocalDate.of(2026, 11, 20),
            original.getDetalles().get(1).getCuenta(), original.getDetalles().get(0).getCuenta());
        r.setFactura(original.getFactura());
        r.setAsientoRevertido(original);
        r.setNotaFactura(nota);
        em.persist(r);
    }

    private AsientoContable asiento(String numero, TipoAsiento tipo, LocalDate fecha, CuentaContable debe, CuentaContable haber) {
        AsientoContable a = new AsientoContable();
        a.setNumero(numero);
        a.setFecha(fecha);
        a.setConcepto("Asiento " + numero);
        a.setTipo(tipo);
        a.setEstado(EstadoAsiento.CONTABILIZADO);
        a.agregarDetalle(linea(debe, "100.00", "0.00"));
        a.agregarDetalle(linea(haber, "0.00", "100.00"));
        return a;
    }

    private static DetalleAsiento linea(CuentaContable c, String debe, String haber) {
        DetalleAsiento d = new DetalleAsiento();
        d.setCuenta(c);
        d.setDebe(new BigDecimal(debe));
        d.setHaber(new BigDecimal(haber));
        return d;
    }

    private CuentaContable cuenta(String codigo, TipoCuenta tipo) {
        CuentaContable c = new CuentaContable();
        c.setCodigo(codigo);
        c.setNombre("Cuenta " + codigo);
        c.setTipo(tipo);
        c.setNivel(4);
        c.setActiva(true);
        c.setAceptaMovimientos(true);
        return em.persist(c);
    }
}
