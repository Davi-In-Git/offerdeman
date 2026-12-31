package com.offerdeman.service;

import com.offerdeman.model.Agendamento;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Anti-furo, parte automática: a cada 5 minutos olha os serviços de hoje e de amanhã e
 *  - às 18 h da véspera manda o lembrete aos dois ("Confirmo" / "Preciso remarcar");
 *  - às 21 h da véspera, se o profissional não confirmou, avisa o cliente para ele poder buscar outro profissional;
 *  - 1 hora antes de um serviço confirmado, avisa o profissional que está na hora de sair.
 * Cada aviso grava a hora em que saiu no próprio agendamento, então nunca é enviado duas vezes.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgendamentoLembreteService {

    private static final List<Agendamento.Status> ATIVOS =
        List.of(Agendamento.Status.PENDENTE, Agendamento.Status.CONFIRMADO);

    private final AgendamentoRepository agendamentoRepository;
    private final NotificationService notificationService;

    // initialDelay: dá tempo de o banco e o seed ficarem prontos antes da primeira rodada
    @Scheduled(initialDelay = 60_000, fixedDelay = 5 * 60_000)
    @Transactional
    public void rodar() {
        try {
            int avisos = processar(AntiFuroRegras.agora());
            if (avisos > 0) log.info("Anti-furo: {} aviso(s) enviado(s)", avisos);
        } catch (RuntimeException e) {
            log.error("Anti-furo: falha ao processar lembretes", e);
        }
    }

    /** Processa os lembretes devidos em {@code agora}. Devolve quantos avisos saíram (para os testes). */
    @Transactional
    public int processar(LocalDateTime agora) {
        LocalDate hoje = agora.toLocalDate();
        int enviados = 0;
        for (Agendamento a : agendamentoRepository.findByDataBetweenAndStatusIn(hoje, hoje.plusDays(1), ATIVOS)) {
            if (!AntiFuroRegras.inicio(a).isAfter(agora)) continue; // já passou da hora

            if (AntiFuroRegras.horaDeSair(a, agora)) {
                avisarHoraDeSair(a, agora);
                a.setAvisoSairEm(agora);
                agendamentoRepository.save(a);
                enviados++;
            }

            if (a.getLembreteEnviadoEm() == null) {
                // marcado em cima da hora (menos de 1 h para começar): o lembrete não serve mais para nada
                if (!agora.isBefore(AntiFuroRegras.abreLembrete(a)) && AntiFuroRegras.inicio(a).isAfter(agora.plusHours(1))) {
                    enviarLembrete(a, agora);
                    a.setLembreteEnviadoEm(agora);
                    agendamentoRepository.save(a);
                    enviados += 2;
                }
            } else if (a.getAlertaSemConfirmacaoEm() == null && a.getConfirmadoPrestadorEm() == null
                    && !agora.isBefore(AntiFuroRegras.limiteConfirmacao(a))) {
                avisarClienteSemConfirmacao(a, agora);
                a.setAlertaSemConfirmacaoEm(agora);
                agendamentoRepository.save(a);
                enviados++;
            }
        }
        return enviados;
    }

    private void enviarLembrete(Agendamento a, LocalDateTime agora) {
        String dia = AntiFuroRegras.rotuloDia(a.getData(), agora.toLocalDate());
        String hora = AntiFuroRegras.formatarHora(a.getHoraInicio());
        String servico = servico(a);
        User prestador = a.getPrestador().getUsuario();
        User cliente = a.getCliente();

        String local = local(a);
        notificationService.criar(cliente, "AGENDAMENTO",
            dia + ", " + hora + ": " + servico + " com " + prestador.getName() + local
                + ". Confirme sua presença ou peça para remarcar.",
            "/pages/agendamentos.html");
        notificationService.criar(prestador, "AGENDAMENTO",
            dia + ", " + hora + ": " + servico + " para " + cliente.getName() + local
                + ". Confirme ou peça para remarcar.",
            "/pages/agendamentos.html");
    }

    private void avisarHoraDeSair(Agendamento a, LocalDateTime agora) {
        notificationService.criar(a.getPrestador().getUsuario(), "AGENDAMENTO",
            "Hora de sair: " + servico(a) + " para " + a.getCliente().getName() + local(a) + ", "
                + AgendamentoService.quando(a, agora) + ". Toque em \"Estou a caminho\" para avisar o cliente.",
            "/pages/agendamentos.html");
    }

    private static String servico(Agendamento a) {
        return a.getPrestador().getCategoria() != null ? a.getPrestador().getCategoria().getLabel() : "Serviço";
    }

    private static String local(Agendamento a) {
        return a.getCliente().getRegiao() != null ? " em " + a.getCliente().getRegiao().getLabel() : "";
    }

    private void avisarClienteSemConfirmacao(Agendamento a, LocalDateTime agora) {
        notificationService.criar(a.getCliente(), "AGENDAMENTO",
            a.getPrestador().getUsuario().getName() + " ainda não confirmou o serviço de "
                + AgendamentoService.quando(a, agora)
                + ". Quer procurar outros profissionais por garantia?",
            "/pages/agendamentos.html");
    }
}
