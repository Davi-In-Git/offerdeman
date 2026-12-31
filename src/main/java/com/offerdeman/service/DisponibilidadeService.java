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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DisponibilidadeService {

    public static final int DURACAO_SLOT_MINUTOS = 60;
    // Limite de faixas de horário por profissional (7 dias x várias faixas já cabe com folga)
    static final int MAXIMO_FAIXAS = 50;

    private final DisponibilidadePrestadorRepository disponibilidadeRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final PrestadorRepository prestadorRepository;

    /**
     * Horários de início dos atendimentos (de 1 em 1 hora) que cabem inteiros na faixa [inicio, fim].
     * A conta é feita em minutos do dia (0 a 1439), e não com LocalTime: LocalTime "dá a volta" depois da
     * meia-noite (23:00 + 1 h = 00:00, que parece anterior a 23:30) e isso já fez o laço nunca terminar.
     */
    public static List<LocalTime> iniciosDeAtendimento(LocalTime inicio, LocalTime fim) {
        List<LocalTime> inicios = new ArrayList<>();
        if (inicio == null || fim == null) return inicios;
        int minutoInicio = inicio.toSecondOfDay() / 60;
        int minutoFim = fim.toSecondOfDay() / 60;
        for (int m = minutoInicio; m + DURACAO_SLOT_MINUTOS <= minutoFim; m += DURACAO_SLOT_MINUTOS) {
            inicios.add(LocalTime.ofSecondOfDay(m * 60L));
        }
        return inicios;
    }

    @Transactional(readOnly = true)
    public List<SlotDisponivelDTO> listarSlotsLivres(UUID prestadorId, LocalDate data) {
        Prestador prestador = prestadorRepository.findById(prestadorId)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", prestadorId));

        // "Hoje" e "agora" no horário de Brasília (o servidor pode estar em outro fuso)
        LocalDateTime agora = AntiFuroRegras.agora();
        if (data.isBefore(agora.toLocalDate())) return List.of();

        List<DisponibilidadePrestador> doDia = disponibilidadeRepository
            .findByPrestadorOrderByDiaSemanaAscHoraInicioAsc(prestador).stream()
            .filter(d -> d.getDiaSemana().equals(data.getDayOfWeek().getValue()))
            .collect(Collectors.toList());

        if (doDia.isEmpty()) return List.of();

        Set<LocalTime> ocupados = agendamentoRepository
            .findByPrestadorAndDataAndStatusNot(prestador, data, Agendamento.Status.CANCELADO).stream()
            .map(Agendamento::getHoraInicio)
            .collect(Collectors.toSet());

        boolean hoje = data.equals(agora.toLocalDate());
        List<SlotDisponivelDTO> slots = new ArrayList<>();
        for (DisponibilidadePrestador d : doDia) {
            for (LocalTime inicio : iniciosDeAtendimento(d.getHoraInicio(), d.getHoraFim())) {
                if (ocupados.contains(inicio)) continue;
                if (hoje && !inicio.isAfter(agora.toLocalTime())) continue;
                slots.add(SlotDisponivelDTO.builder()
                    .horaInicio(inicio)
                    .horaFim(inicio.plusMinutes(DURACAO_SLOT_MINUTOS))
                    .build());
            }
        }
        return slots;
    }

    @Transactional(readOnly = true)
    public DiaDisponivelDTO listarDiasDisponiveis(UUID prestadorId, int mes, int ano) {
        if (mes < 1 || mes > 12) {
            throw new BusinessException("Mês inválido (use 1 a 12)");
        }
        LocalDateTime agora = AntiFuroRegras.agora();
        LocalDate hoje = agora.toLocalDate();
        if (ano < hoje.getYear() - 1 || ano > hoje.getYear() + 2) {
            throw new BusinessException("Ano inválido");
        }

        Prestador prestador = prestadorRepository.findById(prestadorId)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", prestadorId));

        YearMonth yearMonth = YearMonth.of(ano, mes);
        LocalDate inicio = yearMonth.atDay(1);
        LocalDate fim = yearMonth.atEndOfMonth();

        Map<Integer, List<DisponibilidadePrestador>> porDiaSemana = disponibilidadeRepository
            .findByPrestadorOrderByDiaSemanaAscHoraInicioAsc(prestador).stream()
            .collect(Collectors.groupingBy(DisponibilidadePrestador::getDiaSemana));

        // Horários já reservados em cada dia do mês
        Map<LocalDate, Set<LocalTime>> reservadosPorDia = agendamentoRepository
            .findByPrestadorAndDataBetweenAndStatusNot(prestador, inicio, fim, Agendamento.Status.CANCELADO).stream()
            .collect(Collectors.groupingBy(Agendamento::getData,
                Collectors.mapping(Agendamento::getHoraInicio, Collectors.toSet())));

        List<DiaDisponivelDTO.DiaInfo> dias = new ArrayList<>();
        for (LocalDate data = inicio; !data.isAfter(fim); data = data.plusDays(1)) {
            if (data.isBefore(hoje)) continue;
            List<DisponibilidadePrestador> faixasDoDia = porDiaSemana.getOrDefault(data.getDayOfWeek().getValue(), List.of());
            if (faixasDoDia.isEmpty()) continue;

            Set<LocalTime> reservados = reservadosPorDia.getOrDefault(data, Set.of());
            boolean ehHoje = data.equals(hoje);
            int slotsLivres = 0;
            for (DisponibilidadePrestador d : faixasDoDia) {
                for (LocalTime h : iniciosDeAtendimento(d.getHoraInicio(), d.getHoraFim())) {
                    if (reservados.contains(h)) continue;
                    if (ehHoje && !h.isAfter(agora.toLocalTime())) continue;
                    slotsLivres++;
                }
            }

            if (slotsLivres > 0) {
                dias.add(DiaDisponivelDTO.DiaInfo.builder()
                    .dia(data.getDayOfMonth())
                    .data(data)
                    .totalSlots(slotsLivres)
                    .temAgendamento(!reservados.isEmpty())
                    .build());
            }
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

        if (disponibilidades == null) {
            throw new BusinessException("Envie a lista de horários");
        }
        if (disponibilidades.size() > MAXIMO_FAIXAS) {
            throw new BusinessException("Muitos horários: use no máximo " + MAXIMO_FAIXAS + " faixas na semana");
        }
        for (DisponibilidadeRequestDTO d : disponibilidades) {
            if (d == null || d.getDiaSemana() == null || d.getDiaSemana() < 1 || d.getDiaSemana() > 7) {
                throw new BusinessException("Dia da semana inválido (use 1 a 7)");
            }
            if (d.getHoraInicio() == null || d.getHoraFim() == null || !d.getHoraInicio().isBefore(d.getHoraFim())) {
                throw new BusinessException("Horário inválido: a hora de início deve ser anterior à hora de fim");
            }
            if (iniciosDeAtendimento(d.getHoraInicio(), d.getHoraFim()).isEmpty()) {
                throw new BusinessException("Cada horário precisa ter pelo menos 1 hora, que é a duração de um atendimento");
            }
        }

        List<DisponibilidadeRequestDTO> ordenadas = new ArrayList<>(disponibilidades);
        ordenadas.sort(Comparator.comparing(DisponibilidadeRequestDTO::getDiaSemana)
            .thenComparing(DisponibilidadeRequestDTO::getHoraInicio));
        for (int i = 1; i < ordenadas.size(); i++) {
            DisponibilidadeRequestDTO anterior = ordenadas.get(i - 1);
            DisponibilidadeRequestDTO atual = ordenadas.get(i);
            if (anterior.getDiaSemana().equals(atual.getDiaSemana())
                    && anterior.getHoraFim().isAfter(atual.getHoraInicio())) {
                throw new BusinessException("Os horários de um mesmo dia não podem se sobrepor");
            }
        }

        disponibilidadeRepository.deleteByPrestador(prestador);
        for (DisponibilidadeRequestDTO d : ordenadas) {
            disponibilidadeRepository.save(DisponibilidadePrestador.builder()
                .prestador(prestador)
                .diaSemana(d.getDiaSemana())
                .horaInicio(d.getHoraInicio())
                .horaFim(d.getHoraFim())
                .build());
        }

        return ordenadas;
    }
}
