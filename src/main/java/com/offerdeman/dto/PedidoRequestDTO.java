package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PedidoRequestDTO {

    @Size(max = 40, message = "Categoria inválida")
    private String categoria;

    @Size(max = 2000, message = "Descrição deve ter no máximo 2000 caracteres")
    private String descricao;

    // Não é aceito em PUT /api/pedidos/{id}: o valor do pedido vem da proposta aceita (PedidoService.atualizar).
    private BigDecimal valor;

    @Size(max = 20, message = "Status inválido")
    private String status;
}
