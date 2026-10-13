package com.offerdeman.dto;

import lombok.*;

import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import javax.validation.constraints.Pattern;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegisterRequestDTO {

    @NotBlank(message = "Nome é obrigatório")
    @Size(max = 150)
    private String name;

    @NotBlank(message = "Email é obrigatório")
    @Email(message = "Email inválido")
    private String email;

    @NotBlank(message = "Senha é obrigatória")
    @Size(min = 6, message = "Senha deve ter no mínimo 6 caracteres")
    private String password;

    @NotBlank(message = "Role é obrigatória")
    @Pattern(regexp = "^(?i:prestador|consumidor)$", message = "Role deve ser 'prestador' ou 'consumidor'")
    private String role;

    private String categoria;

    // Onde o cliente mora (ex.: "TAGUATINGA_NORTE"). Obrigatório para clientes; prestadores
    // escolhem onde atendem depois, ao completar o cadastro.
    private String regiao;
}
