package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.d105.repository.D105LineaRepository;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TratamientoIvaCompra;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea;
import api.astro.whats_orders_manager.modules.proveedores.enums.TipoProveedor;
import api.astro.whats_orders_manager.modules.proveedores.model.Proveedor;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-only",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
// Misma configuración que ParametroRtsServiceJpaTest: comparte su contexto (la caché de contextos de la suite tiene un tope).
@org.springframework.context.annotation.Import({api.astro.whats_orders_manager.modules.d105.service.ParametroRtsService.class,
    ParametroRtsServiceJpaTest.RelojFijo.class})
@org.springframework.test.context.bean.override.mockito.MockitoBean(types = api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService.class)
@DisplayName("T-070 — D105LineaRepository: ANULADA fuera, filtro por fecha del comprobante y orden")
class D105LineaRepositoryJpaTest {

    @Autowired private EntityManager em;
    @Autowired private D105LineaRepository repo;

    private int n = 0;

    private CuentaPorPagar cxp(Proveedor p, CuentaContable cc, LocalDate emision, LocalDate comprobante, EstadoCuentaPorPagar estado, int lineas) {
        n++;
        CuentaPorPagar c = CuentaPorPagar.builder().numero("CP-" + n).proveedor(p).descripcion("d").monto(BigDecimal.TEN)
            .saldoPendiente(BigDecimal.TEN).fechaEmision(emision).fechaComprobante(comprobante).estado(estado).build();
        for (int i = 1; i <= lineas; i++) {
            c.getLineas().add(CuentaPorPagarLinea.builder().cuentaPorPagar(c).numeroLinea(i).descripcion("l" + i).cuentaContable(cc)
                .codigoTarifa("08").base(BigDecimal.TEN).iva(BigDecimal.ONE).tratamiento(TratamientoIvaCompra.PLENO)
                .ivaAcreditable(BigDecimal.ONE).ivaNoAcreditable(BigDecimal.ZERO).build());
        }
        em.persist(c);
        return c;
    }

    @Test
    @DisplayName("excluye ANULADA, filtra por COALESCE(fechaComprobante, fechaEmision) y ordena por CxP y número de línea")
    void consulta() {
        Proveedor p = Proveedor.builder().cedula("3101").nombre("P").tipoProveedor(TipoProveedor.values()[0]).build();
        em.persist(p);
        CuentaContable cc = new CuentaContable();
        cc.setCodigo("5.3.01.001");
        cc.setNombre("Compras");
        cc.setTipo(TipoCuenta.values()[0]);
        cc.setNivel(4);
        em.persist(cc);
        LocalDate dentro = LocalDate.of(2027, 2, 10);
        CuentaPorPagar a = cxp(p, cc, dentro, dentro, EstadoCuentaPorPagar.PENDIENTE, 2);
        cxp(p, cc, dentro, dentro, EstadoCuentaPorPagar.ANULADA, 1);
        cxp(p, cc, dentro, LocalDate.of(2026, 12, 31), EstadoCuentaPorPagar.PENDIENTE, 1); // comprobante fuera, emisión dentro
        CuentaPorPagar sinComprobante = cxp(p, cc, dentro, null, EstadoCuentaPorPagar.PAGADA, 1); // cae por emisión
        cxp(p, cc, LocalDate.of(2027, 4, 1), null, EstadoCuentaPorPagar.PENDIENTE, 1);
        em.flush();
        em.clear();

        List<CuentaPorPagarLinea> r = repo.findParaD105(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31), EstadoCuentaPorPagar.ANULADA);
        assertThat(r).hasSize(3);
        assertThat(r).extracting(l -> l.getCuentaPorPagar().getId()).containsExactly(a.getId(), a.getId(), sinComprobante.getId());
        assertThat(r).extracting(CuentaPorPagarLinea::getNumeroLinea).containsExactly(1, 2, 1);
        assertThat(r.get(0).getCuentaPorPagar().getProveedor().getCedula()).isEqualTo("3101");
        assertThat(r.get(0).getCuentaContable().getCodigo()).isEqualTo("5.3.01.001");
    }
}
