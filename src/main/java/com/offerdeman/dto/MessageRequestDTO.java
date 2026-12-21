package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class MessageRequestDTO {
    @NotBlank(message = "Conteúdo da mensagem é obrigatório")
    @Size(max = 2000, message = "A mensagem deve ter no máximo 2000 caracteres")
    private String content;
}
