package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.d105.repository.D105MayorRepository;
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
@DisplayName("T-070 — D105MayorRepository: débitos contabilizados por cuenta y asientos que no son de compra")
class D105MayorRepositoryJpaTest {

    @Autowired private EntityManager em;
    @Autowired private D105MayorRepository repo;

    private int n = 0;

    private CuentaContable cuenta(String codigo) {
        CuentaContable cc = new CuentaContable();
        cc.setCodigo(codigo);
        cc.setNombre("Cuenta " + codigo);
        cc.setTipo(TipoCuenta.values()[0]);
        cc.setNivel(4);
        em.persist(cc);
        return cc;
    }

    private void asiento(TipoAsiento tipo, EstadoAsiento estado, LocalDate fecha, CuentaContable cuenta, String debe, String haber) {
        n++;
        AsientoContable a = new AsientoContable();
        a.setNumero("AS-" + n);
        a.setFecha(fecha);
        a.setConcepto("c" + n);
        a.setTipo(tipo);
        a.setEstado(estado);
        em.persist(a);
        DetalleAsiento d = new DetalleAsiento();
        d.setAsiento(a);
        d.setCuenta(cuenta);
        d.setDebe(new BigDecimal(debe));
        d.setHaber(new BigDecimal(haber));
        em.persist(d);
    }

    @Test
    @DisplayName("suma solo débitos de asientos CONTABILIZADOS en el rango y lista los que no son AUTOMATICO_COMPRA")
    void consultas() {
        CuentaContable c1 = cuenta("5.3.01.001");
        CuentaContable otra = cuenta("5.1.01.001");
        LocalDate dentro = LocalDate.of(2027, 2, 10);
        asiento(TipoAsiento.AUTOMATICO_COMPRA, EstadoAsiento.CONTABILIZADO, dentro, c1, "100.00", "0.00");
        asiento(TipoAsiento.MANUAL, EstadoAsiento.CONTABILIZADO, dentro, c1, "30.00", "0.00");
        asiento(TipoAsiento.MANUAL, EstadoAsiento.CONTABILIZADO, dentro, c1, "0.00", "5.00");        // haber: no es débito
        asiento(TipoAsiento.MANUAL, EstadoAsiento.BORRADOR, dentro, c1, "999.00", "0.00");           // no contabilizado
        asiento(TipoAsiento.MANUAL, EstadoAsiento.CONTABILIZADO, LocalDate.of(2027, 4, 1), c1, "777.00", "0.00"); // fuera del rango
        asiento(TipoAsiento.MANUAL, EstadoAsiento.CONTABILIZADO, dentro, otra, "55.00", "0.00");      // otra cuenta
        em.flush();
        em.clear();

        List<Object[]> deb = repo.debitosPorCuenta(List.of("5.3.01.001"), LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31),
            EstadoAsiento.CONTABILIZADO);
        assertThat(deb).hasSize(1);
        assertThat(deb.get(0)[0]).isEqualTo("5.3.01.001");
        assertThat((BigDecimal) deb.get(0)[1]).isEqualByComparingTo("130.00");

        List<DetalleAsiento> manuales = repo.debitosNoAutomaticosDeCompra(List.of("5.3.01.001"), LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 3, 31), EstadoAsiento.CONTABILIZADO, TipoAsiento.AUTOMATICO_COMPRA);
        assertThat(manuales).hasSize(1);
        assertThat(manuales.get(0).getDebe()).isEqualByComparingTo("30.00");
        assertThat(manuales.get(0).getAsiento().getTipo()).isEqualTo(TipoAsiento.MANUAL);
        assertThat(manuales.get(0).getCuenta().getCodigo()).isEqualTo("5.3.01.001");
    }
}
