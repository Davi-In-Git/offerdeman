package com.offerdeman;

import com.offerdeman.dto.AgendamentoRequestDTO;
import com.offerdeman.dto.AgendamentoResponseDTO;
import com.offerdeman.dto.AuthResponseDTO;
import com.offerdeman.dto.DisponibilidadeRequestDTO;
import com.offerdeman.dto.MessageRequestDTO;
import com.offerdeman.dto.PedidoRequestDTO;
import com.offerdeman.dto.PrestadorRequestDTO;
import com.offerdeman.dto.PrestadorResponseDTO;
import com.offerdeman.dto.PropostaRequestDTO;
import com.offerdeman.dto.RegisterRequestDTO;
import com.offerdeman.dto.UserRequestDTO;
import com.offerdeman.dto.UserResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.CadastroIncompletoException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Conversation;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.ConversationRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.service.AgendamentoService;
import com.offerdeman.service.AntiFuroRegras;
import com.offerdeman.service.AuthService;
import com.offerdeman.service.ConversationService;
import com.offerdeman.service.DisponibilidadeService;
import com.offerdeman.service.EquipeService;
import com.offerdeman.service.MessageService;
import com.offerdeman.service.PedidoService;
import com.offerdeman.service.PrestadorService;
import com.offerdeman.service.PropostaService;
import com.offerdeman.service.UserService;
import com.offerdeman.service.VideoCallService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tentativas de burlar o cadastro, a troca de papel e as etapas do agendamento, chamando o servidor direto. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CadastroCompletoFluxoTest {

    @Autowired MockMvc mvc;
    @Autowired AuthService authService;
    @Autowired UserService userService;
    @Autowired PrestadorService prestadorService;
    @Autowired DisponibilidadeService disponibilidadeService;
    @Autowired AgendamentoService agendamentoService;
    @Autowired ConversationService conversationService;
    @Autowired MessageService messageService;
    @Autowired PedidoService pedidoService;
    @Autowired PropostaService propostaService;
    @Autowired EquipeService equipeService;
    @Autowired VideoCallService videoCallService;
    @Autowired AgendamentoRepository agendamentoRepository;
    @Autowired ConversationRepository conversationRepository;
    @Autowired PrestadorRepository prestadorRepository;
    @Autowired UserRepository userRepository;

    User ana;       // profissional completa
    User lucas;     // cliente completo
    Prestador perfilAna;
    AuthResponseDTO contaNova;
    User novo;      // profissional que só criou a conta
    Prestador perfilNovo;

    @BeforeEach
    void preparar() {
        ana = userRepository.findByEmail("ana@email.com").orElseThrow();
        lucas = userRepository.findByEmail("lucas@email.com").orElseThrow();
        perfilAna = prestadorRepository.findByUsuario(ana).orElseThrow();
        contaNova = authService.register(RegisterRequestDTO.builder().name("Novo Profissional")
            .email("novo-" + UUID.randomUUID() + "@email.com").password("senhaCerta1").role("prestador").build());
        novo = userRepository.findById(contaNova.getId()).orElseThrow();
        perfilNovo = prestadorRepository.findByUsuario(novo).orElseThrow();
    }

    private PrestadorRequestDTO dadosProfissionais() {
        return PrestadorRequestDTO.builder().categoria("ELETRICISTA").cep("70000010").atendeTodoDf(true).build();
    }

    private void salvarHorario(User u, String inicio, String fim) {
        disponibilidadeService.configurar(u, List.of(DisponibilidadeRequestDTO.builder()
            .diaSemana(1).horaInicio(LocalTime.parse(inicio)).horaFim(LocalTime.parse(fim)).build()));
    }

    private void completar(User u, Prestador p) {
        prestadorService.atualizar(p.getId(), dadosProfissionais(), u);
        salvarHorario(u, "08:00", "18:00");
    }

    private Agendamento agendamento(Prestador p, User c, Agendamento.Status status, int dias) {
        return agendamentoRepository.save(Agendamento.builder().prestador(p).cliente(c)
            .data(AntiFuroRegras.agora().toLocalDate().plusDays(dias))
            .horaInicio(LocalTime.of(9, 0)).horaFim(LocalTime.of(10, 0)).status(status).build());
    }

    private AgendamentoRequestDTO reserva(Prestador p) {
        LocalDate dia = AntiFuroRegras.agora().toLocalDate().plusDays(1);
        while (dia.getDayOfWeek().getValue() != 1) dia = dia.plusDays(1); // próxima segunda
        return AgendamentoRequestDTO.builder().prestadorId(p.getId()).data(dia).horaInicio(LocalTime.of(9, 0)).build();
    }

    private boolean apareceNaBusca(Prestador p) {
        return prestadorService.listarAtivos(null, null).stream().anyMatch(x -> x.getId().equals(p.getId()));
    }

    private static MessageRequestDTO mensagem(String texto) {
        MessageRequestDTO dto = new MessageRequestDTO();
        dto.setContent(texto);
        return dto;
    }

    // ---------------- cadastro do profissional ----------------

    @Test
    void contaNovaDizOQueFaltaESoFicaCompletaNoFim() {
        assertFalse(contaNova.isCadastroCompleto());
        assertEquals(4, contaNova.getPendencias().size());
        assertFalse(apareceNaBusca(perfilNovo), "conta criada só com e-mail e senha não é anúncio");

        prestadorService.atualizar(perfilNovo.getId(), dadosProfissionais(), novo);
        assertEquals(List.of("dias e horários de atendimento"), userService.toResponseDTO(novo).getPendencias());
        assertFalse(apareceNaBusca(perfilNovo), "sem horários ainda não aparece");

        salvarHorario(novo, "08:00", "18:00");
        assertTrue(userService.toResponseDTO(novo).isCadastroCompleto());
        assertTrue(apareceNaBusca(perfilNovo));
        assertEquals("70000-010", prestadorService.buscarPorUsuario(novo).getCep());

        // apagou a agenda depois: volta a ficar pendente
        disponibilidadeService.configurar(novo, List.of());
        assertFalse(apareceNaBusca(perfilNovo));
    }

    @Test
    void naoDaParaEnganarComDadosDeMentira() {
        assertThrows(BusinessException.class, () -> prestadorService.atualizar(perfilNovo.getId(),
            PrestadorRequestDTO.builder().cep("abc").build(), novo));
        assertThrows(BusinessException.class, () -> userService.update(lucas.getId(),
            UserRequestDTO.builder().cep("123").build()));
        assertThrows(BusinessException.class, () -> salvarHorario(novo, "08:00", "08:30"),
            "meia hora não cabe um atendimento");
        // ligar o anúncio não substitui o cadastro
        prestadorService.atualizar(perfilNovo.getId(), PrestadorRequestDTO.builder().ativo(true).build(), novo);
        assertFalse(apareceNaBusca(perfilNovo));
    }

    @Test
    void profissionalIncompletoNaoOpera() {
        Agendamento pendente = agendamento(perfilNovo, lucas, Agendamento.Status.PENDENTE, 0);
        UUID id = pendente.getId();
        Conversation conversa = conversationRepository.save(
            Conversation.builder().cliente(lucas).prestador(perfilNovo).build());
        UUID pedido = pedidoService.criar(PedidoRequestDTO.builder().categoria("ELETRICISTA").descricao("x").build(), lucas).getId();

        assertThrows(CadastroIncompletoException.class, () -> messageService.enviar(conversa.getId(), mensagem("oi"), novo));
        assertThrows(CadastroIncompletoException.class, () -> propostaService.criar(pedido,
            PropostaRequestDTO.builder().valor(BigDecimal.TEN).prazoHoras(2).build(), novo));
        // os três caminhos que aceitam um agendamento
        assertThrows(CadastroIncompletoException.class, () -> agendamentoService.atualizar(id,
            AgendamentoRequestDTO.builder().status("CONFIRMADO").build(), novo));
        assertThrows(CadastroIncompletoException.class, () -> agendamentoService.avisarACaminho(id, 30, novo));
        pendente.setData(pendente.getData().plusDays(1));
        assertThrows(CadastroIncompletoException.class, () -> agendamentoService.confirmarPresenca(id, novo));
        assertEquals(Agendamento.Status.PENDENTE, pendente.getStatus());

        // mas lê as mensagens e pode cancelar: ninguém fica preso
        assertDoesNotThrow(() -> messageService.listar(conversa.getId(), novo));
        assertDoesNotThrow(() -> agendamentoService.cancelar(id, novo));

        completar(novo, perfilNovo);
        assertDoesNotThrow(() -> messageService.enviar(conversa.getId(), mensagem("oi"), novo));
    }

    @Test
    void clienteNaoContrataQuemNaoEstaAtendendo() {
        assertThrows(BusinessException.class, () -> agendamentoService.criar(reserva(perfilNovo), lucas));
        assertThrows(BusinessException.class, () -> conversationService.criar(perfilNovo.getId(), lucas));
        assertThrows(BusinessException.class, () -> equipeService.adicionar(perfilNovo.getId(), lucas));

        completar(novo, perfilNovo);
        assertDoesNotThrow(() -> agendamentoService.criar(reserva(perfilNovo), lucas));

        // anúncio desligado: a agenda continuava aceitando reserva pelo endereço direto
        prestadorService.atualizar(perfilNovo.getId(), PrestadorRequestDTO.builder().ativo(false).build(), novo);
        assertThrows(BusinessException.class, () -> agendamentoService.criar(reserva(perfilNovo), lucas));
    }

    @Test
    void clienteSemLocalNavegaMasNaoContrata() {
        lucas.setRegiao(null);
        userRepository.save(lucas);
        assertFalse(userService.toResponseDTO(lucas).isCadastroCompleto());
        assertThrows(CadastroIncompletoException.class, () -> agendamentoService.criar(reserva(perfilAna), lucas));
        assertThrows(CadastroIncompletoException.class, () -> conversationService.criar(perfilAna.getId(), lucas));
        assertThrows(CadastroIncompletoException.class, () -> pedidoService.criar(
            PedidoRequestDTO.builder().categoria("ELETRICISTA").build(), lucas));
        assertDoesNotThrow(() -> prestadorService.listarAtivos(null, lucas));
    }

    // ---------------- cliente <-> profissional ----------------

    @Test
    void virarProfissionalNaoLiberaNadaSemOsDados() {
        Conversation conversa = conversationRepository.findByClienteAndPrestador(lucas, perfilAna).orElseGet(() ->
            conversationRepository.save(Conversation.builder().cliente(lucas).prestador(perfilAna).build()));
        Agendamento contratado = agendamento(perfilAna, lucas, Agendamento.Status.CONFIRMADO, 3);

        UserResponseDTO r = userService.update(lucas.getId(), UserRequestDTO.builder().role("PRESTADOR").build());
        assertEquals("Prestador de Serviço", r.getRole());
        assertFalse(r.isCadastroCompleto());

        // nem pelo lado de cliente que ele tinha antes
        assertThrows(CadastroIncompletoException.class, () -> messageService.enviar(conversa.getId(), mensagem("oi"), lucas));
        assertThrows(BusinessException.class, () -> agendamentoService.criar(reserva(perfilAna), lucas));
        assertThrows(BusinessException.class, () -> pedidoService.criar(PedidoRequestDTO.builder().categoria("PINTOR").build(), lucas));
        assertThrows(BusinessException.class, () -> userService.update(lucas.getId(),
            UserRequestDTO.builder().role("CONSUMIDOR").build()), "não volta a ser cliente para fugir do bloqueio");

        // o que ele já tinha contratado não some da agenda, e dá para cancelar
        List<AgendamentoResponseDTO> meus = agendamentoService.listarMeus(lucas);
        assertTrue(meus.stream().anyMatch(a -> a.getId().equals(contratado.getId())));
        assertDoesNotThrow(() -> agendamentoService.cancelar(contratado.getId(), lucas));
    }

    @Test
    void profissionalCompletoNaoContrataPelaApi() {
        completar(novo, perfilNovo);
        assertThrows(BusinessException.class, () -> agendamentoService.criar(reserva(perfilNovo), ana));
        assertThrows(BusinessException.class, () -> pedidoService.criar(PedidoRequestDTO.builder().categoria("PINTOR").build(), ana));
    }

    // ---------------- etapas do agendamento ----------------

    @Test
    void semAceiteNaoExisteFalta() {
        Agendamento a = agendamento(perfilAna, lucas, Agendamento.Status.PENDENTE, -1);
        assertThrows(BusinessException.class, () -> agendamentoService.registrarFalta(a.getId(), lucas));
        a.setStatus(Agendamento.Status.CONFIRMADO);
        assertDoesNotThrow(() -> agendamentoService.registrarFalta(a.getId(), lucas));
    }

    @Test
    void servicoDeAmanhaNaoPodeSerConcluidoHoje() {
        Agendamento a = agendamento(perfilAna, lucas, Agendamento.Status.CONFIRMADO, 1);
        AgendamentoRequestDTO concluir = AgendamentoRequestDTO.builder().status("CONCLUIDO").build();
        assertThrows(BusinessException.class, () -> agendamentoService.atualizar(a.getId(), concluir, ana));
    }

    @Test
    void videoSoEmAgendamentoConfirmado() {
        Agendamento a = agendamento(perfilAna, lucas, Agendamento.Status.PENDENTE, 1);
        assertThrows(BusinessException.class, () -> videoCallService.criar(a.getId(), lucas));
        a.setStatus(Agendamento.Status.CONFIRMADO);
        assertDoesNotThrow(() -> videoCallService.criar(a.getId(), lucas));
    }

    @Test
    void ligarEDesligarOAnuncioNaoApagaAFoto() {
        perfilAna.setFotoPerfil("/uploads/ana.jpg");
        prestadorRepository.save(perfilAna);
        PrestadorResponseDTO r = prestadorService.atualizar(perfilAna.getId(),
            PrestadorRequestDTO.builder().ativo(false).build(), ana);
        assertEquals("/uploads/ana.jpg", r.getFotoPerfil());
    }

    // ---------------- contrato HTTP que a tela usa ----------------

    @Test
    void bloqueioResponde409ComCodigoENuncaUm403QueDeslogaria() throws Exception {
        String bearer = "Bearer " + contaNova.getToken();
        Conversation conversa = conversationRepository.save(
            Conversation.builder().cliente(lucas).prestador(perfilNovo).build());

        mvc.perform(post("/api/conversas/" + conversa.getId() + "/mensagens").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"oi\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CADASTRO_INCOMPLETO"))
            .andExpect(jsonPath("$.pendencias.length()").value(4))
            .andExpect(jsonPath("$.message").exists());

        // navegar continua liberado
        for (String rota : List.of("/api/auth/me", "/api/prestadores", "/api/prestadores/me", "/api/agendamentos/me",
                "/api/conversas/prestador", "/api/pedidos/abertos", "/api/notificacoes")) {
            mvc.perform(get(rota).header("Authorization", bearer)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/auth/me").header("Authorization", bearer))
            .andExpect(jsonPath("$.cadastroCompleto").value(false))
            .andExpect(jsonPath("$.role").value("Prestador de Serviço"));

        // mandar "cadastroCompleto": true no corpo não muda nada
        mvc.perform(put("/api/users/" + novo.getId()).header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\",\"cadastroCompleto\":true}"))
            .andExpect(jsonPath("$.cadastroCompleto").value(false));
    }

    @Test
    void semTokenNenhumaAcaoPassa() throws Exception {
        String corpo = "{}";
        mvc.perform(post("/api/agendamentos").contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isForbidden());
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isForbidden());
        mvc.perform(post("/api/video-calls").contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isForbidden());
        mvc.perform(post("/api/conversas/" + UUID.randomUUID())).andExpect(status().isForbidden());
        mvc.perform(put("/api/equipe/" + UUID.randomUUID())).andExpect(status().isForbidden());
        mvc.perform(put("/api/prestadores/me/disponibilidade").contentType(MediaType.APPLICATION_JSON).content("[]"))
            .andExpect(status().isForbidden());
    }
}
