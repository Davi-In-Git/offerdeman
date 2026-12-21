package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserRequestDTO {

    @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
    private String name;

    // Trocar e-mail ou senha exige senhaAtual (UserService.update)
    @Email(message = "Email inválido")
    @Size(max = 100, message = "Email deve ter no máximo 100 caracteres")
    private String email;

    @Size(min = 6, max = 72, message = "Senha deve ter entre 6 e 72 caracteres")
    private String password;

    @Size(max = 72, message = "Senha inválida")
    private String senhaAtual;

    // Só aceita o caminho devolvido por POST /api/upload (a foto entra em <img src> nas telas)
    @Pattern(regexp = "^(/uploads/[A-Za-z0-9._-]{1,200})?$", message = "Foto inválida: envie a imagem pelo upload")
    private String fotoPerfil;

    // A coluna tem 9 caracteres ("12345-678"): mais que isso virava erro 500 ao salvar
    @Size(max = 9, message = "CEP deve ter no máximo 9 caracteres")
    private String cep;

    // Onde o cliente mora (ex.: "TAGUATINGA_NORTE")
    @Size(max = 60, message = "Local inválido")
    private String regiao;

    @Size(max = 20, message = "Tipo de conta inválido")
    private String role;

    @Size(max = 40, message = "Categoria inválida")
    private String categoria;
}
