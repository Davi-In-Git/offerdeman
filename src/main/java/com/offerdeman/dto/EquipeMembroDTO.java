package com.offerdeman.dto;

import lombok.*;

import java.time.LocalDate;
import java.util.UUID;

/** Um cartão da página "Minha equipe": um profissional salvo pelo cliente. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipeMembroDTO {

    private UUID prestadorId;
    private String nome;
    private String nomeCurto;      // "Ana S."
    private String fotoPerfil;
    private String categoria;
    private String categoriaLabel;
    private String categoriaIcone;
    private LocalDate ultimoServico; // último serviço concluído com o cliente (null = nenhum ainda)

    // Por que não dá para agendar de novo: INATIVO, FORA_DO_LOCAL (ou null = pode agendar)
    private String aviso;
    private String avisoTexto;
}
