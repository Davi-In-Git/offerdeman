package com.offerdeman.dto;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Uma linha do "Histórico" de "Minha equipe": um serviço concluído (agendamento ou pedido). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HistoricoServicoDTO {

    private String tipo;            // AGENDAMENTO ou PEDIDO
    private UUID id;
    private LocalDate data;
    private UUID prestadorId;
    private String prestadorNome;
    private String categoriaLabel;
    private BigDecimal valor;       // valor combinado (null = não informado)
    private Integer nota;           // nota que o cliente deu (null = não avaliou)
    private boolean podeAvaliar;    // agendamento concluído ainda sem avaliação
    private boolean naEquipe;       // o profissional já está salvo na equipe
}
