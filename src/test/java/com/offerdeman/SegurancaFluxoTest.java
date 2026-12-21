package com.offerdeman;

import com.offerdeman.dto.AgendamentoRequestDTO;
import com.offerdeman.dto.AuthResponseDTO;
import com.offerdeman.dto.LoginRequestDTO;
import com.offerdeman.dto.PedidoRequestDTO;
import com.offerdeman.dto.PedidoResponseDTO;
import com.offerdeman.dto.PrestadorResponseDTO;
import com.offerdeman.dto.RegisterRequestDTO;
import com.offerdeman.dto.ReviewRequestDTO;
import com.offerdeman.dto.UserRequestDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.MuitasTentativasException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.DisponibilidadePrestador;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.DisponibilidadePrestadorRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.service.AgendamentoService;
import com.offerdeman.service.AntiFuroRegras;
import com.offerdeman.service.AuthService;
import com.offerdeman.service.PedidoService;
import com.offerdeman.service.PrestadorService;
import com.offerdeman.service.ReviewService;
import com.offerdeman.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regras de segurança que dependem do banco (cada teste desfaz o que gravou). */
@SpringBootTest
@Transactional
class SegurancaFluxoTest {

    @Autowired AgendamentoService agendamentoService;
    @Autowired ReviewService reviewService;
    @Autowired PedidoService pedidoService;
    @Autowired PrestadorService prestadorService;
    @Autowired UserService userService;
    @Autowired AuthService authService;
    @Autowired AgendamentoRepository agendamentoRepository;
    @Autowired DisponibilidadePrestadorRepository disponibilidadeRepository;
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

    private Agendamento agendamento(User quemContrata, Agendamento.Status status) {
        return agendamentoRepository.save(Agendamento.builder()
            .prestador(prestador).cliente(quemContrata)
            .data(AntiFuroRegras.agora().toLocalDate().plusDays(1))
            .horaInicio(LocalTime.of(9, 0)).horaFim(LocalTime.of(10, 0))
            .status(status).build());
    }

    // ---------------- H2: e-mail do profissional não sai mais na API pública ----------------

    @Test
    void perfilPublicoNaoTemEmail() {
        boolean temCampoEmail = Arrays.stream(PrestadorResponseDTO.class.getDeclaredFields())
            .map(Field::getName).anyMatch(n -> n.toLowerCase().contains("email"));
        assertTrue(!temCampoEmail, "PrestadorResponseDTO não pode ter e-mail (a lista de profissionais é pública)");
        assertNotNull(prestadorService.buscarPorId(prestador.getId()).getUsuarioId());
    }

    // ---------------- M1: agendar e avaliar a si mesmo ----------------

    @Test
    void profissionalNaoAgendaConsigoMesmo() {
        AgendamentoRequestDTO dto = AgendamentoRequestDTO.builder().prestadorId(prestador.getId())
            .data(LocalDate.now().plusDays(7)).horaInicio(LocalTime.of(9, 0)).build();
        BusinessException e = assertThrows(BusinessException.class, () -> agendamentoService.criar(dto, profissional));
        assertTrue(e.getMessage().contains("você mesmo"));
    }

    @Test
    void profissionalNaoSeAvalia() {
        // agendamento antigo, de antes da trava, em que o profissional era o "cliente"
        Agendamento a = agendamento(profissional, Agendamento.Status.CONCLUIDO);
        ReviewRequestDTO dto = ReviewRequestDTO.builder().agendamentoId(a.getId()).rating(5).build();
        assertThrows(BusinessException.class, () -> reviewService.criar(prestador.getId(), dto, profissional));
    }

    // ---------------- H1: horário que passa da meia-noite ----------------

    @Test
    void naoAceitaHorarioQueTerminaDepoisDaMeiaNoite() {
        LocalDate dia = AntiFuroRegras.agora().toLocalDate().plusDays(7);
        disponibilidadeRepository.deleteByPrestador(prestador);
        disponibilidadeRepository.save(DisponibilidadePrestador.builder()
            .prestador(prestador).diaSemana(dia.getDayOfWeek().getValue())
            .horaInicio(LocalTime.of(22, 0)).horaFim(LocalTime.of(23, 59)).build());

        // 23:00 + 1 h = 00:00: antes passava porque "00:00 <= 23:59"
        AgendamentoRequestDTO tarde = AgendamentoRequestDTO.builder().prestadorId(prestador.getId())
            .data(dia).horaInicio(LocalTime.of(23, 0)).build();
        assertThrows(BusinessException.class, () -> agendamentoService.criar(tarde, cliente));

        AgendamentoRequestDTO certo = AgendamentoRequestDTO.builder().prestadorId(prestador.getId())
            .data(dia).horaInicio(LocalTime.of(22, 0)).build();
        assertDoesNotThrow(() -> agendamentoService.criar(certo, cliente));
    }

    // ---------------- L6: agendamento encerrado não volta ----------------

    @Test
    void agendamentoConcluidoNaoVoltaNemECancelado() {
        Agendamento a = agendamento(cliente, Agendamento.Status.CONCLUIDO);
        AgendamentoRequestDTO voltar = AgendamentoRequestDTO.builder().status("PENDENTE").build();
        assertThrows(BusinessException.class, () -> agendamentoService.atualizar(a.getId(), voltar, profissional));
        assertThrows(BusinessException.class, () -> agendamentoService.cancelar(a.getId(), cliente));
    }

    @Test
    void clienteNaoConfirmaOServicoSozinho() {
        Agendamento a = agendamento(cliente, Agendamento.Status.PENDENTE);
        AgendamentoRequestDTO confirmar = AgendamentoRequestDTO.builder().status("CONFIRMADO").build();
        assertThrows(BusinessException.class, () -> agendamentoService.atualizar(a.getId(), confirmar, cliente));
        assertEquals("CONFIRMADO", agendamentoService.atualizar(a.getId(), confirmar, profissional).getStatus());
    }

    // ---------------- M2 / L5: pedidos ----------------

    private PedidoResponseDTO pedidoAberto() {
        return pedidoService.criar(PedidoRequestDTO.builder().categoria("ELETRICISTA").descricao("Trocar tomada").build(), cliente);
    }

    @Test
    void ninguemDigitaOValorNemPulaEtapasDoPedido() {
        UUID id = pedidoAberto().getId();
        assertThrows(BusinessException.class, () -> pedidoService.atualizar(id,
            PedidoRequestDTO.builder().valor(new java.math.BigDecimal("99999")).build(), cliente));
        assertThrows(BusinessException.class, () -> pedidoService.atualizar(id,
            PedidoRequestDTO.builder().status("CONCLUIDO").build(), cliente));
        assertEquals("CANCELADO", pedidoService.atualizar(id,
            PedidoRequestDTO.builder().status("CANCELADO").build(), cliente).getStatus());
        assertThrows(BusinessException.class, () -> pedidoService.atualizar(id,
            PedidoRequestDTO.builder().status("ABERTO").build(), cliente), "cancelado não reabre");
    }

    @Test
    void pedidoSemCategoriaEhRecusadoSemErro500() {
        assertThrows(BusinessException.class, () -> pedidoService.criar(PedidoRequestDTO.builder().build(), cliente));
    }

    @Test
    void clienteNaoListaPedidosDosOutros() {
        pedidoAberto();
        User outroCliente = userRepository.findByEmail("fernanda@email.com").orElseThrow();
        assertEquals(0, pedidoService.listarAbertos(null, outroCliente).size());
    }

    // ---------------- M4: trocar senha/e-mail pede a senha atual ----------------

    @Test
    void trocarSenhaExigeASenhaAtual() {
        UserRequestDTO semSenha = UserRequestDTO.builder().password("novaSenha123").build();
        assertThrows(BusinessException.class, () -> userService.update(cliente.getId(), semSenha));

        UserRequestDTO senhaErrada = UserRequestDTO.builder().password("novaSenha123").senhaAtual("errada").build();
        assertThrows(BusinessException.class, () -> userService.update(cliente.getId(), senhaErrada));

        UserRequestDTO certo = UserRequestDTO.builder().password("novaSenha123").senhaAtual("123456").build();
        userService.update(cliente.getId(), certo);
        assertNotNull(userRepository.findById(cliente.getId()).orElseThrow().getSenhaAlteradaEm(),
            "a troca derruba os logins antigos");
    }

    @Test
    void mudarSoONomeNaoPedeSenha() {
        assertDoesNotThrow(() -> userService.update(cliente.getId(), UserRequestDTO.builder().name("Lucas M.").build()));
        // mandar o mesmo e-mail de volta (como a tela faz) também não conta como troca
        assertDoesNotThrow(() -> userService.update(cliente.getId(),
            UserRequestDTO.builder().email("LUCAS@email.com").build()));
    }

    // ---------------- M3: firewall de login ----------------

    @Test
    void cincoSenhasErradasBloqueiamAteASenhaCerta() {
        String email = "bloqueio-" + UUID.randomUUID() + "@email.com";
        authService.register(RegisterRequestDTO.builder().name("Teste").email(email).password("senhaCerta1")
            .role("consumidor").regiao("TAGUATINGA_NORTE").build());
        String ip = "192.0.2." + (int) (Math.random() * 200);

        for (int i = 0; i < 5; i++) {
            assertThrows(BusinessException.class, () -> authService.login(new LoginRequestDTO(email, "errada"), ip));
        }
        assertThrows(MuitasTentativasException.class, () -> authService.login(new LoginRequestDTO(email, "senhaCerta1"), ip));
    }

    @Test
    void emailComMaiusculasNaoCriaContaDuplicadaELogaIgual() {
        String email = "caixa-" + UUID.randomUUID() + "@email.com";
        authService.register(RegisterRequestDTO.builder().name("Teste").email(email).password("senhaCerta1")
            .role("consumidor").regiao("TAGUATINGA_NORTE").build());
        assertThrows(BusinessException.class, () -> authService.register(RegisterRequestDTO.builder().name("Outro")
            .email(email.toUpperCase()).password("outraSenha1").role("consumidor").regiao("TAGUATINGA_NORTE").build()));
        AuthResponseDTO r = authService.login(new LoginRequestDTO(" " + email.toUpperCase() + " ", "senhaCerta1"), "192.0.2.250");
        assertNotNull(r.getToken());
    }
}
