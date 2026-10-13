package com.offerdeman.dto;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PropostaResponseDTO {

    private UUID id;
    private UUID pedidoId;
    private UUID prestadorId;
    private String prestadorNome;
    private String fotoPerfil;
    private BigDecimal valor;
    private Integer prazoHoras;
    private String mensagem;
    private Double notaMedia;
    private Integer totalAvaliacoes;
    private String areasResumo;
    private String status;
    private LocalDateTime createdAt;
}
