package api.astro.whats_orders_manager.shared.secuencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Última posición usada de una secuencia de documentos (ADR-081 §1a): una fila por tipo y año, única por la clave
 * primaria (tipo, anio). Solo la modifica {@link SecuenciaServiceJpa}, con la fila bloqueada.
 */
@Entity
@Table(name = "secuencias_documento")
@IdClass(SecuenciaDocumento.Clave.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SecuenciaDocumento {

    @Id
    @Column(name = "tipo", length = 30, nullable = false)
    private String tipo;

    @Id
    @Column(name = "anio", nullable = false)
    private Integer anio;

    @Column(name = "ultimo", nullable = false)
    private Integer ultimo;

    /** Avanza la secuencia y devuelve la posición nueva. */
    int avanzar() {
        ultimo = ultimo + 1;
        return ultimo;
    }

    /** Adelanta la secuencia hasta {@code nuevoUltimo} si es mayor (nunca retrocede). */
    void adelantarA(int nuevoUltimo) {
        if (nuevoUltimo > ultimo) {
            ultimo = nuevoUltimo;
        }
    }

    /** Clave compuesta (tipo, anio). */
    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Clave implements Serializable {
        private String tipo;
        private Integer anio;
    }
}
