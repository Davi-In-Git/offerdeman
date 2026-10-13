package com.offerdeman.model;

import lombok.*;
import org.hibernate.annotations.GenericGenerator;

import javax.persistence.*;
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
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    @Column(columnDefinition = "BINARY(16)")
    private UUID id;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private Role role;

    private boolean active;

    @Column(length = 500)
    private String fotoPerfil;

    @Column(length = 9)
    private String cep;

    // Onde o cliente mora: a busca mostra só os prestadores que atendem esse local.
    @Column(length = 50)
    @Enumerated(EnumType.STRING)
    private Prestador.RegiaoAtendimento regiao;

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
