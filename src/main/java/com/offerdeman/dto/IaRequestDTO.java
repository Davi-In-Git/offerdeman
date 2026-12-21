package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.Size;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IaRequestDTO {

    // Os três textos vão dentro do pedido à IA paga: sem limite, alguém mandava megabytes por chamada.
    @Size(max = 40, message = "Categoria inválida")
    private String categoria;

    // Na tela do profissional é a lista de locais que ele atende, por isso cabe bastante texto
    @Size(max = 1500, message = "Lista de locais grande demais")
    private String regiao;

    @Size(max = 2000, message = "O texto deve ter no máximo 2000 caracteres")
    private String observacao;
}
