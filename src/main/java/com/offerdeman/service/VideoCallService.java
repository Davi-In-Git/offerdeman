package com.offerdeman.service;

import com.offerdeman.dto.VideoCallRequestDTO;
import com.offerdeman.dto.VideoCallResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.model.VideoCall;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.VideoCallRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class VideoCallService {

    private static final String JITSI_BASE = "https://meet.jit.si/offerdeman-";

    private final VideoCallRepository videoCallRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final CadastroService cadastroService;

    @Transactional
    public VideoCallResponseDTO criar(UUID agendamentoId, User user) {
        Agendamento agendamento = agendamentoRepository.findById(agendamentoId)
            .orElseThrow(() -> new ResourceNotFoundException("Agendamento", "id", agendamentoId));

        if (!isParticipante(agendamento, user)) {
            throw new BusinessException("Você não participa deste agendamento");
        }
        // A tela só mostra o botão no CONFIRMADO; a API aceitava também pendente e concluído
        if (agendamento.getStatus() != Agendamento.Status.CONFIRMADO) {
            throw new BusinessException("A chamada de vídeo só abre em um agendamento confirmado");
        }
        cadastroService.exigirCompleto(user);

        return videoCallRepository.findFirstByAgendamentoAndStatusOrderByCreatedAtDesc(agendamento, VideoCall.Status.ATIVA)
            .map(this::toResponseDTO)
            .orElseGet(() -> {
                VideoCall call = VideoCall.builder()
                    .agendamento(agendamento)
                    .createdBy(user)
                    .roomId(UUID.randomUUID().toString())
                    .status(VideoCall.Status.ATIVA)
                    .build();
                return toResponseDTO(videoCallRepository.save(call));
            });
    }

    @Transactional(readOnly = true)
    public VideoCallResponseDTO buscarPorAgendamento(UUID agendamentoId, User user) {
        Agendamento agendamento = agendamentoRepository.findById(agendamentoId)
            .orElseThrow(() -> new ResourceNotFoundException("Agendamento", "id", agendamentoId));
        if (!isParticipante(agendamento, user)) {
            throw new BusinessException("Você não participa deste agendamento");
        }
        return videoCallRepository.findFirstByAgendamentoAndStatusOrderByCreatedAtDesc(agendamento, VideoCall.Status.ATIVA)
            .map(this::toResponseDTO)
            .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<VideoCallResponseDTO> listarMinhas(User user) {
        return videoCallRepository.findByCreatedByOrderByCreatedAtDesc(user).stream()
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    @Transactional
    public VideoCallResponseDTO encerrar(String roomId, User user) {
        VideoCall call = videoCallRepository.findByRoomId(roomId)
            .orElseThrow(() -> new ResourceNotFoundException("VideoCall", "roomId", roomId));
        if (!call.getCreatedBy().getId().equals(user.getId())
            && !isParticipante(call.getAgendamento(), user)) {
            throw new BusinessException("Você não participa desta chamada");
        }
        if (call.getStatus() == VideoCall.Status.ATIVA) {
            call.setStatus(VideoCall.Status.ENCERRADA);
            call.setEncerradaEm(LocalDateTime.now());
        }
        return toResponseDTO(call);
    }

    private boolean isParticipante(Agendamento agendamento, User user) {
        if (agendamento == null) return false;
        boolean ehCliente = agendamento.getCliente().getId().equals(user.getId());
        Prestador prestador = agendamento.getPrestador();
        boolean ehPrestador = prestador != null && prestador.getUsuario().getId().equals(user.getId());
        return ehCliente || ehPrestador;
    }

    private VideoCallResponseDTO toResponseDTO(VideoCall call) {
        Agendamento agendamento = call.getAgendamento();
        return VideoCallResponseDTO.builder()
            .id(call.getId())
            .roomId(call.getRoomId())
            .url(JITSI_BASE + call.getRoomId())
            .agendamentoId(agendamento != null ? agendamento.getId() : null)
            .agendamentoData(agendamento != null ? agendamento.getData().toString() : null)
            .createdBy(call.getCreatedBy().getId().toString())
            .createdByName(call.getCreatedBy().getName())
            .status(call.getStatus().name())
            .createdAt(call.getCreatedAt())
            .encerradaEm(call.getEncerradaEm())
            .build();
    }
}
