package com.offerdeman.service;

import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Favorito;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.FavoritoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * "Minha equipe", lembrete de repetir: para serviços de rotina (diarista, piscineiro, dedetizador...: o
 * {@code diasParaRepetir} de cada serviço), quando passa esse tempo desde o último serviço concluído com um
 * profissional salvo na equipe, o cliente recebe uma notificação no site: "Faz 30 dias da última faxina...".
 * Só uma vez por serviço (a hora fica gravada no agendamento), nunca se já houver outro marcado com o mesmo
 * profissional, nem se ele parou de atender ou não atende mais o local do cliente. Só sai das 9 h às 20 h.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EquipeLembreteService {

    static final LocalTime INICIO_ENVIO = LocalTime.of(9, 0);
    static final LocalTime FIM_ENVIO = LocalTime.of(20, 0);
    private static final List<Agendamento.Status> ABERTOS =
        List.of(Agendamento.Status.PENDENTE, Agendamento.Status.CONFIRMADO);

    private final FavoritoRepository favoritoRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final NotificationService notificationService;
    private final CadastroService cadastroService;

    @Scheduled(initialDelay = 120_000, fixedDelay = 60 * 60_000)
    @Transactional
    public void rodar() {
        try {
            int avisos = processar(AntiFuroRegras.agora());
            if (avisos > 0) log.info("Minha equipe: {} lembrete(s) de repetir serviço enviado(s)", avisos);
        } catch (RuntimeException e) {
            log.error("Minha equipe: falha ao processar lembretes", e);
        }
    }

    /** Envia os lembretes devidos em {@code agora} (horário de Brasília). Devolve quantos saíram. */
    @Transactional
    public int processar(LocalDateTime agora) {
        LocalTime hora = agora.toLocalTime();
        if (hora.isBefore(INICIO_ENVIO) || !hora.isBefore(FIM_ENVIO)) return 0;

        LocalDate hoje = agora.toLocalDate();
        int enviados = 0;
        for (Favorito f : favoritoRepository.findAll()) {
            Prestador p = f.getPrestador();
            User cliente = f.getCliente();
            int dias = p.getCategoria() != null ? p.getCategoria().getDiasParaRepetir() : 0;
            if (dias <= 0 || !cliente.isActive() || !cadastroService.estaAtendendo(p)) continue;
            if (cliente.getRegiao() != null && !p.atende(cliente.getRegiao())) continue;

            Optional<Agendamento> ultimoOpt = agendamentoRepository
                .findFirstByClienteAndPrestadorAndStatusOrderByDataDescHoraInicioDesc(cliente, p, Agendamento.Status.CONCLUIDO);
            if (ultimoOpt.isEmpty()) continue;
            Agendamento ultimo = ultimoOpt.get();
            if (ultimo.getLembreteRepetirEm() != null) continue;
            long passaram = ChronoUnit.DAYS.between(ultimo.getData(), hoje);
            if (passaram < dias) continue;
            if (agendamentoRepository.countByClienteAndPrestadorAndStatusIn(cliente, p, ABERTOS) > 0) continue;

            String primeiroNome = p.getUsuario().getName().trim().split("\\s+")[0];
            notificationService.criar(cliente, "EQUIPE",
                "Faz " + passaram + " dias do último serviço com " + primeiroNome
                    + " (" + p.getCategoria().getLabel().toLowerCase() + "). Que tal agendar de novo?",
                "/pages/prestador-detalhe.html?id=" + p.getId() + "#agendarSection");
            ultimo.setLembreteRepetirEm(agora);
            agendamentoRepository.save(ultimo);
            enviados++;
        }
        return enviados;
    }
}
