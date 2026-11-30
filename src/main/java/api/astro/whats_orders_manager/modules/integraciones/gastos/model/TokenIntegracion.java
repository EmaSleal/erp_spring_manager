package api.astro.whats_orders_manager.modules.integraciones.gastos.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Token de máquina de una integración (T-071, ADR-077 §3, ADR-086 §3): se guarda solo el hash SHA-256 (hex) del token, ligado
 * al usuario técnico. El token en claro se muestra una sola vez al generarlo y nunca se persiste ni se registra en logs.
 */
@Entity
@Table(name = "token_integracion", uniqueConstraints = {
    @UniqueConstraint(name = "uk_token_integracion_hash", columnNames = "token_hash")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "tokenHash")
public class TokenIntegracion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "usuario_id", nullable = false)
    private Integer usuarioId;

    @Column(nullable = false)
    private boolean activo;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "creado_por_id")
    private Integer creadoPorId;

    @Column(name = "ultimo_uso")
    private LocalDateTime ultimoUso;

    @Column(name = "desactivado_en")
    private LocalDateTime desactivadoEn;
}
