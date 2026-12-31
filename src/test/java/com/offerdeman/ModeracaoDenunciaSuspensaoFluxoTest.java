package com.offerdeman;

import com.offerdeman.dto.*;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ContaSuspensaException;
import com.offerdeman.exception.ConteudoOfensivoException;
import com.offerdeman.model.*;
import com.offerdeman.repository.*;
import com.offerdeman.security.JwtService;
import com.offerdeman.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.audit.file-enabled=false")
class ModeracaoDenunciaSuspensaoFluxoTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PrestadorRepository prestadorRepository;
    @Autowired private ConversationRepository conversationRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private AdminAuditLogRepository auditLogRepository;
    @Autowired private DenunciaConversaRepository denunciaRepository;
    @Autowired private ConversationService conversationService;
    @Autowired private MessageService messageService;
    @Autowired private DenunciaService denunciaService;
    @Autowired private AdminService adminService;
    @Autowired private AuthService authService;
    @Autowired private CadastroService cadastroService;
    @Autowired private SuporteService suporteService;
    @Autowired private JwtService jwtService;

    @Test
    void denunciaConversaProtegeProvasENotificaAdminEGravaAuditoria() {
        User admin = userRepository.findByEmail("admin@offerdeman.com").orElseThrow();
        User cliente = userRepository.findByEmail("lucas@email.com").orElseThrow();
        User pedroUser = userRepository.findByEmail("pedro@email.com").orElseThrow();
        User anaUser = userRepository.findByEmail("ana@email.com").orElseThrow();
        Prestador ana = prestadorRepository.findByUsuario(anaUser).orElseThrow();

        // Cria conversa entre lucas e ana
        Conversation conv = conversationRepository.findByClienteAndPrestador(cliente, ana)
            .orElseGet(() -> conversationRepository.save(Conversation.builder().cliente(cliente).prestador(ana).build()));

        // Terceiro fora da conversa não pode denunciar
        DenunciaRequestDTO req = new DenunciaRequestDTO();
        req.setMotivo("GOLPE_OU_FRAUDE");
        req.setDescricao("Pediu código do WhatsApp e sinal adiantado por Pix fora da plataforma.");
        assertThrows(BusinessException.class, () -> denunciaService.denunciarConversa(conv.getId(), req, pedroUser));

        // Participante denuncia com sucesso
        AdminDTOs.DenunciaItemDTO criada = denunciaService.denunciarConversa(conv.getId(), req, cliente);
        assertEquals("ABERTA", criada.getStatus());
        assertEquals("GOLPE_OU_FRAUDE", criada.getMotivo());
        assertEquals(anaUser.getEmail(), criada.getDenunciadoEmail());

        // Anti-flood: não permite segunda denúncia aberta na mesma conversa pelo mesmo usuário
        assertThrows(BusinessException.class, () -> denunciaService.denunciarConversa(conv.getId(), req, cliente));

        // Anti-trapaça: infrator não pode apagar a conversa enquanto a denúncia está aberta
        assertThrows(BusinessException.class, () -> conversationService.deletar(conv.getId(), anaUser));

        // Admin recebeu notificação automática e lista a denúncia
        assertTrue(notificationRepository.findByUsuarioOrderByCreatedAtDesc(admin).stream()
            .anyMatch(n -> "DENUNCIA".equals(n.getTipo())));
        List<AdminDTOs.DenunciaItemDTO> abertas = adminService.listarDenuncias(admin, "ABERTA");
        assertTrue(abertas.stream().anyMatch(d -> d.getId().equals(criada.getId())));

        // Admin resolve a denúncia e ação é auditada com IP
        ResolverDenunciaRequestDTO res = new ResolverDenunciaRequestDTO();
        res.setStatus("RESOLVIDA");
        res.setObservacaoAdmin("Analisamos as mensagens e aplicamos medidas cabíveis.");
        AdminDTOs.DenunciaItemDTO resolvida = adminService.tratarDenuncia(
            criada.getId(), res, admin, "10.20.30.40", "JUnit");
        assertEquals("RESOLVIDA", resolvida.getStatus());

        assertTrue(auditLogRepository.findTop200ByOrderByCreatedAtDesc().stream()
            .anyMatch(l -> "TRATAR_DENUNCIA".equals(l.getAcao()) && "10.20.30.40".equals(l.getIpAddress())));
    }

    @Test
    void suspensaoTemporariaBloqueiaLoginTokenAtivoEBuscasEDepoisLibera() throws Exception {
        User admin = userRepository.findByEmail("admin@offerdeman.com").orElseThrow();
        User anaUser = userRepository.findByEmail("ana@email.com").orElseThrow();
        Prestador ana = prestadorRepository.findByUsuario(anaUser).orElseThrow();

        // Emite token válido antes da suspensão
        String tokenAna = jwtService.generateToken(anaUser.getId().toString(), anaUser.getRole().name());

        // Duração acima de 6 meses ou inválida é recusada
        SuspenderUsuarioRequestDTO invalida = new SuspenderUsuarioRequestDTO();
        invalida.setDuracao("365_DIAS");
        invalida.setMotivo("Tentativa de suspensão maior que 6 meses.");
        assertThrows(BusinessException.class,
            () -> adminService.suspenderUsuario(anaUser.getId(), invalida, admin, "127.0.0.1", "JUnit"));

        // Auto-suspensão de admin é bloqueada
        SuspenderUsuarioRequestDTO auto = new SuspenderUsuarioRequestDTO();
        auto.setDuracao("DOIS_DIAS");
        auto.setMotivo("Teste auto-suspensão");
        assertThrows(BusinessException.class,
            () -> adminService.suspenderUsuario(admin.getId(), auto, admin, "127.0.0.1", "JUnit"));

        // Valida as 4 durações permitidas (2 dias, 1 semana, 1 mês, 6 meses)
        assertEquals(2, SuspensaoRegras.Duracao.deCodigo("DOIS_DIAS").getDias());
        assertEquals(7, SuspensaoRegras.Duracao.deCodigo("UMA_SEMANA").getDias());
        assertEquals(30, SuspensaoRegras.Duracao.deCodigo("UM_MES").getDias());
        assertEquals(180, SuspensaoRegras.Duracao.deCodigo("SEIS_MESES").getDias());

        // Suspende Ana por 1 semana
        SuspenderUsuarioRequestDTO susp = new SuspenderUsuarioRequestDTO();
        susp.setDuracao("UMA_SEMANA");
        susp.setMotivo("Comportamento abusivo comprovado em denúncia.");
        AdminDTOs.UserItemDTO suspensa = adminService.suspenderUsuario(
            anaUser.getId(), susp, admin, "192.168.1.50", "JUnit");
        assertTrue(suspensa.isSuspenso());
        assertNotNull(suspensa.getSuspensoAteFormatado());
        assertEquals("Comportamento abusivo comprovado em denúncia.", suspensa.getMotivoSuspensao());

        // Prestadora suspensa sai imediatamente do atendimento/buscas
        assertFalse(cadastroService.estaAtendendo(ana));

        // Login retorna ContaSuspensaException com motivo e previsão
        LoginRequestDTO loginAna = new LoginRequestDTO();
        loginAna.setEmail("ana@email.com");
        loginAna.setPassword("123456");
        ContaSuspensaException ex = assertThrows(ContaSuspensaException.class,
            () -> authService.login(loginAna, "192.168.1.99"));
        assertEquals("Comportamento abusivo comprovado em denúncia.", ex.getMotivo());
        assertNotNull(ex.getTempoRestante());

        // Token JWT antigo da conta suspensa é bloqueado imediatamente pelo filtro (HTTP 403 CONTA_SUSPENSA)
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + tokenAna))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value("CONTA_SUSPENSA"))
            .andExpect(jsonPath("$.motivo").value("Comportamento abusivo comprovado em denúncia."))
            .andExpect(jsonPath("$.suporteEmail").value(ContaSuspensaException.SUPORTE_EMAIL));

        // Admin remove a suspensão -> conta volta a funcionar normalmente
        AdminDTOs.UserItemDTO liberada = adminService.removerSuspensao(anaUser.getId(), admin, "192.168.1.50", "JUnit");
        assertFalse(liberada.isSuspenso());
        assertTrue(cadastroService.estaAtendendo(ana));
        assertNotNull(authService.login(loginAna, "192.168.1.99").getToken());

        // Liberação automática quando prazo já passou
        anaUser.setSuspensoAte(AntiFuroRegras.agora().minusMinutes(5));
        userRepository.save(anaUser);
        assertFalse(anaUser.estaSuspenso(AntiFuroRegras.agora()));
        assertTrue(cadastroService.estaAtendendo(ana));
    }

    @Test
    void chatBloqueiaPalavraoEAbreviacaoMasPermiteMensagemNormal() {
        User cliente = userRepository.findByEmail("lucas@email.com").orElseThrow();
        User anaUser = userRepository.findByEmail("ana@email.com").orElseThrow();
        Prestador ana = prestadorRepository.findByUsuario(anaUser).orElseThrow();

        Conversation conv = conversationRepository.findByClienteAndPrestador(cliente, ana)
            .orElseGet(() -> conversationRepository.save(Conversation.builder().cliente(cliente).prestador(ana).build()));
        int antes = messageRepository.findByConversationOrderByTimestampAsc(conv).size();

        MessageRequestDTO ofensiva = new MessageRequestDTO();
        ofensiva.setContent("vsf seu fdp");
        assertThrows(ConteudoOfensivoException.class, () -> messageService.enviar(conv.getId(), ofensiva, cliente));

        MessageRequestDTO espacada = new MessageRequestDTO();
        espacada.setContent("f d p vai se f0d3r");
        assertThrows(ConteudoOfensivoException.class, () -> messageService.enviar(conv.getId(), espacada, cliente));

        // Nenhuma mensagem ofensiva foi gravada
        assertEquals(antes, messageRepository.findByConversationOrderByTimestampAsc(conv).size());

        // Mensagem normal com "fds" e "custo" passa perfeitamente
        MessageRequestDTO normal = new MessageRequestDTO();
        normal.setContent("Olá! Rola fazer o serviço no fds? Qual o custo total?");
        MessageResponseDTO salva = messageService.enviar(conv.getId(), normal, cliente);
        assertNotNull(salva.getId());
        assertEquals(antes + 1, messageRepository.findByConversationOrderByTimestampAsc(conv).size());
    }

    @Test
    void usuarioComumNaoPodeAcessarRotasDeDenunciaOuSuspensaoDoAdmin() throws Exception {
        User cliente = userRepository.findByEmail("lucas@email.com").orElseThrow();
        String tokenCliente = jwtService.generateToken(cliente.getId().toString(), cliente.getRole().name());

        mockMvc.perform(get("/api/admin/denuncias").header("Authorization", "Bearer " + tokenCliente))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/usuarios/" + cliente.getId() + "/suspender")
                .header("Authorization", "Bearer " + tokenCliente)
                .contentType("application/json")
                .content("{\"duracao\":\"DOIS_DIAS\",\"motivo\":\"tentativa indevida\"}"))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/suporte/chamados").header("Authorization", "Bearer " + tokenCliente))
            .andExpect(status().isForbidden());
    }

    @Test
    void relatorioSuporteChegaAoAdminPermiteRespostaNoChatENotificaCliente() throws Exception {
        User admin = userRepository.findByEmail("admin@offerdeman.com").orElseThrow();
        User cliente = userRepository.findByEmail("lucas@email.com").orElseThrow();
        User outro = userRepository.findByEmail("ana@email.com").orElseThrow();

        // Cliente envia relatório pelo suporte interno (ajuda.html)
        SuporteDTOs.CriarChamadoRequest req = new SuporteDTOs.CriarChamadoRequest();
        req.setTipo("COBRANCA_INDEVIDA");
        req.setDescricao("O prestador cobrou valor diferente do combinado no orçamento.");
        SuporteDTOs.ChamadoItemDTO criado = suporteService.criarChamado(req, cliente, "127.0.0.1");
        assertEquals("ABERTO", criado.getStatus());

        // Chegou na lista do admin e no resumo + notificação para o admin
        assertTrue(suporteService.listarTodosAdmin(admin, "ABERTO").stream()
            .anyMatch(c -> c.getId().equals(criado.getId())));
        assertTrue(adminService.obterResumo(admin, "127.0.0.1").getChamadosSuporteAbertos() >= 1);
        assertTrue(notificationRepository.findByUsuarioOrderByCreatedAtDesc(admin).stream()
            .anyMatch(n -> "DENUNCIA".equals(n.getTipo()) && n.getMensagem().contains("relatório de suporte")));

        // Terceiro não consegue ler ou responder chamado de outro usuário
        assertThrows(BusinessException.class, () -> suporteService.listarMensagensUsuario(criado.getId(), outro));

        // Admin responde no chat de suporte -> chega nas mensagens do cliente e no sininho dele
        SuporteDTOs.EnviarMensagemRequest respAdm = new SuporteDTOs.EnviarMensagemRequest();
        respAdm.setConteudo("Olá Lucas! Recebemos seu relatório e já estamos verificando o caso.");
        SuporteDTOs.MensagemItemDTO msgAdm = suporteService.responderChamadoAdmin(
            criado.getId(), respAdm, admin, "10.0.0.7", "JUnit");
        assertTrue(msgAdm.isDeAdmin());

        assertTrue(notificationRepository.findByUsuarioOrderByCreatedAtDesc(cliente).stream()
            .anyMatch(n -> "SUPORTE".equals(n.getTipo()) && n.getLink().contains("suporte=" + criado.getId())));
        assertTrue(auditLogRepository.findTop200ByOrderByCreatedAtDesc().stream()
            .anyMatch(l -> "RESPONDER_SUPORTE".equals(l.getAcao()) && "10.0.0.7".equals(l.getIpAddress())));

        // Cliente responde de volta no chat de suporte (passa pelo filtro anti-palavrão!)
        SuporteDTOs.EnviarMensagemRequest ofensa = new SuporteDTOs.EnviarMensagemRequest();
        ofensa.setConteudo("vsf seu fdp");
        assertThrows(ConteudoOfensivoException.class,
            () -> suporteService.enviarMensagemUsuario(criado.getId(), ofensa, cliente));

        SuporteDTOs.EnviarMensagemRequest respCli = new SuporteDTOs.EnviarMensagemRequest();
        respCli.setConteudo("Obrigado pelo retorno rápido! Enviei os detalhes combinados.");
        suporteService.enviarMensagemUsuario(criado.getId(), respCli, cliente);

        List<SuporteDTOs.MensagemItemDTO> historico = suporteService.listarMensagensUsuario(criado.getId(), cliente);
        assertEquals(3, historico.size());

        // Visitante / conta suspensa sem token consegue enviar contestação via POST público /api/suporte/chamados
        mockMvc.perform(post("/api/suporte/chamados")
                .contentType("application/json")
                .content("{\"tipo\":\"CONTESTACAO_SUSPENSAO\",\"nome\":\"Visitante Teste\",\"email\":\"visitante@teste.com\",\"descricao\":\"Gostaria de solicitar revisão da suspensão da minha conta.\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("ABERTO"))
            .andExpect(jsonPath("$.tipo").value("CONTESTACAO_SUSPENSAO"));
    }
}
