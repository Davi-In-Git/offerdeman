package com.offerdeman.model;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/**
 * Registro imutável de auditoria administrativa.
 * Toda ação de um administrador (login, consultas sensíveis como conversas, edições, verificações,
 * criação de admins e exclusões) é gravada aqui com IP, navegador, alvo e resumo da operação.
 * Não possui endpoint de edição ou exclusão.
 */
@Entity
@Table(name = "admin_audit_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminAuditLog extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(name = "admin_id")
    private UUID adminId;

    @Column(name = "admin_email", nullable = false, length = 100)
    private String adminEmail;

    @Column(name = "admin_nome", nullable = false, length = 150)
    private String adminNome;

    @Column(nullable = false, length = 60)
    private String acao;

    @Column(name = "entidade_alvo", nullable = false, length = 40)
    private String entidadeAlvo;

    @Column(name = "alvo_id", length = 120)
    private String alvoId;

    @Column(columnDefinition = "TEXT")
    private String detalhes;

    @Column(name = "ip_address", nullable = false, length = 64)
    private String ipAddress;

    @Column(name = "user_agent", length = 300)
    private String userAgent;
}
