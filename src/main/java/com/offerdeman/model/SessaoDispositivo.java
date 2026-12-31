package com.offerdeman.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;
import java.util.UUID;

/**
 * Um login feito na conta (tela "Meus dispositivos"). O id vai dentro do token (claim "sid"): se a sessão for
 * encerrada, o JwtAuthenticationFilter recusa o token na hora, mesmo antes de ele vencer.
 *
 * <p>{@code @DynamicUpdate}: grava só a coluna que mudou. Sem isso, um "último acesso" salvo no mesmo instante em
 * que a sessão é encerrada regravaria {@code encerradaEm = null} e a sessão voltaria a valer.
 */
@Entity
@DynamicUpdate
@Table(name = "sessoes_dispositivo", indexes = @Index(name = "idx_sessoes_dispositivo_usuario", columnList = "usuario_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessaoDispositivo {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private User usuario;

    // Identifica o navegador (cookie od_aparelho): vários logins no mesmo lugar viram um dispositivo só na lista
    @Column(nullable = false)
    private UUID aparelhoId;

    @Column(nullable = false, length = 20)
    private Tipo tipo;

    @Column(nullable = false, length = 40)
    private String sistema;

    @Column(nullable = false, length = 40)
    private String navegador;

    // Nulo quando não dá para saber: a tela diz isso em vez de chutar
    @Column(length = 80)
    private String localizacao;

    // Região do DF, só quando a pessoa permitiu a localização neste aparelho. A coordenada não é guardada
    @Column(length = 60)
    private String regiao;

    @Column(nullable = false)
    private Instant criadaEm;

    @Column(nullable = false)
    private Instant ultimoAcesso;

    // Igual à validade do token
    @Column(nullable = false)
    private Instant expiraEm;

    private Instant encerradaEm;

    public enum Tipo {
        COMPUTADOR, CELULAR, TABLET, DESCONHECIDO
    }
}
