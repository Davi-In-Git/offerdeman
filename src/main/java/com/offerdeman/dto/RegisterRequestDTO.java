package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegisterRequestDTO {

    @NotBlank(message = "Nome é obrigatório")
    @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
    private String name;

    // A coluna users.email tem 100 caracteres: sem esse limite, um e-mail maior virava erro 500
    @NotBlank(message = "Email é obrigatório")
    @Email(message = "Email inválido")
    @Size(max = 100, message = "Email deve ter no máximo 100 caracteres")
    private String email;

    @NotBlank(message = "Senha é obrigatória")
    @Size(min = 6, max = 72, message = "Senha deve ter entre 6 e 72 caracteres")
    private String password;

    @NotBlank(message = "Role é obrigatória")
    @Pattern(regexp = "^(?i:prestador|consumidor)$", message = "Role deve ser 'prestador' ou 'consumidor'")
    private String role;

    @Size(max = 40, message = "Categoria inválida")
    private String categoria;

    // Onde o cliente mora (ex.: "TAGUATINGA_NORTE"). Obrigatório para clientes; prestadores
    // escolhem onde atendem depois, ao completar o cadastro.
    @Size(max = 60, message = "Local inválido")
    private String regiao;
}
