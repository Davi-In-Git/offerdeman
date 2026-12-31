package com.offerdeman.service;

import com.offerdeman.dto.ReviewRequestDTO;
import com.offerdeman.dto.ReviewResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Review;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final PrestadorRepository prestadorRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final NotificationService notificationService;
    private final FiltroOfensasService filtroOfensasService;

    @Transactional(readOnly = true)
    public List<ReviewResponseDTO> listarPorPrestador(UUID prestadorId) {
        Prestador prestador = prestadorRepository.findById(prestadorId)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", prestadorId));

        return reviewRepository.findByPrestadorOrderByCreatedAtDesc(prestador).stream()
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    /**
     * O cliente avalia um serviço que contratou e que o profissional marcou como concluído.
     * Só o cliente do agendamento escreve a avaliação, e só uma vez por serviço.
     */
    @Transactional
    public ReviewResponseDTO criar(UUID prestadorId, ReviewRequestDTO dto, User cliente) {
        if (dto.getAgendamentoId() == null) {
            throw new BusinessException("Informe qual serviço você está avaliando");
        }
        if (dto.getRating() == null || dto.getRating() < 1 || dto.getRating() > 5) {
            throw new BusinessException("A nota deve ser de 1 a 5 estrelas");
        }

        Agendamento agendamento = agendamentoRepository.findById(dto.getAgendamentoId())
            .orElseThrow(() -> new ResourceNotFoundException("Agendamento", "id", dto.getAgendamentoId()));

        if (!agendamento.getCliente().getId().equals(cliente.getId())) {
            throw new BusinessException("Você só pode avaliar serviços que você contratou");
        }
        if (!agendamento.getPrestador().getId().equals(prestadorId)) {
            throw new BusinessException("Este serviço não é deste profissional");
        }
        // Agendamentos antigos (de antes da trava em AgendamentoService.criar) não podem virar auto-avaliação
        if (agendamento.getPrestador().getUsuario().getId().equals(cliente.getId())) {
            throw new BusinessException("Você não pode avaliar o seu próprio serviço");
        }
        if (agendamento.getStatus() != Agendamento.Status.CONCLUIDO) {
            throw new BusinessException("Você poderá avaliar depois que o profissional concluir o serviço");
        }
        if (reviewRepository.existsByAgendamento(agendamento)) {
            throw new BusinessException("Você já avaliou este serviço");
        }

        String comentario = dto.getComment() == null ? null : dto.getComment().trim();
        if (comentario != null && comentario.isEmpty()) comentario = null;
        if (comentario != null) filtroOfensasService.validarTextoPublico(comentario);

        Review review = reviewRepository.save(Review.builder()
            .prestador(agendamento.getPrestador())
            .cliente(cliente)
            .agendamento(agendamento)
            .rating(dto.getRating())
            .comment(comentario)
            .build());

        notificationService.criar(agendamento.getPrestador().getUsuario(), "AGENDAMENTO",
            cliente.getName() + " avaliou seu serviço com " + dto.getRating()
                + (dto.getRating() == 1 ? " estrela." : " estrelas."),
            "/pages/prestador-detalhe.html?id=" + agendamento.getPrestador().getId());

        return toResponseDTO(review);
    }

    private ReviewResponseDTO toResponseDTO(Review r) {
        return ReviewResponseDTO.builder()
            .id(r.getId())
            .clienteNome(r.getCliente().getName())
            .rating(r.getRating())
            .comment(r.getComment())
            .createdAt(r.getCreatedAt())
            .verificada(r.getAgendamento() != null)
            .build();
    }
}
