package com.offerdeman.service;

import com.offerdeman.dto.AgendamentoRequestDTO;
import com.offerdeman.dto.AgendamentoResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.DisponibilidadePrestador;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.DisponibilidadePrestadorRepository;
import com.offerdeman.repository.PrestadorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AgendamentoService {

    private static final int DURACAO_SLOT_MINUTOS = 60;

    private final AgendamentoRepository agendamentoRepository;
    private final PrestadorRepository prestadorRepository;
    private final DisponibilidadePrestadorRepository disponibilidadeRepository;
    private final NotificationService notificationService;

    @Transactional
    public AgendamentoResponseDTO criar(AgendamentoRequestDTO dto, User cliente) {
        if (dto.getPrestadorId() == null) {
            throw new BusinessException("Informe o prestador");
        }
        Prestador prestador = prestadorRepository.findByIdWithLock(dto.getPrestadorId())
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", dto.getPrestadorId()));

        validarSlot(prestador, dto.getData(), dto.getHoraInicio(), null);

        Agendamento agendamento = Agendamento.builder()
            .prestador(prestador)
            .cliente(cliente)
            .data(dto.getData())
            .horaInicio(dto.getHoraInicio())
            .horaFim(dto.getHoraInicio().plusMinutes(DURACAO_SLOT_MINUTOS))
            .status(Agendamento.Status.PENDENTE)
            .build();

        AgendamentoResponseDTO responseDTO = toResponseDTO(agendamentoRepository.save(agendamento));

        notificationService.criar(prestador.getUsuario(), "AGENDAMENTO",
            cliente.getName() + " agendou " + dto.getData() + " às " + dto.getHoraInicio() + " com você.",
            "/pages/agendamentos.html");

        return responseDTO;
    }

    @Transactional
    public AgendamentoResponseDTO atualizar(UUID id, AgendamentoRequestDTO dto, User user) {
        Agendamento agendamento = findAgendamento(id);
        verificarParticipante(agendamento, user);

        if (dto.getData() != null && dto.getHoraInicio() != null) {
            Prestador prestador = prestadorRepository.findByIdWithLock(agendamento.getPrestador().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", agendamento.getPrestador().getId()));
            validarSlot(prestador, dto.getData(), dto.getHoraInicio(), id);
            agendamento.setData(dto.getData());
            agendamento.setHoraInicio(dto.getHoraInicio());
            agendamento.setHoraFim(dto.getHoraInicio().plusMinutes(DURACAO_SLOT_MINUTOS));
        }

        if (dto.getStatus() != null) {
            Agendamento.Status statusAnterior = agendamento.getStatus();
            Agendamento.Status novoStatus = parseStatus(dto.getStatus());
            agendamento.setStatus(novoStatus);

            if (novoStatus != statusAnterior) {
                if (novoStatus == Agendamento.Status.CONFIRMADO) {
                    notificationService.criar(agendamento.getCliente(), "AGENDAMENTO",
                        "Seu agendamento com " + agendamento.getPrestador().getUsuario().getName()
                            + " (" + agendamento.getData() + " às " + agendamento.getHoraInicio() + ") foi confirmado!",
                        "/pages/agendamentos.html");
                } else if (novoStatus == Agendamento.Status.CANCELADO) {
                    User outraParte = user.getId().equals(agendamento.getCliente().getId())
                        ? agendamento.getPrestador().getUsuario()
                        : agendamento.getCliente();
                    notificationService.criar(outraParte, "AGENDAMENTO",
                        "O agendamento de " + agendamento.getData() + " às " + agendamento.getHoraInicio()
                            + " foi cancelado.",
                        "/pages/agendamentos.html");
                }
            }
        }

        return toResponseDTO(agendamentoRepository.save(agendamento));
    }

    @Transactional
    public void cancelar(UUID id, User user) {
        Agendamento agendamento = findAgendamento(id);
        verificarParticipante(agendamento, user);
        agendamento.setStatus(Agendamento.Status.CANCELADO);
        agendamentoRepository.save(agendamento);
    }

    @Transactional(readOnly = true)
    public List<AgendamentoResponseDTO> listarMeus(User user) {
        if (user.getRole() == User.Role.PRESTADOR) {
            return prestadorRepository.findByUsuario(user)
                .map(agendamentoRepository::findByPrestadorOrderByDataAscHoraInicioAsc)
                .orElse(List.of())
                .stream()
                .map(this::toResponseDTO)
                .collect(Collectors.toList());
        }
        return agendamentoRepository.findByClienteOrderByDataAscHoraInicioAsc(user).stream()
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    private void validarSlot(Prestador prestador, LocalDate data, LocalTime horaInicio, UUID ignorarId) {
        if (data == null || horaInicio == null) {
            throw new BusinessException("Data e hora são obrigatórias");
        }
        if (data.isBefore(LocalDate.now())) {
            throw new BusinessException("Não é possível agendar em uma data passada");
        }
        if (data.equals(LocalDate.now()) && !horaInicio.isAfter(LocalTime.now())) {
            throw new BusinessException("Não é possível agendar em um horário que já passou");
        }

        LocalTime fim = horaInicio.plusMinutes(DURACAO_SLOT_MINUTOS);
        boolean dentroDaDisponibilidade = disponibilidadeRepository
            .findByPrestadorOrderByDiaSemanaAscHoraInicioAsc(prestador).stream()
            .anyMatch(d -> d.getDiaSemana().equals(data.getDayOfWeek().getValue())
                && !horaInicio.isBefore(d.getHoraInicio())
                && fim.compareTo(d.getHoraFim()) <= 0);

        if (!dentroDaDisponibilidade) {
            throw new BusinessException("O prestador não está disponível nesse horário");
        }

        boolean conflito = agendamentoRepository
            .findByPrestadorAndDataAndStatusNot(prestador, data, Agendamento.Status.CANCELADO).stream()
            .anyMatch(a -> a.getHoraInicio().equals(horaInicio)
                && (ignorarId == null || !a.getId().equals(ignorarId)));

        if (conflito) {
            throw new BusinessException("Esse horário já está reservado");
        }
    }

    private Agendamento findAgendamento(UUID id) {
        return agendamentoRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Agendamento", "id", id));
    }

    private void verificarParticipante(Agendamento agendamento, User user) {
        boolean isPrestador = agendamento.getPrestador().getUsuario().getId().equals(user.getId());
        boolean isCliente = agendamento.getCliente().getId().equals(user.getId());
        if (!isPrestador && !isCliente) {
            throw new BusinessException("Você não tem permissão para alterar este agendamento");
        }
    }

    private Agendamento.Status parseStatus(String value) {
        try {
            return Agendamento.Status.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Status inválido: " + value);
        }
    }

    private AgendamentoResponseDTO toResponseDTO(Agendamento a) {
        return AgendamentoResponseDTO.builder()
            .id(a.getId())
            .prestadorId(a.getPrestador().getId())
            .prestadorNome(a.getPrestador().getUsuario().getName())
            .clienteId(a.getCliente().getId())
            .clienteNome(a.getCliente().getName())
            .data(a.getData())
            .horaInicio(a.getHoraInicio())
            .horaFim(a.getHoraFim())
            .status(a.getStatus().name())
            .build();
    }
}
