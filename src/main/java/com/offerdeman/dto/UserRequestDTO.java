package com.offerdeman.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserRequestDTO {

    private String name;

    private String email;

    private String password;

    private String fotoPerfil;

    private String cep;

    // Onde o cliente mora (ex.: "TAGUATINGA_NORTE")
    private String regiao;

    private String role;

    private String categoria;
}
