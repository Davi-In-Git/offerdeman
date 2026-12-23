package com.offerdeman.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthResponseDTO {

    private String token;
    private UUID id;
    private String name;
    private String email;
    private String role;
    private String fotoPerfil;
    private String cep;
    private String regiao;
    private String regiaoLabel;
    // Calculados pelo servidor (CadastroService): a tela usa para o aviso e para travar botões
    private boolean cadastroCompleto;
    private List<String> pendencias;
}
