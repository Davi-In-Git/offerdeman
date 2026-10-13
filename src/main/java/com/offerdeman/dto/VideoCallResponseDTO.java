package com.offerdeman.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VideoCallResponseDTO {

    private UUID id;
    private String roomId;
    private String url;
    private UUID agendamentoId;
    private String agendamentoData;
    private String createdBy;
    private String createdByName;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime encerradaEm;
}
