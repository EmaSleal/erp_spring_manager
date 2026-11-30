package api.astro.whats_orders_manager.modules.integraciones.gastos.contrato;

import api.astro.whats_orders_manager.modules.compras.service.AdjuntoComprobante;
import api.astro.whats_orders_manager.modules.compras.service.AdjuntoComprobanteService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Foto de la factura que envía el bot (contrato gastos_entradas §2; T-071 criterio 5): JPEG, PNG o WebP de hasta 10 MB. El tipo
 * se decide por los primeros bytes del contenido (magic bytes), nunca por el Content-Type ni por el nombre que manda el cliente;
 * la extensión con que se guarda sale de ese tipo. Más grande → 413; otro contenido → 415.
 */
@Component
public class ArchivoFacturaValidator {

    public static final long TAMANO_MAXIMO = 10L * 1024 * 1024;

    /** Rechazo del archivo con el código HTTP del contrato (413 o 415) y un mensaje fijo. */
    public static class ArchivoRechazadoException extends RuntimeException {
        private final HttpStatus status;

        public ArchivoRechazadoException(HttpStatus status, String mensaje) {
            super(mensaje);
            this.status = status;
        }

        public HttpStatus getStatus() {
            return status;
        }
    }

    public static final String MSG_TAMANO = "El archivo excede 10 MB";
    public static final String MSG_TIPO = "El archivo debe ser una imagen JPEG, PNG o WebP";

    /** null o vacío = sin archivo. */
    public AdjuntoComprobante validar(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            return null;
        }
        if (archivo.getSize() > TAMANO_MAXIMO) {
            throw new ArchivoRechazadoException(HttpStatus.PAYLOAD_TOO_LARGE, MSG_TAMANO);
        }
        byte[] contenido;
        try {
            contenido = archivo.getBytes();
        } catch (IOException e) {
            throw new ArchivoRechazadoException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, MSG_TIPO);
        }
        if (contenido.length > TAMANO_MAXIMO) {
            throw new ArchivoRechazadoException(HttpStatus.PAYLOAD_TOO_LARGE, MSG_TAMANO);
        }
        String extension = tipoPorContenido(contenido);
        if (extension == null) {
            throw new ArchivoRechazadoException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, MSG_TIPO);
        }
        String original = archivo.getOriginalFilename() == null || archivo.getOriginalFilename().isBlank()
            ? "factura." + extension : AdjuntoComprobanteService.nombreSeguro(archivo.getOriginalFilename());
        return new AdjuntoComprobante(contenido, original, extension, "image/" + (extension.equals("jpg") ? "jpeg" : extension));
    }

    /** jpg, png o webp según los primeros bytes; null si no es ninguno. */
    static String tipoPorContenido(byte[] c) {
        if (empieza(c, 0, 0xFF, 0xD8, 0xFF)) {
            return "jpg";
        }
        if (empieza(c, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "png";
        }
        if (empieza(c, 0, 'R', 'I', 'F', 'F') && empieza(c, 8, 'W', 'E', 'B', 'P')) {
            return "webp";
        }
        return null;
    }

    private static boolean empieza(byte[] c, int desde, int... esperado) {
        if (c.length < desde + esperado.length) {
            return false;
        }
        for (int i = 0; i < esperado.length; i++) {
            if ((c[desde + i] & 0xFF) != esperado[i]) {
                return false;
            }
        }
        return true;
    }
}
