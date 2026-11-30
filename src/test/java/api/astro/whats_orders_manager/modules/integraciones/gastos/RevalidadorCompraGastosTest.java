package api.astro.whats_orders_manager.modules.integraciones.gastos;

import api.astro.whats_orders_manager.modules.compras.model.MotivoBorradorCompra;
import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.RevalidadorCompraGastos;
import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.SolicitudCompraGastos;
import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.ValidadorContratoGastos;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static api.astro.whats_orders_manager.modules.compras.model.MotivoBorradorCompra.*;
import static org.assertj.core.api.Assertions.assertThat;

/** T-071 criterio 7: revalidación del ERP (contrato §4.2-4.3), sin usar las marcas de «lectura». */
@DisplayName("T-071 — revalidación: cédula y fecha de la clave, sumas ±0,05, motivos")
class RevalidadorCompraGastosTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final ValidadorContratoGastos validador = new ValidadorContratoGastos(mapper);

    private ObjectNode ejemplo(String nombre) throws Exception {
        return (ObjectNode) mapper.readTree(Files.readString(Path.of("docs/diseno/contrato-gastos-entradas", nombre)));
    }

    private SolicitudCompraGastos leer(ObjectNode n) {
        var r = validador.validar(n.toString());
        assertThat(r.errores()).isEmpty();
        return r.solicitud();
    }

    @Test
    @DisplayName("los ejemplos del contrato dan los motivos de su respuesta esperada")
    void ejemplos() throws Exception {
        assertThat(RevalidadorCompraGastos.motivos(leer(ejemplo("registrada.json")))).isEmpty();
        assertThat(RevalidadorCompraGastos.motivos(leer(ejemplo("borrador-sin-identificacion.json")))).containsExactly(SIN_IDENTIFICACION);
        assertThat(RevalidadorCompraGastos.motivos(leer(ejemplo("borrador-linea-sin-tarifa.json")))).containsExactly(LINEA_SIN_TARIFA);
        assertThat(RevalidadorCompraGastos.motivos(leer(ejemplo("clave-no-coincide.json")))).containsExactly(CLAVE_NO_COINCIDE);
    }

    @Test
    @DisplayName("la cédula de la clave (posiciones 10–21 sin ceros) debe ser la identificación")
    void cedulaDeLaClave() throws Exception {
        ObjectNode n = ejemplo("registrada.json");
        ((ObjectNode) n.get("proveedor")).put("identificacion", "3109999999");
        assertThat(RevalidadorCompraGastos.motivos(leer(n))).containsExactly(CLAVE_NO_COINCIDE);
        assertThat(RevalidadorCompraGastos.cedulaDeClave("50620112600310123456700100001010000000101100000001")).isEqualTo("3101234567");
        assertThat(RevalidadorCompraGastos.consecutivoDeClave("50620112600310123456700100001010000000101100000001"))
            .isEqualTo("00100001010000000101");
    }

    @Test
    @DisplayName("las marcas de lectura no cuentan: lectura dice que todo cuadra y la suma no cuadra")
    void lecturaNoCuenta() throws Exception {
        ObjectNode n = ejemplo("registrada.json");
        ((ObjectNode) n.get("totales")).put("total", "75794.30");
        assertThat(RevalidadorCompraGastos.motivos(leer(n))).contains(SUMA_NO_CUADRA);
    }

    @Test
    @DisplayName("tolerancia ±0,05 inclusive en el total y en Σ líneas")
    void tolerancia() throws Exception {
        ObjectNode n = ejemplo("registrada.json");
        ((ObjectNode) n.get("totales")).put("total", "75794.23");
        ((ObjectNode) n.get("lineas").get(0)).put("total", "56500.05");
        assertThat(RevalidadorCompraGastos.motivos(leer(n))).doesNotContain(SUMA_NO_CUADRA);
        ((ObjectNode) n.get("totales")).put("total", "75794.24");
        assertThat(RevalidadorCompraGastos.motivos(leer(n))).contains(SUMA_NO_CUADRA);
    }

    @Test
    @DisplayName("Σ base se compara con subtotal − descuento")
    void descuento() throws Exception {
        ObjectNode n = ejemplo("registrada.json");
        ObjectNode t = (ObjectNode) n.get("totales");
        t.put("subtotal", "70103.15").put("descuento", "1000.00");
        assertThat(RevalidadorCompraGastos.motivos(leer(n))).isEmpty();
    }

    @Test
    @DisplayName("sin fecha, sin clave ni consecutivo y sin líneas: SIN_FECHA, SIN_COMPROBANTE, SIN_LINEAS (en el orden del contrato)")
    void faltantes() throws Exception {
        ObjectNode n = ejemplo("borrador-sin-identificacion.json");
        ((ObjectNode) n.get("comprobante")).putNull("consecutivo").putNull("fecha");
        n.putArray("lineas");
        assertThat(RevalidadorCompraGastos.motivos(leer(n)))
            .containsExactly(SIN_IDENTIFICACION, SIN_FECHA, SIN_COMPROBANTE, SIN_LINEAS);
        assertThat(MotivoBorradorCompra.values()).hasSize(10).endsWith(MotivoBorradorCompra.REGLA_ERP);
    }
}
