package com.offerdeman.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminUpdateUserRequestDTO {

    @Size(max = 150)
    private String name;

    @Email(message = "Email inválido")
    @Size(max = 100)
    private String email;

    @Size(min = 6, max = 72, message = "Nova senha deve ter entre 6 e 72 caracteres")
    private String novaSenha;

    @Size(max = 60)
    private String regiao;

    @Size(max = 9)
    private String cep;

    private Boolean active;

    @Size(max = 40)
    private String categoria;

    private Boolean verificado;
    private Boolean prestadorAtivo;
}
