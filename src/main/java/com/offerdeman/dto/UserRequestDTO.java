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

    private String role;

    private String categoria;
}
