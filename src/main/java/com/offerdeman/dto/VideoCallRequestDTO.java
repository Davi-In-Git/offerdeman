package com.offerdeman.dto;

import lombok.*;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VideoCallRequestDTO {

    private UUID agendamentoId;
}
