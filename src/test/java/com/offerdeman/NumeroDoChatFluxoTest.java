package com.offerdeman;

import com.offerdeman.dto.MessageRequestDTO;
import com.offerdeman.model.*;
import com.offerdeman.repository.*;
import com.offerdeman.security.JwtService;
import com.offerdeman.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Número no ícone do Chat: conta conversas com mensagem nova e diminui quando a conversa é aberta. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.audit.file-enabled=false")
class NumeroDoChatFluxoTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PrestadorRepository prestadorRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ChamadoSuporteRepository chamadoSuporteRepository;
    @Autowired private ConversationService conversationService;
    @Autowired private MessageService messageService;
    @Autowired private NotificationService notificationService;
    @Autowired private JwtService jwtService;

    private User lucas, fernanda, ana;
    private UUID conversaLucas, conversaFernanda;

    @BeforeEach
    void duasConversasComAna() {
        lucas = userRepository.findByEmail("lucas@email.com").orElseThrow();
        fernanda = userRepository.findByEmail("fernanda@email.com").orElseThrow();
        ana = userRepository.findByEmail("ana@email.com").orElseThrow();
        notificationRepository.deleteByUsuario(ana);
        UUID prestadorAna = prestadorRepository.findByUsuario(ana).orElseThrow().getId();
        conversaLucas = conversationService.criar(prestadorAna, lucas).getId();
        conversaFernanda = conversationService.criar(prestadorAna, fernanda).getId();
    }

    private void enviar(UUID conversa, User quem, String texto) {
        MessageRequestDTO dto = new MessageRequestDTO();
        dto.setContent(texto);
        messageService.enviar(conversa, dto, quem);
    }

    @Test
    void contaConversasENaoMensagensEDiminuiAoAbrir() {
        assertEquals(0, notificationService.conversasNovas(ana));

        enviar(conversaLucas, lucas, "Oi, Ana");
        enviar(conversaLucas, lucas, "Você atende sábado?");
        assertEquals(1, notificationService.conversasNovas(ana), "duas mensagens da mesma pessoa = uma conversa");

        enviar(conversaFernanda, fernanda, "Bom dia");
        assertEquals(2, notificationService.conversasNovas(ana));

        notificationService.marcarConversaLida(conversaLucas, ana);
        assertEquals(1, notificationService.conversasNovas(ana));
        assertEquals(1, notificationService.naoLidas(ana), "o sininho acompanha");

        enviar(conversaLucas, lucas, "Ainda está aí?");
        assertEquals(2, notificationService.conversasNovas(ana), "mensagem nova volta a contar");
    }

    @Test
    void outrosAvisosNaoContamEOSuporteConta() {
        notificationService.criar(ana, "AGENDAMENTO", "Novo serviço agendado", "/pages/agendamentos.html");
        notificationService.criar(ana, "DENUNCIA", "Aviso sem link", null);
        assertEquals(0, notificationService.conversasNovas(ana));

        ChamadoSuporte chamado = chamadoSuporteRepository.save(ChamadoSuporte.builder()
            .usuario(ana).nomeSolicitante(ana.getName()).emailSolicitante(ana.getEmail())
            .tipo(ChamadoSuporte.Tipo.ATENDIMENTO_DENUNCIA).descricao("Teste")
            .status(ChamadoSuporte.Status.RESPONDIDO).ultimaAtualizacao(AntiFuroRegras.agora()).build());
        notificationService.criar(ana, "SUPORTE", "Suporte respondeu", "/pages/chat.html?suporte=" + chamado.getId());
        assertEquals(1, notificationService.conversasNovas(ana));

        notificationService.marcarConversaLida(chamado.getId(), ana);
        assertEquals(0, notificationService.conversasNovas(ana));
        assertEquals(2, notificationService.naoLidas(ana), "os outros avisos continuam não lidos");
    }

    @Test
    void conversaExcluidaNaoDeixaNumeroPreso() {
        enviar(conversaLucas, lucas, "Oi, Ana");
        conversationService.deletar(conversaLucas, lucas);
        assertEquals(0, notificationService.conversasNovas(ana));
    }

    @Test
    void pelaApiCadaUmSoVeEMarcaOsProprios() throws Exception {
        enviar(conversaLucas, lucas, "Oi, Ana");
        String tokenAna = "Bearer " + jwtService.generateToken(ana.getId().toString(), ana.getRole().name());
        String tokenFernanda = "Bearer " + jwtService.generateToken(fernanda.getId().toString(), fernanda.getRole().name());

        // outra pessoa tentando marcar a conversa da Ana não muda nada para a Ana
        mockMvc.perform(put("/api/notificacoes/conversas/" + conversaLucas + "/lidas").header("Authorization", tokenFernanda))
            .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notificacoes/conversas-novas").header("Authorization", tokenAna))
            .andExpect(status().isOk()).andExpect(content().string("1"));

        mockMvc.perform(put("/api/notificacoes/conversas/" + conversaLucas + "/lidas").header("Authorization", tokenAna))
            .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notificacoes/conversas-novas").header("Authorization", tokenAna))
            .andExpect(content().string("0"));

        mockMvc.perform(get("/api/notificacoes/conversas-novas")).andExpect(status().is4xxClientError());
    }
}
