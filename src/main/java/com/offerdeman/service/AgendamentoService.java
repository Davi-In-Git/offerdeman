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
import com.offerdeman.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AgendamentoService {

    private static final int DURACAO_SLOT_MINUTOS = 60;
    // Quantos agendamentos em aberto um cliente pode ter com o mesmo profissional (evita lotar a agenda dele)
    static final int MAXIMO_RESERVAS_ABERTAS_POR_PROFISSIONAL = 3;
    private static final List<Agendamento.Status> STATUS_ABERTOS =
        List.of(Agendamento.Status.PENDENTE, Agendamento.Status.CONFIRMADO);
    // por quanto tempo o site continua pedindo a avaliação de um serviço concluído
    private static final int DIAS_PARA_AVALIAR = 14;

    private final AgendamentoRepository agendamentoRepository;
    private final ReviewRepository reviewRepository;
    private final PrestadorRepository prestadorRepository;
    private final DisponibilidadePrestadorRepository disponibilidadeRepository;
    private final NotificationService notificationService;
    private final CadastroService cadastroService;

    @Transactional
    public AgendamentoResponseDTO criar(AgendamentoRequestDTO dto, User cliente) {
        if (dto.getPrestadorId() == null) {
            throw new BusinessException("Informe o prestador");
        }
        Prestador prestador = prestadorRepository.findByIdWithLock(dto.getPrestadorId())
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", dto.getPrestadorId()));

        // Sem isso o profissional agendava consigo mesmo, concluía e se dava uma avaliação "verificada"
        if (prestador.getUsuario().getId().equals(cliente.getId())) {
            throw new BusinessException("Você não pode agendar um serviço com você mesmo");
        }
        // A mesma regra do chat e da equipe: quem contrata é a conta de cliente. (Um profissional agendando
        // com outro criava um agendamento que nem aparecia na agenda dele.)
        if (cliente.getRole() != User.Role.CONSUMIDOR) {
            throw new BusinessException("Apenas clientes podem agendar serviços");
        }
        cadastroService.exigirCompleto(cliente);
        cadastroService.exigirAtendendo(prestador);
        if (agendamentoRepository.countByClienteAndPrestadorAndStatusIn(cliente, prestador, STATUS_ABERTOS)
                >= MAXIMO_RESERVAS_ABERTAS_POR_PROFISSIONAL) {
            throw new BusinessException("Você já tem " + MAXIMO_RESERVAS_ABERTAS_POR_PROFISSIONAL
                + " agendamentos em aberto com este profissional. Conclua ou cancele um antes de marcar outro.");
        }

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
            "Novo serviço agendado: " + cliente.getName() + ", "
                + AntiFuroRegras.formatarDiaHora(agendamento.getData(), agendamento.getHoraInicio())
                + ". Já está na sua agenda; confirme se você pode atender.",
            "/pages/agendamentos.html");

        return responseDTO;
    }

    @Transactional
    public AgendamentoResponseDTO atualizar(UUID id, AgendamentoRequestDTO dto, User user) {
        Agendamento agendamento = findAgendamento(id);
        verificarParticipante(agendamento, user);

        // Um serviço encerrado por falta de comparecimento não volta a valer (o registro fica no histórico).
        if (Boolean.FALSE.equals(agendamento.getPrestadorCompareceu())
                || Boolean.FALSE.equals(agendamento.getClienteCompareceu())) {
            throw new BusinessException("Este agendamento foi encerrado por falta de comparecimento");
        }

        if (dto.getData() != null && dto.getHoraInicio() != null) {
            boolean mudouHorario = !dto.getData().equals(agendamento.getData())
                || !dto.getHoraInicio().equals(agendamento.getHoraInicio());
            if (mudouHorario) {
                if (!AntiFuroRegras.estaAtivo(agendamento)) {
                    throw new BusinessException("Só é possível remarcar um agendamento pendente ou confirmado");
                }
                cadastroService.exigirCompleto(user);
                Prestador prestador = prestadorRepository.findByIdWithLock(agendamento.getPrestador().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", agendamento.getPrestador().getId()));
                validarSlot(prestador, dto.getData(), dto.getHoraInicio(), id);
                agendamento.setData(dto.getData());
                agendamento.setHoraInicio(dto.getHoraInicio());
                agendamento.setHoraFim(dto.getHoraInicio().plusMinutes(DURACAO_SLOT_MINUTOS));
                // Novo horário, nova rodada de lembrete e confirmação.
                zerarAvisos(agendamento);
                // O aceite do profissional valia para o horário antigo: se foi o cliente que mudou, ele aceita de novo.
                boolean precisaAceitar = !ehPrestador(agendamento, user)
                    && agendamento.getStatus() == Agendamento.Status.CONFIRMADO;
                if (precisaAceitar) agendamento.setStatus(Agendamento.Status.PENDENTE);
                notificationService.criar(outraParte(agendamento, user), "AGENDAMENTO",
                    user.getName() + " remarcou o serviço para "
                        + AntiFuroRegras.formatarDiaHora(agendamento.getData(), agendamento.getHoraInicio()) + "."
                        + (precisaAceitar ? " Confirme se o novo horário serve para você." : ""),
                    "/pages/agendamentos.html");
            }
        }

        if (dto.getStatus() != null) {
            Agendamento.Status statusAnterior = agendamento.getStatus();
            Agendamento.Status novoStatus = parseStatus(dto.getStatus());
            validarMudancaDeStatus(agendamento, statusAnterior, novoStatus, user);
            agendamento.setStatus(novoStatus);

            if (novoStatus != statusAnterior) {
                if (novoStatus == Agendamento.Status.CONCLUIDO) {
                    // Serviço feito: os dois compareceram (entra no "Compareceu a X de Y serviços" de cada um).
                    agendamento.setPrestadorCompareceu(true);
                    agendamento.setClienteCompareceu(true);
                    // O profissional pode informar o valor combinado ao concluir (vai para o histórico do cliente)
                    if (dto.getValorCombinado() != null) agendamento.setValorCombinado(dto.getValorCombinado());
                    notificationService.criar(agendamento.getCliente(), "AGENDAMENTO",
                        agendamento.getPrestador().getUsuario().getName()
                            + " concluiu o serviço. Que tal avaliar o trabalho?",
                        "/");
                } else if (novoStatus == Agendamento.Status.CONFIRMADO) {
                    notificationService.criar(agendamento.getCliente(), "AGENDAMENTO",
                        servicoAgendado(agendamento),
                        "/pages/agendamentos.html");
                } else if (novoStatus == Agendamento.Status.CANCELADO) {
                    notificationService.criar(outraParte(agendamento, user), "AGENDAMENTO",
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
        // Serviço concluído (talvez já avaliado) ou já cancelado não pode ser "cancelado" de novo
        verificarAberto(agendamento);
        agendamento.setStatus(Agendamento.Status.CANCELADO);
        agendamentoRepository.save(agendamento);
        notificationService.criar(outraParte(agendamento, user), "AGENDAMENTO",
            user.getName() + " cancelou o agendamento de "
                + AntiFuroRegras.formatarDiaHora(agendamento.getData(), agendamento.getHoraInicio()) + ".",
            "/pages/agendamentos.html");
    }

    /**
     * Caminhos permitidos: PENDENTE -> CONFIRMADO (profissional), CONFIRMADO -> CONCLUIDO (profissional) e
     * PENDENTE/CONFIRMADO -> CANCELADO (qualquer um dos dois). CONCLUIDO e CANCELADO são finais: um serviço
     * concluído e avaliado não volta a ficar pendente, e um cancelado não "ressuscita".
     */
    private void validarMudancaDeStatus(Agendamento agendamento, Agendamento.Status anterior,
                                        Agendamento.Status novo, User user) {
        if (novo == anterior) return;
        if (!AntiFuroRegras.estaAtivo(agendamento)) {
            throw new BusinessException("Este agendamento já foi encerrado e não pode mudar de situação");
        }
        boolean profissional = ehPrestador(agendamento, user);
        switch (novo) {
            case CONFIRMADO:
                // Só o profissional confirma e conclui: é a conclusão dele que libera a avaliação do cliente.
                if (!profissional) throw new BusinessException("Só o profissional pode confirmar ou concluir o serviço");
                cadastroService.exigirCompleto(user);
                break;
            case CONCLUIDO:
                if (!profissional) throw new BusinessException("Só o profissional pode confirmar ou concluir o serviço");
                if (anterior != Agendamento.Status.CONFIRMADO) {
                    throw new BusinessException("Só é possível concluir um agendamento já confirmado");
                }
                // Concluir libera a avaliação e conta como comparecimento: não vale para um serviço que ainda vai acontecer
                if (agendamento.getData().isAfter(AntiFuroRegras.agora().toLocalDate())) {
                    throw new BusinessException("Só é possível concluir a partir do dia do serviço");
                }
                break;
            case CANCELADO:
                break;
            default:
                throw new BusinessException("Não é possível voltar o agendamento para pendente");
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Anti-furo
    // ---------------------------------------------------------------------------------------------

    /** "Confirmo" do lembrete da véspera. O profissional confirmando também aceita um agendamento pendente. */
    @Transactional
    public AgendamentoResponseDTO confirmarPresenca(UUID id, User user) {
        Agendamento agendamento = findAgendamento(id);
        verificarParticipante(agendamento, user);
        verificarAberto(agendamento);
        LocalDateTime agora = AntiFuroRegras.agora();
        if (!AntiFuroRegras.inicio(agendamento).isAfter(agora)) {
            throw new BusinessException("Esse horário já passou");
        }

        String quando = quando(agendamento, agora);
        if (ehPrestador(agendamento, user)) {
            if (agendamento.getConfirmadoPrestadorEm() == null) {
                boolean aceitouReserva = agendamento.getStatus() == Agendamento.Status.PENDENTE;
                if (aceitouReserva) cadastroService.exigirCompleto(user);
                agendamento.setConfirmadoPrestadorEm(agora);
                if (aceitouReserva) agendamento.setStatus(Agendamento.Status.CONFIRMADO);
                notificationService.criar(agendamento.getCliente(), "AGENDAMENTO",
                    aceitouReserva
                        ? servicoAgendado(agendamento)
                        : user.getName() + " confirmou o serviço de " + quando + ".",
                    "/pages/agendamentos.html");
            }
        } else if (agendamento.getConfirmadoClienteEm() == null) {
            agendamento.setConfirmadoClienteEm(agora);
            notificationService.criar(agendamento.getPrestador().getUsuario(), "AGENDAMENTO",
                user.getName() + " confirmou presença no serviço de " + quando + ".",
                "/pages/agendamentos.html");
        }
        return toResponseDTO(agendamentoRepository.save(agendamento));
    }

    /** "Estou a caminho" (só o profissional, só no dia). Tocar de novo atualiza a previsão. */
    @Transactional
    public AgendamentoResponseDTO avisarACaminho(UUID id, Integer minutos, User user) {
        Agendamento agendamento = findAgendamento(id);
        verificarParticipante(agendamento, user);
        if (!ehPrestador(agendamento, user)) {
            throw new BusinessException("Só o profissional pode avisar que está a caminho");
        }
        verificarAberto(agendamento);
        if (minutos == null || !AntiFuroRegras.PREVISOES_VALIDAS.contains(minutos)) {
            throw new BusinessException("Escolha a previsão de chegada: 15, 30, 45 ou 60 minutos");
        }
        LocalDateTime agora = AntiFuroRegras.agora();
        if (!agendamento.getData().equals(agora.toLocalDate())) {
            throw new BusinessException("O aviso \"Estou a caminho\" só vale no dia do serviço");
        }

        if (AntiFuroRegras.faltaLiberada(agendamento, agora)) {
            throw new BusinessException("Já passou o prazo de tolerância deste agendamento");
        }

        // Avisar que está a caminho também aceita uma reserva pendente
        if (agendamento.getStatus() == Agendamento.Status.PENDENTE) cadastroService.exigirCompleto(user);

        boolean atualizando = agendamento.getAvisoCaminhoEm() != null;
        if (!atualizando) agendamento.setAvisoCaminhoEm(agora);
        agendamento.setPrevisaoChegadaMin(minutos);
        if (agendamento.getConfirmadoPrestadorEm() == null) agendamento.setConfirmadoPrestadorEm(agora);
        if (agendamento.getStatus() == Agendamento.Status.PENDENTE) agendamento.setStatus(Agendamento.Status.CONFIRMADO);

        notificationService.criar(agendamento.getCliente(), "AGENDAMENTO",
            user.getName() + (atualizando ? " atualizou a previsão: " : " está a caminho: ")
                + "chegada em cerca de " + minutos + " min (por volta das "
                + AntiFuroRegras.formatarHora(AntiFuroRegras.chegadaPrevista(agendamento)) + ").",
            "/pages/agendamentos.html");
        return toResponseDTO(agendamentoRepository.save(agendamento));
    }

    /**
     * "Não compareceu": quem foi plantado registra a falta da outra parte, depois do horário + 30 minutos
     * (ou da previsão do "Estou a caminho", se ela for mais tarde). O serviço é encerrado e o registro
     * aparece no histórico ("Compareceu a X de Y serviços"). Não é punição automática.
     * O profissional só pode registrar a falta do cliente se tiver avisado "Estou a caminho" antes.
     */
    @Transactional
    public AgendamentoResponseDTO registrarFalta(UUID id, User user) {
        Agendamento agendamento = findAgendamento(id);
        verificarParticipante(agendamento, user);
        verificarAberto(agendamento);

        // Sem aceite não houve compromisso: marcar, esperar e registrar "falta" sujava o histórico público do profissional
        if (agendamento.getStatus() != Agendamento.Status.CONFIRMADO) {
            throw new BusinessException("O profissional ainda não tinha confirmado este agendamento. Você pode cancelá-lo.");
        }

        boolean prestadorRegistra = ehPrestador(agendamento, user);
        if (prestadorRegistra && agendamento.getAvisoCaminhoEm() == null) {
            throw new BusinessException("Para registrar que o cliente não estava, avise antes que está a caminho");
        }
        if (!AntiFuroRegras.faltaLiberada(agendamento, AntiFuroRegras.agora())) {
            throw new BusinessException("Ainda é cedo: dá para registrar a falta " + AntiFuroRegras.TOLERANCIA_FALTA_MINUTOS
                + " minutos depois do horário combinado");
        }

        String quando = quando(agendamento, AntiFuroRegras.agora());
        if (prestadorRegistra) {
            agendamento.setClienteCompareceu(false);
        } else {
            agendamento.setPrestadorCompareceu(false);
        }
        agendamento.setStatus(Agendamento.Status.CANCELADO);
        notificationService.criar(outraParte(agendamento, user), "AGENDAMENTO",
            user.getName() + " registrou que você não compareceu ao serviço de " + quando
                + ". O registro aparece no seu histórico de comparecimento.",
            "/pages/agendamentos.html");
        return toResponseDTO(agendamentoRepository.save(agendamento));
    }

    @Transactional(readOnly = true)
    public List<AgendamentoResponseDTO> listarMeus(User user) {
        // Quem era cliente e virou profissional continua vendo (e podendo cancelar) o que contratou antes.
        // A tela sabe o lado da pessoa em cada item comparando clienteId com o id dela.
        List<Agendamento> meus = new ArrayList<>(agendamentoRepository.findByClienteOrderByDataAscHoraInicioAsc(user));
        if (user.getRole() == User.Role.PRESTADOR) {
            prestadorRepository.findByUsuario(user)
                .map(agendamentoRepository::findByPrestadorOrderByDataAscHoraInicioAsc)
                .ifPresent(meus::addAll);
        }
        return meus.stream()
            .distinct()
            .sorted(Comparator.comparing(Agendamento::getData).thenComparing(Agendamento::getHoraInicio))
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    /** Serviços concluídos recentemente que o cliente ainda não avaliou (o site pede a avaliação na tela principal). */
    @Transactional(readOnly = true)
    public List<AgendamentoResponseDTO> listarPendentesDeAvaliacao(User cliente) {
        return agendamentoRepository
            .findByClienteAndStatusAndDataGreaterThanEqualOrderByDataDescHoraInicioDesc(
                cliente, Agendamento.Status.CONCLUIDO, AntiFuroRegras.agora().toLocalDate().minusDays(DIAS_PARA_AVALIAR))
            .stream()
            .map(this::toResponseDTO)
            .filter(a -> !a.isAvaliado())
            .collect(Collectors.toList());
    }

    private void validarSlot(Prestador prestador, LocalDate data, LocalTime horaInicio, UUID ignorarId) {
        if (data == null || horaInicio == null) {
            throw new BusinessException("Data e hora são obrigatórias");
        }
        // "Hoje" e "agora" no horário de Brasília (o servidor pode estar em outro fuso)
        LocalDateTime agora = AntiFuroRegras.agora();
        if (data.isBefore(agora.toLocalDate())) {
            throw new BusinessException("Não é possível agendar em uma data passada");
        }
        if (data.equals(agora.toLocalDate()) && !horaInicio.isAfter(agora.toLocalTime())) {
            throw new BusinessException("Não é possível agendar em um horário que já passou");
        }

        // O horário precisa ser um dos que a agenda oferece (08:00, 09:00...): assim não dá para marcar
        // 08:30 em cima de dois atendimentos, e a conta em minutos não "dá a volta" na meia-noite.
        boolean dentroDaDisponibilidade = disponibilidadeRepository
            .findByPrestadorOrderByDiaSemanaAscHoraInicioAsc(prestador).stream()
            .anyMatch(d -> d.getDiaSemana().equals(data.getDayOfWeek().getValue())
                && DisponibilidadeService.iniciosDeAtendimento(d.getHoraInicio(), d.getHoraFim()).contains(horaInicio));

        if (!dentroDaDisponibilidade) {
            throw new BusinessException("O prestador não está disponível nesse horário");
        }

        LocalTime horaFim = horaInicio.plusMinutes(DURACAO_SLOT_MINUTOS);
        boolean conflito = agendamentoRepository
            .findByPrestadorAndDataAndStatusNot(prestador, data, Agendamento.Status.CANCELADO).stream()
            .anyMatch(a -> a.getHoraInicio().isBefore(horaFim) && a.getHoraFim().isAfter(horaInicio)
                && (ignorarId == null || !a.getId().equals(ignorarId)));

        if (conflito) {
            throw new BusinessException("Esse horário já está reservado");
        }
    }

    private boolean ehPrestador(Agendamento agendamento, User user) {
        return agendamento.getPrestador().getUsuario().getId().equals(user.getId());
    }

    private User outraParte(Agendamento agendamento, User user) {
        return ehPrestador(agendamento, user) ? agendamento.getCliente() : agendamento.getPrestador().getUsuario();
    }

    private void verificarAberto(Agendamento agendamento) {
        if (!AntiFuroRegras.estaAtivo(agendamento)) {
            throw new BusinessException("Este agendamento já foi encerrado");
        }
    }

    /** Remarcou: o lembrete, a confirmação e o "a caminho" começam de novo para o novo horário. */
    private void zerarAvisos(Agendamento agendamento) {
        agendamento.setLembreteEnviadoEm(null);
        agendamento.setAlertaSemConfirmacaoEm(null);
        agendamento.setAvisoSairEm(null);
        agendamento.setConfirmadoPrestadorEm(null);
        agendamento.setConfirmadoClienteEm(null);
        agendamento.setAvisoCaminhoEm(null);
        agendamento.setPrevisaoChegadaMin(null);
    }

    /** O profissional aceitou: os dois combinaram. É o aviso que o cliente recebe. */
    private static String servicoAgendado(Agendamento agendamento) {
        return "Serviço agendado! " + agendamento.getPrestador().getUsuario().getName() + " confirmou para "
            + AntiFuroRegras.formatarDiaHora(agendamento.getData(), agendamento.getHoraInicio()) + ".";
    }

    /** "amanhã às 09:00", "hoje às 14:00" ou "12/05 às 09:00". */
    static String quando(Agendamento agendamento, LocalDateTime agora) {
        String dia = AntiFuroRegras.rotuloDia(agendamento.getData(), agora.toLocalDate()).toLowerCase();
        return dia + " às " + AntiFuroRegras.formatarHora(agendamento.getHoraInicio());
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
        LocalDateTime agora = AntiFuroRegras.agora();
        return AgendamentoResponseDTO.builder()
            .id(a.getId())
            .prestadorId(a.getPrestador().getId())
            .prestadorNome(a.getPrestador().getUsuario().getName())
            .categoria(a.getPrestador().getCategoria() != null ? a.getPrestador().getCategoria().name() : null)
            .servico(a.getPrestador().getCategoria() != null ? a.getPrestador().getCategoria().getLabel() : null)
            .clienteId(a.getCliente().getId())
            .clienteNome(a.getCliente().getName())
            .clienteRegiao(a.getCliente().getRegiao() != null ? a.getCliente().getRegiao().getLabel() : null)
            .data(a.getData())
            .horaInicio(a.getHoraInicio())
            .horaFim(a.getHoraFim())
            .status(a.getStatus().name())
            .avaliado(reviewRepository.existsByAgendamento(a))
            .lembreteEnviado(a.getLembreteEnviadoEm() != null)
            .confirmadoPrestador(a.getConfirmadoPrestadorEm() != null)
            .confirmadoCliente(a.getConfirmadoClienteEm() != null)
            .semConfirmacaoDoPrestador(a.getAlertaSemConfirmacaoEm() != null && a.getConfirmadoPrestadorEm() == null)
            .avisoCaminhoEm(a.getAvisoCaminhoEm())
            .previsaoChegadaMin(a.getPrevisaoChegadaMin())
            .chegadaPrevista(AntiFuroRegras.chegadaPrevista(a))
            .faltaLiberada(AntiFuroRegras.faltaLiberada(a, agora))
            .prestadorCompareceu(a.getPrestadorCompareceu())
            .clienteCompareceu(a.getClienteCompareceu())
            .clienteServicosComparecidos(agendamentoRepository.countByClienteAndClienteCompareceuTrue(a.getCliente()))
            .clienteServicosRegistrados(agendamentoRepository.countByClienteAndClienteCompareceuNotNull(a.getCliente()))
            .valorCombinado(a.getValorCombinado())
            .build();
    }
}
