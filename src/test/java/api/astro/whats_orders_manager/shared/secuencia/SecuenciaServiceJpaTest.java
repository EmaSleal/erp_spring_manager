package api.astro.whats_orders_manager.shared.secuencia;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-066 (ADR-081 §1): secuencia por tipo y año con la fila bloqueada en la transacción del documento (H2 en modo
 * MySQL). La concurrencia real entre transacciones se prueba contra MySQL en {@code NumeracionConcurrenteIT}.
 *
 * Sin transacción de test (NOT_SUPPORTED): cada caso abre, confirma o revierte su transacción como en producción.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-only",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
@Import({SecuenciaServiceJpa.class, NumeracionDocumentos.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("T-066 — secuencias_documento con bloqueo de fila (H2)")
class SecuenciaServiceJpaTest {

    @Autowired private SecuenciaService secuencias;
    @Autowired private NumeracionDocumentos numeracion;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;

    @BeforeEach
    void setUp() {
        tx = new TransactionTemplate(transactionManager);
    }

    @AfterEach
    void limpiar() {
        jdbc.update("DELETE FROM secuencias_documento");
    }

    @Test
    @DisplayName("la primera llamada crea la fila y devuelve 1; las siguientes incrementan, en la misma y en otra transacción")
    void creaLaFilaEIncrementa() {
        List<Integer> mismaTx = tx.execute(s -> List.of(secuencias.siguiente("ASI", 2026), secuencias.siguiente("ASI", 2026)));
        Integer otraTx = tx.execute(s -> secuencias.siguiente("ASI", 2026));

        assertThat(mismaTx).containsExactly(1, 2);
        assertThat(otraTx).isEqualTo(3);
        assertThat(ultimo("ASI", 2026)).isEqualTo(3);
    }

    @Test
    @DisplayName("cada tipo y cada año llevan su propia secuencia")
    void tipoYAnioIndependientes() {
        tx.executeWithoutResult(s -> {
            assertThat(secuencias.siguiente("ASI", 2026)).isEqualTo(1);
            assertThat(secuencias.siguiente("ASI", 2027)).isEqualTo(1);
            assertThat(secuencias.siguiente("CPP", 2026)).isEqualTo(1);
            assertThat(secuencias.siguiente("ASI", 2026)).isEqualTo(2);
        });
    }

    @Test
    @DisplayName("continúa desde el valor sembrado por la migración")
    void continuaDesdeLoSembrado() {
        jdbc.update("INSERT INTO secuencias_documento (tipo, anio, ultimo) VALUES ('CPP', 2026, 41)");

        String numero = tx.execute(s -> numeracion.cuentaPorPagar(LocalDate.of(2026, 11, 29)));

        assertThat(numero).isEqualTo("CPP-2026-00042");
    }

    @Test
    @DisplayName("criterio 10: si la transacción del documento se revierte, la secuencia no avanza")
    void rollbackNoConsumeNumero() {
        tx.executeWithoutResult(s -> secuencias.siguiente("PP", 2026));

        tx.executeWithoutResult(s -> {
            assertThat(secuencias.siguiente("PP", 2026)).isEqualTo(2);
            s.setRollbackOnly();
        });
        // también cuando la fila se creó en la transacción revertida
        tx.executeWithoutResult(s -> {
            secuencias.siguiente("OC", 2026);
            s.setRollbackOnly();
        });

        assertThat(ultimo("PP", 2026)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM secuencias_documento WHERE tipo = 'OC'", Integer.class))
            .isZero();
        Integer siguiente = tx.execute(s -> secuencias.siguiente("PP", 2026));
        assertThat(siguiente).isEqualTo(2);
    }

    @Test
    @DisplayName("criterio 2: fuera de una transacción falla (MANDATORY), nunca abre una propia")
    void exigeTransaccionDelLlamador() {
        assertThatThrownBy(() -> secuencias.siguiente("ASI", 2026))
            .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    @DisplayName("criterio 5: cada documento conserva su formato; el pago de cliente reinicia cada día")
    void formatos() {
        Map<String, String> numeros = tx.execute(s -> Map.of(
            "asiento", numeracion.asiento(LocalDate.of(2026, 12, 31)),
            "cpp", numeracion.cuentaPorPagar(LocalDate.of(2026, 5, 1)),
            "pp", numeracion.pagoProveedor(LocalDate.of(2026, 5, 1)),
            "oc", numeracion.ordenCompra(LocalDate.of(2026, 5, 1)),
            "pag", numeracion.pagoCliente(LocalDate.of(2026, 1, 19))));
        List<String> pagos = tx.execute(s -> List.of(
            numeracion.pagoCliente(LocalDate.of(2026, 1, 19)),
            numeracion.pagoCliente(LocalDate.of(2026, 1, 20))));

        assertThat(numeros).containsEntry("asiento", "ASI-2026-0001")
            .containsEntry("cpp", "CPP-2026-00001")
            .containsEntry("pp", "PP-2026-00001")
            .containsEntry("oc", "OC-2026-00001")
            .containsEntry("pag", "PAG-20260119-0001");
        assertThat(pagos).containsExactly("PAG-20260119-0002", "PAG-20260120-0001");
        assertThat(ultimo("PAG-20260119", 2026)).isEqualTo(2);
    }

    @Test
    @DisplayName("criterio 3: no quedan synchronized ni consultas de máximo + 1 en los cinco generadores")
    void sinSynchronizedNiMaximoMasUno() throws Exception {
        String base = "src/main/java/api/astro/whats_orders_manager/modules/";
        List<String> archivos = List.of(
            base + "contabilidad/service/AsientoContableService.java",
            base + "contabilidad/service/impl/CuentaPorPagarServiceImpl.java",
            base + "proveedores/service/impl/PagoProveedorServiceImpl.java",
            base + "proveedores/service/impl/OrdenCompraServiceImpl.java",
            base + "facturacion/service/NumeroPagoGeneratorService.java",
            base + "contabilidad/repository/AsientoContableRepository.java",
            base + "contabilidad/repository/CuentaPorPagarRepository.java",
            base + "proveedores/repository/PagoProveedorRepository.java",
            base + "proveedores/repository/OrdenCompraRepository.java",
            base + "facturacion/repository/PagoRepository.java");
        for (String archivo : archivos) {
            String codigo = Files.readString(Path.of(archivo));
            assertThat(codigo).as(archivo)
                .doesNotContain("synchronized")
                .doesNotContain("findUltimoConsecutivo")
                .doesNotContain("findUltimoNumeroDelAnio")
                .doesNotContain("findUltimoNumeroPagoPorPatron")
                .doesNotContain("generarNumero()");
        }
    }

    @Test
    @DisplayName("T-077: ultimoActual lee sin avanzar y adelantarA solo avanza, nunca retrocede")
    void ultimoActualYAdelantarA() {
        assertThat(secuencias.ultimoActual("FAC", 0)).isZero();

        Integer adelantado = tx.execute(s -> secuencias.adelantarA("FAC", 0, 40));
        assertThat(adelantado).isEqualTo(40);
        assertThat(secuencias.ultimoActual("FAC", 0)).isEqualTo(40);
        Integer siguiente = tx.execute(s -> secuencias.siguiente("FAC", 0));
        assertThat(siguiente).isEqualTo(41);
        assertThat(secuencias.ultimoActual("FAC", 0)).isEqualTo(41);

        assertThatThrownBy(() -> tx.executeWithoutResult(s -> secuencias.adelantarA("FAC", 0, 40)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("41");
        assertThat(secuencias.ultimoActual("FAC", 0)).isEqualTo(41);
    }

    private int ultimo(String tipo, int anio) {
        return jdbc.queryForObject("SELECT ultimo FROM secuencias_documento WHERE tipo = ? AND anio = ?",
            Integer.class, tipo, anio);
    }
}
