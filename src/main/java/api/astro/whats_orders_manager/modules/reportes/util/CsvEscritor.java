package api.astro.whats_orders_manager.modules.reportes.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;

/**
 * Escritor de CSV: UTF-8 con BOM, separador coma, escape RFC 4180, montos con punto decimal, dos decimales y sin
 * símbolo de moneda (ADR-082 §2).
 */
public final class CsvEscritor {

    public static final String BOM = "﻿";

    private final StringBuilder texto = new StringBuilder(BOM);

    /** Agrega una fila; los {@link BigDecimal} salen con dos decimales y punto, el resto con su {@code toString}. */
    public CsvEscritor fila(Object... valores) {
        for (int i = 0; i < valores.length; i++) {
            if (i > 0) {
                texto.append(',');
            }
            texto.append(escapar(formatear(valores[i])));
        }
        texto.append("\r\n");
        return this;
    }

    public byte[] bytes() {
        return texto.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static String formatear(Object valor) {
        if (valor == null) {
            return "";
        }
        if (valor instanceof BigDecimal monto) {
            return monto.setScale(2, RoundingMode.HALF_UP).toPlainString();
        }
        return valor instanceof Number ? valor.toString() : neutralizarFormula(valor.toString());
    }

    /** Un texto que empieza con =, +, -, @, tabulación o retorno de carro se antepone con comilla simple (inyección de fórmulas). */
    private static String neutralizarFormula(String texto) {
        if (!texto.isEmpty() && "=+-@\t\r".indexOf(texto.charAt(0)) >= 0) {
            return "'" + texto;
        }
        return texto;
    }

    public static String escapar(String valor) {
        if (valor.contains(",") || valor.contains("\"") || valor.contains("\n") || valor.contains("\r")) {
            return "\"" + valor.replace("\"", "\"\"") + "\"";
        }
        return valor;
    }
}
