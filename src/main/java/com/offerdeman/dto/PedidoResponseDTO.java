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
public class PedidoResponseDTO {

    private UUID id;
    private UUID clienteId;
    private String clienteNome;
    private UUID prestadorId;
    private String prestadorNome;
    private String categoria;
    private String categoriaLabel;
    private String regiao;
    private String descricao;
    private String status;
    private BigDecimal valor;
    private LocalDateTime createdAt;
}
