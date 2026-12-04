package api.astro.whats_orders_manager.modules.facturacion.service.impl;

import com.itextpdf.kernel.events.Event;
import com.itextpdf.kernel.events.IEventHandler;
import com.itextpdf.kernel.events.PdfDocumentEvent;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.xobject.PdfFormXObject;
import com.itextpdf.layout.Canvas;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.properties.TextAlignment;

/** Pie «Página X de Y»: el total se escribe al cerrar el documento, en un marcador reservado en cada página. */
final class FacturaPdfPaginas implements IEventHandler {

    private static final float ANCHO_TOTAL = 24f;
    private static final PdfFont FUENTE = fuente();
    private final PdfFormXObject total = new PdfFormXObject(new Rectangle(0, 0, ANCHO_TOTAL, 12));

    private static PdfFont fuente() {
        try {
            return PdfFontFactory.createFont(StandardFonts.HELVETICA);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void handleEvent(Event event) {
        PdfDocumentEvent docEvent = (PdfDocumentEvent) event;
        PdfDocument pdf = docEvent.getDocument();
        PdfPage page = docEvent.getPage();
        Rectangle size = page.getPageSize();
        String texto = "Página " + pdf.getPageNumber(page) + " de ";
        float ancho = FUENTE.getWidth(texto, 8f);
        float y = 18f;
        float x = (size.getWidth() - ancho - ANCHO_TOTAL) / 2;
        PdfCanvas pdfCanvas = new PdfCanvas(page.newContentStreamAfter(), page.getResources(), pdf);
        try (Canvas canvas = new Canvas(pdfCanvas, new Rectangle(x, y, ancho + 2f, 12f))) {
            canvas.add(new Paragraph(texto).setFontSize(8)
                    .setTextAlignment(TextAlignment.LEFT).setMargin(0));
        }
        pdfCanvas.addXObjectAt(total, x + ancho, y);
        pdfCanvas.release();
    }

    /** Llamar antes de cerrar el documento, con el número final de páginas. */
    void escribirTotal(PdfDocument pdf) {
        try (Canvas canvas = new Canvas(total, pdf)) {
            canvas.add(new Paragraph(String.valueOf(pdf.getNumberOfPages())).setFontSize(8).setMargin(0));
        }
    }
}
