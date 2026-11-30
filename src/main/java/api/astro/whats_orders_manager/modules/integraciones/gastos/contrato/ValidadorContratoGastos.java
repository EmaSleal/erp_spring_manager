package api.astro.whats_orders_manager.modules.integraciones.gastos.contrato;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Validación de esquema del cuerpo {@code datos} del contrato gastos_entradas v1 (§3, §4.1). Cualquier error es un 400
 * definitivo con la lista completa de errores (campo y regla, sin eco de los valores recibidos). No decide REGISTRADA ni
 * BORRADOR: eso es {@link RevalidadorCompraGastos}. Los campos desconocidos y el objeto {@code lectura} se ignoran.
 */
@Component
public class ValidadorContratoGastos {

    public static final int VERSION = 1;
    public static final int MAX_BYTES_DATOS = 64 * 1024;
    public static final int MAX_LINEAS = 200;

    private static final Pattern MONTO = Pattern.compile("\\d{1,13}\\.\\d{2}");
    private static final Pattern CLAVE = Pattern.compile("\\d{50}");
    private static final Pattern CONSECUTIVO = Pattern.compile("\\d{20}");
    private static final Pattern IDENTIFICACION = Pattern.compile("[1-9]\\d{8,11}");
    private static final Pattern FECHA = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern TARIFA = Pattern.compile("0[1-9]|1[01]");
    /** Id del mensaje de WhatsApp: ASCII visible, sin espacios. */
    private static final Pattern ORIGEN_ID = Pattern.compile("[\\x21-\\x7E]{1,128}");

    /** Resultado: la solicitud si no hay errores; si no, la lista de errores. */
    public record Resultado(SolicitudCompraGastos solicitud, List<String> errores) {
        public boolean valido() {
            return errores.isEmpty();
        }
    }

    private final ObjectMapper objectMapper;

    public ValidadorContratoGastos(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Resultado validar(String datos) {
        List<String> errores = new ArrayList<>();
        if (datos == null || datos.isBlank()) {
            return new Resultado(null, List.of("datos: obligatorio"));
        }
        if (datos.length() > MAX_BYTES_DATOS) {
            return new Resultado(null, List.of("datos: excede " + MAX_BYTES_DATOS + " bytes"));
        }
        JsonNode raiz;
        try {
            raiz = objectMapper.readTree(datos);
        } catch (JsonProcessingException e) {
            return new Resultado(null, List.of("datos: JSON inválido"));
        }
        if (raiz == null || !raiz.isObject()) {
            return new Resultado(null, List.of("datos: debe ser un objeto JSON"));
        }

        JsonNode version = raiz.get("version");
        if (version == null || !version.isIntegralNumber() || version.asInt() != VERSION) {
            errores.add("version: debe ser " + VERSION);
        }
        String origenId = texto(raiz, "origen_id", "origen_id", true, ORIGEN_ID, "texto ASCII sin espacios de hasta 128 caracteres", errores);
        OffsetDateTime recibidoEn = fechaHora(raiz, "recibido_en", errores);

        JsonNode comprobante = objeto(raiz, "comprobante", errores);
        String clave = null;
        String consecutivo = null;
        LocalDate fecha = null;
        String moneda = null;
        if (comprobante != null) {
            clave = texto(comprobante, "clave", "comprobante.clave", false, CLAVE, "50 dígitos o null", errores);
            consecutivo = texto(comprobante, "consecutivo", "comprobante.consecutivo", false, CONSECUTIVO, "20 dígitos o null", errores);
            fecha = fecha(comprobante, "fecha", "comprobante.fecha", errores);
            moneda = texto(comprobante, "moneda", "comprobante.moneda", true, Pattern.compile("CRC"), "solo CRC en la versión 1", errores);
        }

        JsonNode proveedor = objeto(raiz, "proveedor", errores);
        String identificacion = null;
        String nombre = null;
        if (proveedor != null) {
            identificacion = texto(proveedor, "identificacion", "proveedor.identificacion", false, IDENTIFICACION,
                "de 9 a 12 dígitos sin ceros a la izquierda, o null", errores);
            nombre = texto(proveedor, "nombre", "proveedor.nombre", true, Pattern.compile("(?s).{1,200}"),
                "obligatorio, hasta 200 caracteres", errores);
            if (nombre != null && nombre.isBlank()) {
                errores.add("proveedor.nombre: obligatorio, hasta 200 caracteres");
                nombre = null;
            }
        }

        JsonNode totales = objeto(raiz, "totales", errores);
        BigDecimal subtotal = null;
        BigDecimal descuento = null;
        BigDecimal ivaTotal = null;
        BigDecimal total = null;
        if (totales != null) {
            subtotal = monto(totales, "subtotal", "totales.subtotal", errores);
            descuento = monto(totales, "descuento", "totales.descuento", errores);
            ivaTotal = monto(totales, "iva", "totales.iva", errores);
            total = monto(totales, "total", "totales.total", errores);
        }

        List<SolicitudCompraGastos.Linea> lineas = lineas(raiz, errores);

        if (!errores.isEmpty()) {
            return new Resultado(null, List.copyOf(errores));
        }
        return new Resultado(new SolicitudCompraGastos(VERSION, origenId, recibidoEn, clave, consecutivo, fecha, moneda,
            identificacion, nombre.trim(), subtotal, descuento, ivaTotal, total, List.copyOf(lineas), datos), List.of());
    }

    private static List<SolicitudCompraGastos.Linea> lineas(JsonNode raiz, List<String> errores) {
        List<SolicitudCompraGastos.Linea> lineas = new ArrayList<>();
        JsonNode nodoLineas = raiz.get("lineas");
        if (nodoLineas == null || !nodoLineas.isArray()) {
            errores.add("lineas: debe ser una lista (puede venir vacía)");
        } else if (nodoLineas.size() > MAX_LINEAS) {
            errores.add("lineas: máximo " + MAX_LINEAS);
        } else {
            for (int i = 0; i < nodoLineas.size(); i++) {
                String p = "lineas[" + i + "]";
                JsonNode l = nodoLineas.get(i);
                if (l == null || !l.isObject()) {
                    errores.add(p + ": debe ser un objeto");
                    continue;
                }
                String descripcion = texto(l, "descripcion", p + ".descripcion", false, Pattern.compile("(?s).{0,300}"),
                    "texto de hasta 300 caracteres o null", errores);
                String tarifa = texto(l, "tarifa_codigo", p + ".tarifa_codigo", false, TARIFA, "código 01 a 11 o null", errores);
                BigDecimal base = monto(l, "base", p + ".base", errores);
                BigDecimal iva = monto(l, "iva", p + ".iva", errores);
                BigDecimal tot = monto(l, "total", p + ".total", errores);
                lineas.add(new SolicitudCompraGastos.Linea(descripcion, tarifa, base, iva, tot));
            }
        }
        return lineas;
    }

    private static JsonNode objeto(JsonNode padre, String campo, List<String> errores) {
        JsonNode n = padre.get(campo);
        if (n == null || !n.isObject()) {
            errores.add(campo + ": objeto obligatorio");
            return null;
        }
        return n;
    }

    /** Texto que cumple el patrón; null si el campo es null o falta y no es obligatorio. */
    private static String texto(JsonNode padre, String campo, String ruta, boolean obligatorio, Pattern patron, String regla,
                                List<String> errores) {
        JsonNode n = padre.get(campo);
        if (n == null || n.isNull()) {
            if (obligatorio) {
                errores.add(ruta + ": obligatorio");
            }
            return null;
        }
        if (!n.isTextual() || !patron.matcher(n.textValue()).matches()) {
            errores.add(ruta + ": " + regla);
            return null;
        }
        return n.textValue();
    }

    private static BigDecimal monto(JsonNode padre, String campo, String ruta, List<String> errores) {
        JsonNode n = padre.get(campo);
        if (n == null || !n.isTextual() || !MONTO.matcher(n.textValue()).matches()) {
            errores.add(ruta + ": monto obligatorio como cadena decimal con punto y 2 decimales");
            return null;
        }
        return new BigDecimal(n.textValue());
    }

    private static LocalDate fecha(JsonNode padre, String campo, String ruta, List<String> errores) {
        JsonNode n = padre.get(campo);
        if (n == null || n.isNull()) {
            return null;
        }
        if (n.isTextual() && FECHA.matcher(n.textValue()).matches()) {
            try {
                return LocalDate.parse(n.textValue());
            } catch (DateTimeParseException e) {
                // cae al error
            }
        }
        errores.add(ruta + ": fecha ISO YYYY-MM-DD o null");
        return null;
    }

    private static OffsetDateTime fechaHora(JsonNode padre, String campo, List<String> errores) {
        JsonNode n = padre.get(campo);
        if (n != null && n.isTextual() && n.textValue().length() <= 40) {
            try {
                return OffsetDateTime.parse(n.textValue());
            } catch (DateTimeParseException e) {
                // cae al error
            }
        }
        errores.add(campo + ": fecha y hora ISO-8601 con desplazamiento obligatoria");
        return null;
    }
}
