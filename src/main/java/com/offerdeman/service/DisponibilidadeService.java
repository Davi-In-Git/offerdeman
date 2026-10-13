package com.offerdeman.service;

import com.offerdeman.dto.DiaDisponivelDTO;
import com.offerdeman.dto.DisponibilidadeRequestDTO;
import com.offerdeman.dto.SlotDisponivelDTO;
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
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DisponibilidadeService {

    public static final int DURACAO_SLOT_MINUTOS = 60;

    private final DisponibilidadePrestadorRepository disponibilidadeRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final PrestadorRepository prestadorRepository;

    @Transactional(readOnly = true)
    public List<SlotDisponivelDTO> listarSlotsLivres(UUID prestadorId, LocalDate data) {
        Prestador prestador = prestadorRepository.findById(prestadorId)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", prestadorId));

        if (data.isBefore(LocalDate.now())) return List.of();

        List<DisponibilidadePrestador> doDia = disponibilidadeRepository
            .findByPrestadorOrderByDiaSemanaAscHoraInicioAsc(prestador).stream()
            .filter(d -> d.getDiaSemana().equals(data.getDayOfWeek().getValue()))
            .collect(Collectors.toList());

        if (doDia.isEmpty()) return List.of();

        List<Agendamento> agendados = agendamentoRepository
            .findByPrestadorAndDataAndStatusNot(prestador, data, Agendamento.Status.CANCELADO);

        List<SlotDisponivelDTO> slots = new ArrayList<>();
        for (DisponibilidadePrestador d : doDia) {
            LocalTime h = d.getHoraInicio();
            while (h.plusMinutes(DURACAO_SLOT_MINUTOS).compareTo(d.getHoraFim()) <= 0) {
                LocalTime inicio = h;
                LocalTime fim = h.plusMinutes(DURACAO_SLOT_MINUTOS);
                boolean ocupado = agendados.stream().anyMatch(a -> a.getHoraInicio().equals(inicio));
                if (!ocupado) {
                    slots.add(SlotDisponivelDTO.builder().horaInicio(inicio).horaFim(fim).build());
                }
                h = fim;
            }
        }

        if (data.equals(LocalDate.now())) {
            LocalTime agora = LocalTime.now();
            slots.removeIf(s -> !s.getHoraInicio().isAfter(agora));
        }

        return slots;
    }

    @Transactional(readOnly = true)
    public DiaDisponivelDTO listarDiasDisponiveis(UUID prestadorId, int mes, int ano) {
        Prestador prestador = prestadorRepository.findById(prestadorId)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", prestadorId));

        YearMonth yearMonth = YearMonth.of(ano, mes);
        LocalDate inicio = yearMonth.atDay(1);
        LocalDate fim = yearMonth.atEndOfMonth();

        List<DisponibilidadePrestador> disponibilidades = disponibilidadeRepository
            .findByPrestadorOrderByDiaSemanaAscHoraInicioAsc(prestador);

        Map<Integer, List<DisponibilidadePrestador>> porDiaSemana = disponibilidades.stream()
            .collect(Collectors.groupingBy(DisponibilidadePrestador::getDiaSemana));

        List<Agendamento> agendamentosNoMes = agendamentoRepository
            .findByPrestadorAndDataBetweenAndStatusNot(prestador, inicio, fim, Agendamento.Status.CANCELADO);

        Map<LocalDate, Long> agendamentosPorDia = agendamentosNoMes.stream()
            .collect(Collectors.groupingBy(Agendamento::getData, Collectors.counting()));

        List<DiaDisponivelDTO.DiaInfo> dias = new ArrayList<>();
        LocalDate data = inicio;
        while (!data.isAfter(fim)) {
            int diaSemana = data.getDayOfWeek().getValue();
            List<DisponibilidadePrestador> faixasDoDia = porDiaSemana.getOrDefault(diaSemana, List.of());

            if (!faixasDoDia.isEmpty()) {
                int totalSlots = 0;
                for (DisponibilidadePrestador d : faixasDoDia) {
                    LocalTime h = d.getHoraInicio();
                    while (h.plusMinutes(DURACAO_SLOT_MINUTOS).compareTo(d.getHoraFim()) <= 0) {
                        totalSlots++;
                        h = h.plusMinutes(DURACAO_SLOT_MINUTOS);
                    }
                }

                long agendados = agendamentosPorDia.getOrDefault(data, 0L);
                int slotsLivres = (int) (totalSlots - agendados);

                boolean hoje = data.equals(LocalDate.now());
                if (hoje) {
                    LocalTime agora = LocalTime.now();
                    slotsLivres = (int) faixasDoDia.stream()
                        .filter(d -> {
                            LocalTime h = d.getHoraInicio();
                            int livres = 0;
                            while (h.plusMinutes(DURACAO_SLOT_MINUTOS).compareTo(d.getHoraFim()) <= 0) {
                                if (h.isAfter(agora)) livres++;
                                h = h.plusMinutes(DURACAO_SLOT_MINUTOS);
                            }
                            return livres > 0;
                        })
                        .count();
                }

                if (slotsLivres > 0 && !data.isBefore(LocalDate.now())) {
                    dias.add(DiaDisponivelDTO.DiaInfo.builder()
                        .dia(data.getDayOfMonth())
                        .data(data)
                        .totalSlots(slotsLivres)
                        .temAgendamento(agendados > 0)
                        .build());
                }
            }
            data = data.plusDays(1);
        }

        return DiaDisponivelDTO.builder()
            .mes(mes)
            .ano(ano)
            .dias(dias)
            .build();
    }

    @Transactional(readOnly = true)
    public List<DisponibilidadeRequestDTO> listarDoPrestador(User user) {
        Prestador prestador = prestadorRepository.findByUsuario(user)
            .orElseThrow(() -> new BusinessException("Você não é um prestador de serviços"));
        return disponibilidadeRepository.findByPrestadorOrderByDiaSemanaAscHoraInicioAsc(prestador).stream()
            .map(d -> DisponibilidadeRequestDTO.builder()
                .diaSemana(d.getDiaSemana())
                .horaInicio(d.getHoraInicio())
                .horaFim(d.getHoraFim())
                .build())
            .collect(Collectors.toList());
    }

    @Transactional
    public List<DisponibilidadeRequestDTO> configurar(User user, List<DisponibilidadeRequestDTO> disponibilidades) {
        Prestador prestador = prestadorRepository.findByUsuario(user)
            .orElseThrow(() -> new BusinessException("Você não é um prestador de serviços"));

        for (DisponibilidadeRequestDTO d : disponibilidades) {
            if (d.getDiaSemana() == null || d.getDiaSemana() < 1 || d.getDiaSemana() > 7) {
                throw new BusinessException("Dia da semana inválido (use 1 a 7)");
            }
            if (d.getHoraInicio() == null || d.getHoraFim() == null || !d.getHoraInicio().isBefore(d.getHoraFim())) {
                throw new BusinessException("Horário inválido: a hora de início deve ser anterior à hora de fim");
            }
        }

        disponibilidadeRepository.deleteByPrestador(prestador);
        for (DisponibilidadeRequestDTO d : disponibilidades) {
            disponibilidadeRepository.save(DisponibilidadePrestador.builder()
                .prestador(prestador)
                .diaSemana(d.getDiaSemana())
                .horaInicio(d.getHoraInicio())
                .horaFim(d.getHoraFim())
                .build());
        }

        return disponibilidades;
    }
}
