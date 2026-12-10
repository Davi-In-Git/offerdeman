package com.offerdeman.dto;

import lombok.*;

import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserRequestDTO {

    @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
    private String name;

    private String email;

    private String password;

    // Só aceita o caminho devolvido por POST /api/upload (a foto entra em <img src> nas telas)
    @Pattern(regexp = "^(/uploads/[A-Za-z0-9._-]{1,200})?$", message = "Foto inválida: envie a imagem pelo upload")
    private String fotoPerfil;

    @Size(max = 20, message = "CEP deve ter no máximo 20 caracteres")
    private String cep;

    // Onde o cliente mora (ex.: "TAGUATINGA_NORTE")
    private String regiao;

    private String role;

    private String categoria;
}
