package api.astro.whats_orders_manager.modules.d105.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Tramo de parámetros del D-105 con vigencia (T-070, ADR-075). Rige desde {@code vigenteDesde} hasta el día anterior al
 * inicio del siguiente tramo; no hay valores por defecto. Sus factores por categoría y sus cuentas de compra (códigos raíz)
 * van en tablas hijas.
 */
@Entity
@Table(name = "parametro_rts", uniqueConstraints = {
    @UniqueConstraint(name = "uk_parametro_rts_desde", columnNames = "vigente_desde")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ParametroRts {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vigente_desde", nullable = false)
    private LocalDate vigenteDesde;

    /** Factor de la renta aplicado al total computable (p. ej. 0.010). */
    @Column(name = "factor_renta", nullable = false, precision = 10, scale = 6)
    private java.math.BigDecimal factorRenta;

    /** true: el monto computable de cada línea es base + IVA; false: solo la base. Sin valor por defecto. */
    @Column(name = "base_con_iva", nullable = false)
    private boolean baseConIva;

    /**
     * Regla de redondeo del monto declarado (T-072). Sin valor por defecto: los tramos anteriores a T-072 quedan nulos y el
     * cálculo falla con un error explícito hasta que se cargue un tramo con la regla.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "redondeo", length = 10)
    private RedondeoRts redondeo;

    @Column(length = 500)
    private String nota;

    @Column(name = "usuario_id")
    private Integer usuarioId;

    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro;

    @OneToMany(mappedBy = "parametro", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @ToString.Exclude
    private Set<ParametroRtsCategoria> categorias = new LinkedHashSet<>();

    @OneToMany(mappedBy = "parametro", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @ToString.Exclude
    private Set<ParametroRtsCuenta> cuentas = new LinkedHashSet<>();

    /** Factor de la categoría, o null si el tramo no lo tiene. */
    public java.math.BigDecimal factorDe(CategoriaD105 categoria) {
        return categorias.stream().filter(c -> c.getCategoria() == categoria).map(ParametroRtsCategoria::getFactor)
            .findFirst().orElse(null);
    }

    /** Códigos raíz de las cuentas de compra, ordenados. */
    public java.util.List<String> codigosCuentas() {
        return cuentas.stream().map(ParametroRtsCuenta::getCodigoRaiz).sorted().toList();
    }
}
