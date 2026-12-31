package com.offerdeman;

import com.offerdeman.dto.AgendamentoRequestDTO;
import com.offerdeman.dto.AgendamentoResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.DisponibilidadePrestador;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.DisponibilidadePrestadorRepository;
import com.offerdeman.repository.NotificationRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.service.AgendamentoLembreteService;
import com.offerdeman.service.AgendamentoService;
import com.offerdeman.service.AntiFuroRegras;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Fluxo completo do Anti-furo com o banco de teste (cada teste desfaz o que gravou). */
@SpringBootTest
@Transactional
class AntiFuroFluxoTest {

    @Autowired AgendamentoService agendamentoService;
    @Autowired AgendamentoLembreteService lembreteService;
    @Autowired AgendamentoRepository agendamentoRepository;
    @Autowired DisponibilidadePrestadorRepository disponibilidadeRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired PrestadorRepository prestadorRepository;
    @Autowired UserRepository userRepository;

    User profissional;
    User cliente;
    Prestador prestador;

    @BeforeEach
    void preparar() {
        profissional = userRepository.findByEmail("ana@email.com").orElseThrow();
        cliente = userRepository.findByEmail("lucas@email.com").orElseThrow();
        prestador = prestadorRepository.findByUsuario(profissional).orElseThrow();
    }

    /** Serviço de amanhã às 09:00 (gravado direto, sem passar pela agenda do profissional). */
    private Agendamento servicoDeAmanha() {
        LocalDate amanha = AntiFuroRegras.agora().toLocalDate().plusDays(1);
        return agendamentoRepository.save(Agendamento.builder()
            .prestador(prestador).cliente(cliente)
            .data(amanha).horaInicio(LocalTime.of(9, 0)).horaFim(LocalTime.of(10, 0))
            .status(Agendamento.Status.PENDENTE).build());
    }

    /** Serviço que começou há 2 horas, hoje. Pula o teste se isso cair no dia anterior (logo depois da meia-noite). */
    private Agendamento servicoQueComecouHaDuasHoras() {
        LocalDateTime agora = AntiFuroRegras.agora();
        assumeTrue(agora.getHour() >= 3, "perto da meia-noite o cenário cruza o dia");
        Agendamento a = servicoDeAmanha();
        a.setData(agora.toLocalDate());
        a.setHoraInicio(agora.minusHours(2).toLocalTime().withSecond(0).withNano(0));
        a.setHoraFim(a.getHoraInicio().plusHours(1));
        a.setStatus(Agendamento.Status.CONFIRMADO); // o profissional aceitou: só assim existe falta
        return agendamentoRepository.save(a);
    }

    private long notificacoes(User u) {
        return notificationRepository.findByUsuarioOrderByCreatedAtDesc(u).size();
    }

    // ---------------- lembrete das 18 h e aviso das 21 h ----------------

    @Test
    void lembreteSaiAs18DaVesperaParaOsDoisEUmaVezSo() {
        Agendamento a = servicoDeAmanha();
        LocalDate vespera = a.getData().minusDays(1);
        long antesCliente = notificacoes(cliente), antesProf = notificacoes(profissional);

        assertEquals(0, lembreteService.processar(vespera.atTime(17, 45)), "antes das 18 h não manda nada");
        assertEquals(2, lembreteService.processar(vespera.atTime(18, 5)));
        assertEquals(0, lembreteService.processar(vespera.atTime(18, 20)), "não repete");

        assertEquals(antesCliente + 1, notificacoes(cliente));
        assertEquals(antesProf + 1, notificacoes(profissional));
        assertNotNull(agendamentoRepository.findById(a.getId()).orElseThrow().getLembreteEnviadoEm());
    }

    @Test
    void as21AvisaOClienteSeOProfissionalNaoConfirmou() {
        Agendamento a = servicoDeAmanha();
        LocalDate vespera = a.getData().minusDays(1);
        lembreteService.processar(vespera.atTime(18, 5));
        long antes = notificacoes(cliente);

        assertEquals(0, lembreteService.processar(vespera.atTime(20, 50)));
        assertEquals(1, lembreteService.processar(vespera.atTime(21, 5)));
        assertEquals(0, lembreteService.processar(vespera.atTime(21, 20)), "avisa uma vez só");
        assertEquals(antes + 1, notificacoes(cliente));
        assertTrue(agendamentoService.listarMeus(cliente).stream()
            .filter(x -> x.getId().equals(a.getId())).findFirst().orElseThrow().isSemConfirmacaoDoPrestador());
    }

    @Test
    void seOProfissionalConfirmouNaoAvisaOCliente() {
        Agendamento a = servicoDeAmanha();
        LocalDate vespera = a.getData().minusDays(1);
        lembreteService.processar(vespera.atTime(18, 5));

        AgendamentoResponseDTO r = agendamentoService.confirmarPresenca(a.getId(), profissional);
        assertTrue(r.isConfirmadoPrestador());
        assertEquals("CONFIRMADO", r.getStatus(), "confirmar o lembrete também aceita a reserva pendente");

        assertEquals(0, lembreteService.processar(vespera.atTime(21, 5)));
    }

    @Test
    void servicoCanceladoOuQueJaPassouNaoRecebeLembrete() {
        Agendamento cancelado = servicoDeAmanha();
        cancelado.setStatus(Agendamento.Status.CANCELADO);
        agendamentoRepository.save(cancelado);
        assertEquals(0, lembreteService.processar(cancelado.getData().minusDays(1).atTime(18, 5)));

        Agendamento a = servicoDeAmanha();
        assertEquals(0, lembreteService.processar(a.getData().atTime(9, 30)), "o horário já passou");
    }

    // ---------------- serviço agendado e hora de sair (substituem o bloco de notas manual) ----------------

    private String ultimaMensagem(User u) {
        // na mesma transação dois avisos podem ter o mesmo instante: quem chama garante que só um é novo
        return notificationRepository.findByUsuarioOrderByCreatedAtDesc(u).get(0).getMensagem();
    }

    @Test
    void agendarAvisaOProfissionalEEntraNaAgendaDele() {
        LocalDate dia = AntiFuroRegras.agora().toLocalDate().plusDays(3);
        disponibilidadeRepository.save(DisponibilidadePrestador.builder()
            .prestador(prestador).diaSemana(dia.getDayOfWeek().getValue())
            .horaInicio(LocalTime.of(8, 0)).horaFim(LocalTime.of(18, 0)).build());
        long antes = notificacoes(profissional);

        AgendamentoResponseDTO r = agendamentoService.criar(AgendamentoRequestDTO.builder()
            .prestadorId(prestador.getId()).data(dia).horaInicio(LocalTime.of(14, 0)).build(), cliente);

        assertEquals(antes + 1, notificacoes(profissional));
        assertTrue(ultimaMensagem(profissional).startsWith("Novo serviço agendado: " + cliente.getName() + ", "
            + AntiFuroRegras.formatarDiaHora(dia, LocalTime.of(14, 0))), ultimaMensagem(profissional));
        AgendamentoResponseDTO naAgenda = agendamentoService.listarMeus(profissional).stream()
            .filter(x -> x.getId().equals(r.getId())).findFirst().orElseThrow();
        assertEquals(prestador.getCategoria().getLabel(), naAgenda.getServico());
        assertEquals(cliente.getRegiao().getLabel(), naAgenda.getClienteRegiao());

        long antesCliente = notificacoes(cliente);
        agendamentoService.atualizar(r.getId(), AgendamentoRequestDTO.builder().status("CONFIRMADO").build(), profissional);
        assertEquals(antesCliente + 1, notificacoes(cliente));
        assertTrue(ultimaMensagem(cliente).startsWith("Serviço agendado! " + profissional.getName()), ultimaMensagem(cliente));
    }

    @Test
    void umaHoraAntesAvisaSoOProfissionalQueEstaNaHoraDeSair() {
        Agendamento a = servicoDeAmanha();
        a.setStatus(Agendamento.Status.CONFIRMADO);
        a.setLembreteEnviadoEm(a.getData().minusDays(1).atTime(18, 0));
        a.setConfirmadoPrestadorEm(a.getData().minusDays(1).atTime(18, 5));
        agendamentoRepository.save(a);
        long antesProf = notificacoes(profissional), antesCliente = notificacoes(cliente);

        assertEquals(0, lembreteService.processar(a.getData().atTime(7, 55)), "ainda falta mais de 1 h");
        assertEquals(1, lembreteService.processar(a.getData().atTime(8, 0)));
        assertEquals(0, lembreteService.processar(a.getData().atTime(8, 5)), "avisa uma vez só");
        assertEquals(antesProf + 1, notificacoes(profissional));
        assertEquals(antesCliente, notificacoes(cliente));
        assertTrue(ultimaMensagem(profissional).startsWith("Hora de sair: "), ultimaMensagem(profissional));
    }

    @Test
    void naoMandaSairServicoPendenteNemQuemJaEstaACaminho() {
        Agendamento a = servicoDeAmanha();
        a.setLembreteEnviadoEm(a.getData().minusDays(1).atTime(18, 0));
        a.setAlertaSemConfirmacaoEm(a.getData().minusDays(1).atTime(21, 0));
        agendamentoRepository.save(a);
        assertEquals(0, lembreteService.processar(a.getData().atTime(8, 30)), "pendente: o profissional não aceitou");

        a.setStatus(Agendamento.Status.CONFIRMADO);
        a.setAvisoCaminhoEm(a.getData().atTime(8, 10));
        agendamentoRepository.save(a);
        assertEquals(0, lembreteService.processar(a.getData().atTime(8, 30)), "já avisou que está a caminho");
    }

    // ---------------- remarcar ----------------

    @Test
    void remarcarZeraAConfirmacaoEAvisaAOutraParte() {
        Agendamento a = servicoDeAmanha();
        a.setLembreteEnviadoEm(LocalDateTime.now());
        a.setConfirmadoClienteEm(LocalDateTime.now());
        a.setAvisoSairEm(LocalDateTime.now());
        a.setStatus(Agendamento.Status.CONFIRMADO);
        agendamentoRepository.save(a);

        // abre a agenda do profissional no dia seguinte ao do serviço
        LocalDate novoDia = a.getData().plusDays(1);
        disponibilidadeRepository.save(DisponibilidadePrestador.builder()
            .prestador(prestador).diaSemana(novoDia.getDayOfWeek().getValue())
            .horaInicio(LocalTime.of(8, 0)).horaFim(LocalTime.of(18, 0)).build());
        long antes = notificacoes(profissional);

        AgendamentoRequestDTO dto = AgendamentoRequestDTO.builder().data(novoDia).horaInicio(LocalTime.of(14, 0)).build();
        AgendamentoResponseDTO r = agendamentoService.atualizar(a.getId(), dto, cliente);

        assertEquals(novoDia, r.getData());
        assertEquals("PENDENTE", r.getStatus(), "remarcar não cancela, mas o profissional precisa aceitar o novo horário");
        assertFalse(r.isLembreteEnviado());
        assertFalse(r.isConfirmadoCliente());
        assertNull(agendamentoRepository.findById(a.getId()).orElseThrow().getAvisoSairEm(), "novo horário, novo aviso de sair");
        assertEquals(antes + 1, notificacoes(profissional), "a outra parte é avisada");
    }

    @Test
    void mandarOMesmoHorarioNaoMudaNada() {
        Agendamento a = servicoDeAmanha();
        a.setConfirmadoClienteEm(LocalDateTime.now());
        agendamentoRepository.save(a);
        long antes = notificacoes(profissional);

        AgendamentoRequestDTO dto = AgendamentoRequestDTO.builder().data(a.getData()).horaInicio(a.getHoraInicio()).build();
        agendamentoService.atualizar(a.getId(), dto, cliente);

        assertEquals(antes, notificacoes(profissional));
        assertNotNull(agendamentoRepository.findById(a.getId()).orElseThrow().getConfirmadoClienteEm());
    }

    // ---------------- "Estou a caminho" ----------------

    @Test
    void aCaminhoSoParaOProfissionalSoNoDiaEComPrevisaoValida() {
        Agendamento amanha = servicoDeAmanha();
        assertThrows(BusinessException.class, () -> agendamentoService.avisarACaminho(amanha.getId(), 30, profissional),
            "só vale no dia do serviço");

        Agendamento hoje = servicoDeAmanha();
        hoje.setData(AntiFuroRegras.agora().toLocalDate());
        agendamentoRepository.save(hoje);
        assertThrows(BusinessException.class, () -> agendamentoService.avisarACaminho(hoje.getId(), 30, cliente),
            "o cliente não pode avisar por ele");
        assertThrows(BusinessException.class, () -> agendamentoService.avisarACaminho(hoje.getId(), 20, profissional),
            "só 15, 30, 45 ou 60");

        long antes = notificacoes(cliente);
        AgendamentoResponseDTO r = agendamentoService.avisarACaminho(hoje.getId(), 30, profissional);
        assertEquals(30, r.getPrevisaoChegadaMin());
        assertNotNull(r.getChegadaPrevista());
        assertTrue(r.isConfirmadoPrestador());
        assertEquals("CONFIRMADO", r.getStatus());
        assertEquals(antes + 1, notificacoes(cliente), "o cliente é avisado na hora");

        agendamentoService.avisarACaminho(hoje.getId(), 60, profissional);
        assertEquals(antes + 2, notificacoes(cliente), "atualizar a previsão também avisa");
    }

    // ---------------- falta e histórico ----------------

    @Test
    void faltaAindaNaoLiberadaAntesDoHorario() {
        Agendamento a = servicoDeAmanha();
        assertThrows(BusinessException.class, () -> agendamentoService.registrarFalta(a.getId(), cliente));
    }

    @Test
    void clienteRegistraQueOProfissionalNaoApareceu() {
        Agendamento a = servicoQueComecouHaDuasHoras();
        long antes = notificacoes(profissional);

        AgendamentoResponseDTO r = agendamentoService.registrarFalta(a.getId(), cliente);
        assertEquals("CANCELADO", r.getStatus());
        assertEquals(Boolean.FALSE, r.getPrestadorCompareceu());
        assertNull(r.getClienteCompareceu());
        assertEquals(antes + 1, notificacoes(profissional));
        assertEquals(1, agendamentoRepository.countByPrestadorAndPrestadorCompareceuNotNull(prestador)
            - agendamentoRepository.countByPrestadorAndPrestadorCompareceuTrue(prestador));

        // encerrado por falta: não dá para reabrir mudando o status
        AgendamentoRequestDTO reabrir = AgendamentoRequestDTO.builder().status("CONFIRMADO").build();
        assertThrows(BusinessException.class, () -> agendamentoService.atualizar(a.getId(), reabrir, profissional));
    }

    @Test
    void profissionalSoRegistraFaltaDoClienteSeAvisouQueEstavaACaminho() {
        Agendamento a = servicoQueComecouHaDuasHoras();
        assertThrows(BusinessException.class, () -> agendamentoService.registrarFalta(a.getId(), profissional),
            "sem o aviso 'Estou a caminho' o profissional não prova que foi");

        a.setAvisoCaminhoEm(a.getData().atTime(a.getHoraInicio()).minusMinutes(40));
        a.setPrevisaoChegadaMin(15);
        agendamentoRepository.save(a);

        AgendamentoResponseDTO r = agendamentoService.registrarFalta(a.getId(), profissional);
        assertEquals("CANCELADO", r.getStatus());
        assertEquals(Boolean.FALSE, r.getClienteCompareceu());
        assertNull(r.getPrestadorCompareceu());
        assertEquals(1, agendamentoRepository.countByClienteAndClienteCompareceuNotNull(cliente)
            - agendamentoRepository.countByClienteAndClienteCompareceuTrue(cliente));
    }

    @Test
    void concluirMarcaOsDoisComoComparecidos() {
        Agendamento a = servicoDeAmanha();
        a.setData(AntiFuroRegras.agora().toLocalDate()); // só dá para concluir a partir do dia do serviço
        a.setStatus(Agendamento.Status.CONFIRMADO);
        agendamentoRepository.save(a);

        long antes = agendamentoRepository.countByPrestadorAndPrestadorCompareceuTrue(prestador);
        AgendamentoRequestDTO concluir = AgendamentoRequestDTO.builder().status("CONCLUIDO").build();
        AgendamentoResponseDTO r = agendamentoService.atualizar(a.getId(), concluir, profissional);

        assertEquals(Boolean.TRUE, r.getPrestadorCompareceu());
        assertEquals(Boolean.TRUE, r.getClienteCompareceu());
        assertEquals(antes + 1, agendamentoRepository.countByPrestadorAndPrestadorCompareceuTrue(prestador));
        assertFalse(r.isFaltaLiberada());
    }

    @Test
    void quemNaoParticipaNaoMexeNoAgendamento() {
        Agendamento a = servicoDeAmanha();
        User estranho = userRepository.findByEmail("fernanda@email.com").orElseThrow();
        assertThrows(BusinessException.class, () -> agendamentoService.confirmarPresenca(a.getId(), estranho));
        assertThrows(BusinessException.class, () -> agendamentoService.registrarFalta(a.getId(), estranho));
        assertThrows(BusinessException.class, () -> agendamentoService.avisarACaminho(a.getId(), 15, estranho));
    }
}
