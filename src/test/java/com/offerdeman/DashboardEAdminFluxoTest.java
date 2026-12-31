package com.offerdeman;

import com.offerdeman.dto.*;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.model.*;
import com.offerdeman.repository.*;
import com.offerdeman.security.JwtService;
import com.offerdeman.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testes completos de integridade, segurança e anti-trapaça do Dashboard do Prestador (Níveis + Movimentações)
 * e do Painel Master do Administrador (CRUD sem perda de dados, acesso a conversas e auditoria imutável com IP).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.audit.file-enabled=false")
class DashboardEAdminFluxoTest {

    @Autowired MockMvc mvc;
    @Autowired JwtService jwtService;
    @Autowired AuthService authService;
    @Autowired PrestadorDashboardService dashboardService;
    @Autowired AdminService adminService;
    @Autowired UserRepository userRepository;
    @Autowired PrestadorRepository prestadorRepository;
    @Autowired AgendamentoRepository agendamentoRepository;
    @Autowired PedidoRepository pedidoRepository;
    @Autowired ConversationRepository conversationRepository;
    @Autowired AdminAuditLogRepository auditLogRepository;

    User admin;
    User ana;
    User lucas;
    Prestador perfilAna;

    String tokenAdmin;
    String tokenAna;
    String tokenLucas;

    @BeforeEach
    void preparar() {
        admin = userRepository.findByEmail("admin@offerdeman.com").orElseThrow();
        ana = userRepository.findByEmail("ana@email.com").orElseThrow();
        lucas = userRepository.findByEmail("lucas@email.com").orElseThrow();
        perfilAna = prestadorRepository.findByUsuario(ana).orElseThrow();

        tokenAdmin = "Bearer " + jwtService.generateToken(admin.getId().toString(), admin.getRole().name());
        tokenAna = "Bearer " + jwtService.generateToken(ana.getId().toString(), ana.getRole().name());
        tokenLucas = "Bearer " + jwtService.generateToken(lucas.getId().toString(), lucas.getRole().name());
    }

    @Test
    void daviDeTesteTemMuitosServicosEOValorAcumuladoCerto() {
        User davi = userRepository.findByEmail("davi@email.com").orElseThrow();
        PrestadorDashboardDTO painel = dashboardService.montarDashboard(davi, null, null);
        assertEquals(60, painel.getServicosConcluidosTotal());
        assertEquals(0, new BigDecimal("52876").compareTo(painel.getMovimentacaoTotal()));
        assertEquals("OURO", painel.getNivel());
    }

    // ---------------- Regras de Nível e Saudação ----------------

    @Test
    void regrasDeNivelBronzePrataOuroEDiamanteExclusivo() {
        assertEquals("Bom dia", PrestadorNivelRegras.saudacaoPorHorario(LocalTime.of(8, 30)));
        assertEquals("Boa tarde", PrestadorNivelRegras.saudacaoPorHorario(LocalTime.of(14, 0)));
        assertEquals("Boa noite", PrestadorNivelRegras.saudacaoPorHorario(LocalTime.of(20, 0)));
        assertEquals("Boa noite", PrestadorNivelRegras.saudacaoPorHorario(LocalTime.of(2, 0)));

        assertEquals("BRONZE", PrestadorNivelRegras.avaliar(false, 1, 5.0, 100, 100).codigo());
        assertEquals("PRATA", PrestadorNivelRegras.avaliar(false, 4, 4.2, 85, 90).codigo());
        assertEquals("OURO", PrestadorNivelRegras.avaliar(false, 12, 4.8, 95, 85).codigo());
        // Mesmo com 100 serviços e nota 5, sem selo Verificado da plataforma NUNCA vira Diamante
        assertEquals("OURO", PrestadorNivelRegras.avaliar(false, 100, 5.0, 100, 100).codigo());
        // Com selo Verificado da plataforma -> Diamante
        assertEquals("DIAMANTE", PrestadorNivelRegras.avaliar(true, 0, 0.0, null, null).codigo());
    }

    // ---------------- Dashboard do Prestador ----------------

    @Test
    void dashboardPrestadorCalculaMovimentacoesDoMesEAvaliacoesReais() {
        LocalDate hoje = AntiFuroRegras.agora().toLocalDate();
        agendamentoRepository.save(Agendamento.builder()
            .prestador(perfilAna)
            .cliente(lucas)
            .data(hoje)
            .horaInicio(LocalTime.of(9, 0))
            .horaFim(LocalTime.of(10, 0))
            .status(Agendamento.Status.CONCLUIDO)
            .valorCombinado(new BigDecimal("220.00"))
            .prestadorCompareceu(true)
            .clienteCompareceu(true)
            .build());
        // Cancelado não deve entrar nas movimentações
        agendamentoRepository.save(Agendamento.builder()
            .prestador(perfilAna)
            .cliente(lucas)
            .data(hoje)
            .horaInicio(LocalTime.of(11, 0))
            .horaFim(LocalTime.of(12, 0))
            .status(Agendamento.Status.CANCELADO)
            .valorCombinado(new BigDecimal("999.00"))
            .build());

        PrestadorDashboardDTO dash = dashboardService.montarDashboard(ana, hoje.getMonthValue(), hoje.getYear());
        assertEquals("Ana Oliveira", dash.getNomePrestador());
        assertTrue(List.of("Bom dia", "Boa tarde", "Boa noite").contains(dash.getSaudacao()));
        assertTrue(dash.getMovimentacaoMes().compareTo(new BigDecimal("220.00")) >= 0);
        assertTrue(dash.getClientesAtendidosMes() >= 1);
        assertFalse(dash.getAvaliacoes().isEmpty(), "Avaliações reais do prestador devem aparecer");
        assertEquals("PRATA", dash.getNivel(), "Ana tem pedidos concluídos e nota >= 4,0 mas não é verificada");

        // Cliente não acessa dashboard de prestador
        assertThrows(BusinessException.class, () -> dashboardService.montarDashboard(lucas, null, null));
    }

    @Test
    void prestadorNaoConsegueAutoVerificarNemExcluirAvaliacao() throws Exception {
        // Tentar passar verificado=true no PUT do próprio perfil é ignorado
        mvc.perform(put("/api/prestadores/" + perfilAna.getId())
                .header("Authorization", tokenAna)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"descricao\":\"Tentando burlar\",\"verificado\":true,\"nivel\":\"DIAMANTE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.verificado").value(false));

        // Tentar usar rota admin como prestador -> 403 Forbidden
        mvc.perform(patch("/api/admin/prestadores/" + perfilAna.getId() + "/verificar")
                .header("Authorization", tokenAna)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"verificado\":true}"))
            .andExpect(status().isForbidden());
    }

    // ---------------- Bloqueio estrito do Painel Master ----------------

    @Test
    void rotasAdminBloqueiamVisitantesClientesEPrestadores() throws Exception {
        for (String rota : List.of("/api/admin/resumo", "/api/admin/usuarios", "/api/admin/conversas", "/api/admin/logs")) {
            mvc.perform(get(rota)).andExpect(status().isForbidden());
            mvc.perform(get(rota).header("Authorization", tokenLucas)).andExpect(status().isForbidden());
            mvc.perform(get(rota).header("Authorization", tokenAna)).andExpect(status().isForbidden());
            mvc.perform(get(rota).header("Authorization", tokenAdmin)).andExpect(status().isOk());
        }
    }

    // ---------------- Poderes do Admin + Preservação de Dados + Auditoria com IP ----------------

    @Test
    void adminTrocaGmailESenhaSemPerderDadosEGravaLogSemVazarSenha() {
        long pedidosAntes = pedidoRepository.findByCliente(lucas).size();
        String novoGmail = "lucas.novo." + UUID.randomUUID().toString().substring(0, 6) + "@gmail.com";
        String senhaSecreta = "NovaSenhaSuperForte99";

        AdminDTOs.UserItemDTO atualizado = adminService.atualizarUsuario(lucas.getId(),
            AdminUpdateUserRequestDTO.builder().email(novoGmail).novaSenha(senhaSecreta).build(),
            admin, "198.51.100.42", "JUnit-Agent");

        assertEquals(novoGmail, atualizado.getEmail());
        User lucasAtual = userRepository.findById(lucas.getId()).orElseThrow();
        assertNotNull(lucasAtual.getSenhaAlteradaEm(), "Sessões antigas devem ser derrubadas");
        assertEquals(pedidosAntes, pedidoRepository.findByCliente(lucasAtual).size(), "Pedidos preservados");

        // Login com o novo Gmail e nova senha funciona
        AuthResponseDTO login = authService.login(new LoginRequestDTO(novoGmail, senhaSecreta), "198.51.100.42");
        assertNotNull(login.getToken());

        // Log gravado com IP e SEM vazar a senha em texto puro
        List<AdminAuditLog> logs = auditLogRepository.findTop200ByOrderByCreatedAtDesc();
        AdminAuditLog logEdicao = logs.stream().filter(l -> "EDITAR_USUARIO".equals(l.getAcao())).findFirst().orElseThrow();
        assertEquals("198.51.100.42", logEdicao.getIpAddress());
        assertFalse(logEdicao.getDetalhes().contains(senhaSecreta), "Log de auditoria nunca pode conter senha");
    }

    @Test
    void adminDaVerificadoDiamanteCriaNovoAdminLeConversaEExcluiUsuarioComAuditoria() {
        // 1. Dar Verificado -> promove Ana para DIAMANTE
        AdminDTOs.UserItemDTO anaVerif = adminService.verificarPrestador(
            perfilAna.getId(), true, admin, "203.0.113.10", "Browser");
        assertTrue(anaVerif.isVerificado());
        assertEquals("DIAMANTE", anaVerif.getNivel());

        // 2. Criar novo administrador
        String emailNovoAdmin = "socio-" + UUID.randomUUID().toString().substring(0, 6) + "@offerdeman.com";
        AdminDTOs.UserItemDTO novoAdmin = adminService.criarUsuario(AdminCreateUserRequestDTO.builder()
            .name("Sócio Master")
            .email(emailNovoAdmin)
            .password("AdminForte123")
            .role("ROLE_ADMIN")
            .build(), admin, "203.0.113.10", "Browser");
        assertEquals("ROLE_ADMIN", novoAdmin.getRole());

        // 3. Ler conversas e mensagens -> grava auditoria com IP
        List<AdminDTOs.ConversaItemDTO> convs = adminService.listarConversas(admin, "203.0.113.10", "Browser");
        assertFalse(convs.isEmpty());
        List<MessageResponseDTO> msgs = adminService.lerMensagensConversa(convs.get(0).getId(), admin, "203.0.113.10", "Browser");
        assertFalse(msgs.isEmpty());

        // 4. Proteção anti-auto-sabotagem: admin não pode se excluir nem se desativar
        assertThrows(BusinessException.class, () -> adminService.excluirUsuario(admin.getId(), admin, "203.0.113.10", "Browser"));
        assertThrows(BusinessException.class, () -> adminService.atualizarUsuario(admin.getId(),
            AdminUpdateUserRequestDTO.builder().active(false).build(), admin, "203.0.113.10", "Browser"));

        // 5. Excluir usuário com dados vinculados sem erro de FK
        adminService.excluirUsuario(lucas.getId(), admin, "203.0.113.10", "Browser");
        assertTrue(userRepository.findById(lucas.getId()).isEmpty());

        // Confirma que todas as ações foram gravadas na auditoria com o IP
        List<String> acoesGravadas = auditLogRepository.findTop200ByOrderByCreatedAtDesc().stream()
            .map(AdminAuditLog::getAcao).toList();
        assertTrue(acoesGravadas.contains("VERIFICAR_PRESTADOR"));
        assertTrue(acoesGravadas.contains("CRIAR_ADMIN"));
        assertTrue(acoesGravadas.contains("VISUALIZAR_CONVERSAS"));
        assertTrue(acoesGravadas.contains("VISUALIZAR_MENSAGENS_CONVERSA"));
        assertTrue(acoesGravadas.contains("EXCLUIR_USUARIO"));
    }
}
