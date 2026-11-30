package api.astro.whats_orders_manager.modules.integraciones.gastos;

import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.ArchivoFacturaValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** T-071 criterio 5: foto JPEG/PNG/WebP de hasta 10 MB, por contenido (magic bytes), 413/415. */
@DisplayName("T-071 — foto de la factura: tipo por contenido y tamaño")
class ArchivoFacturaValidatorTest {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};
    static final byte[] WEBP = {'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};

    private final ArchivoFacturaValidator v = new ArchivoFacturaValidator();

    @Test
    @DisplayName("JPEG, PNG y WebP se aceptan aunque el Content-Type y el nombre mientan; la extensión sale del contenido")
    void aceptados() {
        assertThat(v.validar(new MockMultipartFile("archivo", "x.pdf", "application/pdf", JPEG)).extension()).isEqualTo("jpg");
        assertThat(v.validar(new MockMultipartFile("archivo", "x.jpg", "text/plain", PNG)).extension()).isEqualTo("png");
        var w = v.validar(new MockMultipartFile("archivo", "../../etc/f.webp", "image/png", WEBP));
        assertThat(w.extension()).isEqualTo("webp");
        assertThat(w.tipo()).isEqualTo("image/webp");
        assertThat(w.nombreOriginal()).isEqualTo("f.webp");
        assertThat(v.validar(null)).isNull();
        assertThat(v.validar(new MockMultipartFile("archivo", "v.jpg", "image/jpeg", new byte[0]))).isNull();
    }

    @Test
    @DisplayName("un PDF o un texto con Content-Type de imagen → 415")
    void tipoNoAdmitido() {
        assertThatThrownBy(() -> v.validar(new MockMultipartFile("archivo", "f.jpg", "image/jpeg",
            "%PDF-1.4".getBytes(StandardCharsets.ISO_8859_1))))
            .isInstanceOfSatisfying(ArchivoFacturaValidator.ArchivoRechazadoException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
        assertThatThrownBy(() -> v.validar(new MockMultipartFile("archivo", "f.webp", "image/webp", new byte[]{'R', 'I', 'F', 'F'})))
            .isInstanceOf(ArchivoFacturaValidator.ArchivoRechazadoException.class);
    }

    @Test
    @DisplayName("más de 10 MB → 413; exactamente 10 MB se acepta")
    void tamano() {
        byte[] grande = new byte[(int) ArchivoFacturaValidator.TAMANO_MAXIMO + 1];
        System.arraycopy(JPEG, 0, grande, 0, JPEG.length);
        assertThatThrownBy(() -> v.validar(new MockMultipartFile("archivo", "f.jpg", "image/jpeg", grande)))
            .isInstanceOfSatisfying(ArchivoFacturaValidator.ArchivoRechazadoException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
        byte[] justo = new byte[(int) ArchivoFacturaValidator.TAMANO_MAXIMO];
        System.arraycopy(JPEG, 0, justo, 0, JPEG.length);
        assertThat(v.validar(new MockMultipartFile("archivo", "f.jpg", "image/jpeg", justo))).isNotNull();
    }
}
