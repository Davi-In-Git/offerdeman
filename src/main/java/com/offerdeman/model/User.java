package com.offerdeman.model;

import lombok.*;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false)
    private Role role;

    private boolean active;

    @Column(length = 500)
    private String fotoPerfil;

    @Column(length = 9)
    private String cep;

    // Onde o cliente mora: a busca mostra só os prestadores que atendem esse local.
    @Column(length = 50)
    private Prestador.RegiaoAtendimento regiao;

    // Quando a senha ou o e-mail mudou pela última vez: tokens emitidos antes disso deixam de valer
    // (JwtAuthenticationFilter). Nulo = nunca mudou. Em Postgres com ddl-auto validate, criar a coluna
    // users.senha_alterada_em à mão.
    private java.time.Instant senhaAlteradaEm;

    // Suspensão temporária aplicada pela moderação (máximo 6 meses). Enquanto suspensoAte > agora,
    // a conta fica totalmente bloqueada no login, no filtro JWT e fora das buscas.
    private java.time.LocalDateTime suspensoAte;

    @Column(length = 500)
    private String motivoSuspensao;

    private java.time.LocalDateTime suspensoEm;

    public boolean estaSuspenso(java.time.LocalDateTime agora) {
        return suspensoAte != null && suspensoAte.isAfter(agora);
    }

    public enum Role {
        ROLE_ADMIN,
        CONSUMIDOR,
        PRESTADOR;

        public String getDisplayName() {
            switch (this) {
                case PRESTADOR: return "Prestador de Serviço";
                case CONSUMIDOR: return "Cliente";
                default: return this.name();
            }
        }
    }
}
