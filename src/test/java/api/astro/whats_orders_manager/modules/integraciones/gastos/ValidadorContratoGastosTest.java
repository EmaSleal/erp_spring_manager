package api.astro.whats_orders_manager.modules.integraciones.gastos;

import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.ValidadorContratoGastos;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** T-071 criterio 6: esquema del contrato gastos_entradas v1 (§3) → 400 con la lista de errores. */
@DisplayName("T-071 — validación de esquema del contrato gastos_entradas v1")
class ValidadorContratoGastosTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final ValidadorContratoGastos validador = new ValidadorContratoGastos(mapper);

    private static String ejemplo(String nombre) throws Exception {
        return Files.readString(Path.of("docs/diseno/contrato-gastos-entradas", nombre));
    }

    private ObjectNode registrada() throws Exception {
        return (ObjectNode) mapper.readTree(ejemplo("registrada.json"));
    }

    @Test
    @DisplayName("registrada.json es válido y se lee con montos exactos, fecha y líneas")
    void valido() throws Exception {
        var r = validador.validar(ejemplo("registrada.json"));
        assertThat(r.errores()).isEmpty();
        var s = r.solicitud();
        assertThat(s.origenId()).isEqualTo("CONTRATO-REGISTRADA-1");
        assertThat(s.fecha()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(s.total()).isEqualByComparingTo(new BigDecimal("75794.18"));
        assertThat(s.lineas()).hasSize(2);
        assertThat(s.lineas().get(1).tarifaCodigo()).isEqualTo("02");
        assertThat(s.datosJson()).contains("CONTRATO-REGISTRADA-1");
    }

    @Test
    @DisplayName("invalido.json: todos los errores de una vez, sin eco de valores")
    void invalido() throws Exception {
        var r = validador.validar(ejemplo("invalido.json"));
        assertThat(r.valido()).isFalse();
        assertThat(r.errores()).contains("version: debe ser 1", "comprobante.moneda: solo CRC en la versión 1",
            "totales.subtotal: monto obligatorio como cadena decimal con punto y 2 decimales",
            "lineas[0].tarifa_codigo: código 01 a 11 o null");
        assertThat(String.join(" ", r.errores())).doesNotContain("USD", "69103.15", "03101234567");
    }

    @Test
    @DisplayName("origen_id obligatorio; nulls admitidos en clave, consecutivo, fecha, identificación y tarifa")
    void obligatoriosYNulos() throws Exception {
        ObjectNode n = registrada();
        n.remove("origen_id");
        assertThat(validador.validar(n.toString()).errores()).containsExactly("origen_id: obligatorio");

        n = registrada();
        ((ObjectNode) n.get("comprobante")).putNull("clave").putNull("consecutivo").putNull("fecha");
        ((ObjectNode) n.get("proveedor")).putNull("identificacion");
        ((ObjectNode) n.get("lineas").get(0)).putNull("tarifa_codigo");
        assertThat(validador.validar(n.toString()).errores()).isEmpty();
    }

    @Test
    @DisplayName("montos: cadena con 2 decimales; número JSON, 1 decimal o negativo → error")
    void montos() throws Exception {
        for (String malo : new String[]{"1.5", "-1.00", "1,00", "1"}) {
            ObjectNode n = registrada();
            ((ObjectNode) n.get("totales")).put("iva", malo);
            assertThat(validador.validar(n.toString()).errores()).as(malo).containsExactly(
                "totales.iva: monto obligatorio como cadena decimal con punto y 2 decimales");
        }
        ObjectNode n = registrada();
        ((ObjectNode) n.get("totales")).put("iva", 6691.03);
        assertThat(validador.validar(n.toString()).valido()).isFalse();
    }

    @Test
    @DisplayName("formatos: clave 50 dígitos, consecutivo 20, fecha ISO real, tarifa 01–11, versión 1, recibido_en con desplazamiento")
    void formatos() throws Exception {
        ObjectNode n = registrada();
        ((ObjectNode) n.get("comprobante")).put("consecutivo", "123").put("fecha", "2026-02-30");
        ((ObjectNode) n.get("lineas").get(0)).put("tarifa_codigo", "00");
        n.put("recibido_en", "2026-11-20T14:32:10");
        n.put("version", "1");
        assertThat(validador.validar(n.toString()).errores()).containsExactlyInAnyOrder(
            "version: debe ser 1",
            "recibido_en: fecha y hora ISO-8601 con desplazamiento obligatoria",
            "comprobante.consecutivo: 20 dígitos o null",
            "comprobante.fecha: fecha ISO YYYY-MM-DD o null",
            "lineas[0].tarifa_codigo: código 01 a 11 o null");
    }

    @Test
    @DisplayName("lineas vacía es válida (será SIN_LINEAS); sin lineas o JSON roto → 400")
    void lineas() throws Exception {
        ObjectNode n = registrada();
        n.putArray("lineas");
        assertThat(validador.validar(n.toString()).valido()).isTrue();
        n.remove("lineas");
        assertThat(validador.validar(n.toString()).errores()).containsExactly("lineas: debe ser una lista (puede venir vacía)");
        assertThat(validador.validar("{no es json").errores()).containsExactly("datos: JSON inválido");
        assertThat(validador.validar("").errores()).containsExactly("datos: obligatorio");
    }
}
