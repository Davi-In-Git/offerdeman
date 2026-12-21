package com.offerdeman.controller;

import com.offerdeman.dto.VideoCallRequestDTO;
import com.offerdeman.dto.VideoCallResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.VideoCallService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/video-calls")
@RequiredArgsConstructor
public class VideoCallController {

    private final VideoCallService videoCallService;

    @PostMapping
    public ResponseEntity<VideoCallResponseDTO> criar(@RequestBody @Valid VideoCallRequestDTO dto,
                                                      @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(videoCallService.criar(dto.getAgendamentoId(), authenticatedUser));
    }

    @GetMapping("/agendamento/{agendamentoId}")
    public ResponseEntity<VideoCallResponseDTO> buscarPorAgendamento(@PathVariable UUID agendamentoId,
                                                                     @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(videoCallService.buscarPorAgendamento(agendamentoId, authenticatedUser));
    }

    @GetMapping("/me")
    public ResponseEntity<List<VideoCallResponseDTO>> listarMinhas(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(videoCallService.listarMinhas(authenticatedUser));
    }

    @PutMapping("/{roomId}/encerrar")
    public ResponseEntity<VideoCallResponseDTO> encerrar(@PathVariable String roomId,
                                                         @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(videoCallService.encerrar(roomId, authenticatedUser));
    }
}
