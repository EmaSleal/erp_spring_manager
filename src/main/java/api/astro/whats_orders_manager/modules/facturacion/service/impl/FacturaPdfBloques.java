package api.astro.whats_orders_manager.modules.facturacion.service.impl;

import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.element.Text;
import com.itextpdf.layout.properties.UnitValue;

import java.util.ArrayList;
import java.util.List;

/**
 * ADR-091: bloques «Emisor», «Receptor» y «Datos del documento» del PDF de factura, nota de crédito y
 * comprobante de venta del RTS. Sin estado ni dependencias: recibe los datos ya resueltos y decide qué campos
 * se imprimen (los opcionales sin valor no salen; la excepción del RTS es la identificación del receptor).
 */
final class FacturaPdfBloques {

    /** Línea de un bloque; sin etiqueta solo se imprime el valor. */
    record Campo(String etiqueta, String valor) {
    }

    record DatosEmisor(String nombre, String etiquetaIdentificacion, String identificacion, String direccion,
                       String telefono, String email, String actividad) {
    }

    record DatosReceptor(String nombre, String identificacion, String email, String telefono, String direccion) {
    }

    /** Fechas ya formateadas; {@code credito} y {@code enColones} deciden plazo/vencimiento y tipo de cambio. */
    record DatosDocumento(String fechaEmision, String fechaEntrega, String condicionVenta, String medioPago,
                          boolean credito, String plazo, String vencimiento, String moneda, boolean enColones,
                          String tipoCambio, String vendedor, String ordenCompra, String observaciones) {
    }

    private FacturaPdfBloques() {
    }

    static List<Campo> camposEmisor(DatosEmisor e) {
        List<Campo> campos = new ArrayList<>();
        campos.add(new Campo(null, vacioSiNull(e.nombre())));
        campos.add(new Campo(e.etiquetaIdentificacion(), vacioSiNull(e.identificacion())));
        agregar(campos, null, e.direccion());
        agregar(campos, "Tel", e.telefono());
        agregar(campos, null, e.email());
        agregar(campos, "Actividad económica", e.actividad());
        return campos;
    }

    /** El nombre y la identificación siempre salen en el RTS (art. 7 Decreto 43881-H); en los demás, solo con valor. */
    static List<Campo> camposReceptor(DatosReceptor r, boolean comprobanteRts) {
        List<Campo> campos = new ArrayList<>();
        campos.add(new Campo("Nombre", vacioSiNull(r.nombre())));
        if (comprobanteRts) {
            campos.add(new Campo("Identificación", vacioSiNull(r.identificacion())));
        } else {
            agregar(campos, "Identificación", r.identificacion());
        }
        agregar(campos, "Correo", r.email());
        agregar(campos, "Teléfono", r.telefono());
        agregar(campos, "Dirección", r.direccion());
        return campos;
    }

    static List<Campo> camposDocumento(DatosDocumento d) {
        List<Campo> campos = new ArrayList<>();
        agregar(campos, "Fecha de emisión", d.fechaEmision());
        agregar(campos, "Fecha de entrega", d.fechaEntrega());
        agregar(campos, "Condición de venta", d.condicionVenta());
        agregar(campos, "Medio de pago", d.medioPago());
        if (d.credito()) {
            agregar(campos, "Plazo", d.plazo());
            agregar(campos, "Vencimiento", d.vencimiento());
        }
        agregar(campos, "Moneda", d.moneda());
        if (!d.enColones()) {
            agregar(campos, "Tipo de cambio", d.tipoCambio());
        }
        agregar(campos, "Vendedor", d.vendedor());
        agregar(campos, "Orden de compra", d.ordenCompra());
        agregar(campos, "Observaciones", d.observaciones());
        return campos;
    }

    /** Emisor y receptor lado a lado y, debajo, los datos del documento a todo el ancho; cada bloque con su título. */
    static Table tabla(DatosEmisor emisor, DatosReceptor receptor, DatosDocumento documento, boolean comprobanteRts) {
        Table table = new Table(UnitValue.createPercentArray(new float[] {50f, 50f})).useAllAvailableWidth();
        table.addCell(celda("Emisor", camposEmisor(emisor)));
        table.addCell(celda("Receptor", camposReceptor(receptor, comprobanteRts)));
        table.addCell(celda("Datos del documento", camposDocumento(documento), 2));
        // la fila del documento ocupa todo el ancho (colspan 2) para que los datos largos no se partan
        return table;
    }

    private static Cell celda(String titulo, List<Campo> campos) {
        return celda(titulo, campos, 1);
    }

    private static Cell celda(String titulo, List<Campo> campos, int colspan) {
        Cell cell = new Cell(1, colspan).setBorder(Border.NO_BORDER);
        cell.add(new Paragraph(titulo).setBold().setFontSize(10));
        for (Campo c : campos) {
            Paragraph p = new Paragraph().setFontSize(9);
            if (c.etiqueta() != null) {
                p.add(new Text(c.etiqueta() + ":").setBold()).add(" ");
            }
            cell.add(p.add(c.valor()));
        }
        return cell;
    }

    private static void agregar(List<Campo> campos, String etiqueta, String valor) {
        if (valor != null && !valor.isBlank()) {
            campos.add(new Campo(etiqueta, valor));
        }
    }

    private static String vacioSiNull(String valor) {
        return valor != null ? valor : "";
    }
}
