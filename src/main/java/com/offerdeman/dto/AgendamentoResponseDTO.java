package com.offerdeman.dto;

import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AgendamentoResponseDTO {

    private UUID id;
    private UUID prestadorId;
    private String prestadorNome;
    // serviço do profissional (DIARISTA...), para o "procurar outros profissionais"
    private String categoria;
    // o mesmo serviço, escrito para a tela ("Diarista")
    private String servico;
    private UUID clienteId;
    private String clienteNome;
    // região onde o cliente mora (a mesma que já vai no lembrete da véspera); nunca o endereço
    private String clienteRegiao;
    private LocalDate data;
    private LocalTime horaInicio;
    private LocalTime horaFim;
    private String status;
    // já existe avaliação do cliente para este serviço?
    private boolean avaliado;

    // ---- Anti-furo ----
    // o site já mandou o lembrete da véspera (aparecem os botões "Confirmo" / "Preciso remarcar")
    private boolean lembreteEnviado;
    private boolean confirmadoPrestador;
    private boolean confirmadoCliente;
    // às 21 h da véspera o profissional ainda não tinha confirmado (o cliente é avisado)
    private boolean semConfirmacaoDoPrestador;
    // "Estou a caminho": previsão em minutos e o horário estimado de chegada
    private LocalDateTime avisoCaminhoEm;
    private Integer previsaoChegadaMin;
    private LocalTime chegadaPrevista;
    // já passou o tempo de tolerância e dá para registrar que a outra parte não compareceu
    private boolean faltaLiberada;
    // null = sem registro; false = faltou
    private Boolean prestadorCompareceu;
    private Boolean clienteCompareceu;
    // histórico do cliente ("Compareceu a 5 de 5 serviços"), visível ao profissional
    private long clienteServicosComparecidos;
    private long clienteServicosRegistrados;

    // valor combinado informado pelo profissional ao concluir (null = não informado)
    private java.math.BigDecimal valorCombinado;
}
