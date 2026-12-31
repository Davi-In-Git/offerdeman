package com.offerdeman.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

public final class SuporteDTOs {

    private SuporteDTOs() {}

    @Getter @Setter
    public static class CriarChamadoRequest {
        @NotBlank(message = "Selecione o tipo de problema")
        @Size(max = 50)
        private String tipo;

        @NotBlank(message = "Descreva o problema para a equipe analisar")
        @Size(min = 10, max = 1500, message = "A descrição deve ter entre 10 e 1500 caracteres")
        private String descricao;

        // Obrigatórios apenas quando enviado sem login (visitante ou conta suspensa)
        @Size(max = 150)
        private String nome;

        @Size(max = 120)
        private String email;
    }

    @Getter @Setter
    public static class EnviarMensagemRequest {
        @NotBlank(message = "Escreva uma mensagem")
        @Size(min = 1, max = 1500, message = "A mensagem pode ter no máximo 1500 caracteres")
        private String conteudo;
    }

    @Getter @Setter
    public static class AtualizarStatusRequest {
        @NotBlank(message = "Informe o novo status")
        @Size(max = 30)
        private String status;

        @Size(max = 1500)
        private String mensagemResposta;
    }

    @Getter @Setter
    public static class IniciarChatUsuarioRequest {
        @Size(max = 50)
        private String tipo;

        @NotBlank(message = "Escreva a mensagem inicial para o usuário")
        @Size(min = 2, max = 1500, message = "A mensagem deve ter entre 2 e 1500 caracteres")
        private String mensagem;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ChamadoItemDTO {
        private UUID id;
        private UUID usuarioId;
        private boolean usuarioSuspenso;
        private String nomeSolicitante;
        private String emailSolicitante;
        private String tipo;
        private String tipoLabel;
        private String descricao;
        private String status;
        private String statusLabel;
        private long totalMensagens;
        private String ultimaMensagem;
        private LocalDateTime ultimaAtualizacao;
        private String resolvidoPor;
        private LocalDateTime resolvidoEm;
        private LocalDateTime createdAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class MensagemItemDTO {
        private UUID id;
        private UUID chamadoId;
        private UUID autorId;
        private String autorNome;
        private boolean deAdmin;
        private String conteudo;
        private LocalDateTime enviadaEm;
    }
}
