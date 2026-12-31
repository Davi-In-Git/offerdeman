package com.offerdeman.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminCreateUserRequestDTO {

    @NotBlank(message = "Nome é obrigatório")
    @Size(max = 150)
    private String name;

    @NotBlank(message = "Email é obrigatório")
    @Email(message = "Email inválido")
    @Size(max = 100)
    private String email;

    @NotBlank(message = "Senha é obrigatória")
    @Size(min = 6, max = 72, message = "Senha deve ter entre 6 e 72 caracteres")
    private String password;

    @NotBlank(message = "Papel é obrigatório")
    @Size(max = 20)
    private String role; // CONSUMIDOR | PRESTADOR | ROLE_ADMIN

    @Size(max = 60)
    private String regiao;

    @Size(max = 9)
    private String cep;

    @Size(max = 40)
    private String categoria;

    private Boolean atendeTodoDf;
    private Boolean verificado;

    @Size(max = 2000)
    private String descricao;
}
