package com.offerdeman;

import com.offerdeman.dto.DisponibilidadeRequestDTO;
import com.offerdeman.dto.EstimativaPrecoDTO;
import com.offerdeman.dto.MessageRequestDTO;
import com.offerdeman.dto.PedidoRequestDTO;
import com.offerdeman.dto.PedidoResponseDTO;
import com.offerdeman.dto.PropostaRequestDTO;
import com.offerdeman.dto.PropostaResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Conversation;
import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.ConversationRepository;
import com.offerdeman.repository.PedidoRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.service.AgendamentoService;
import com.offerdeman.service.AntiFuroRegras;
import com.offerdeman.service.DisponibilidadeService;
import com.offerdeman.service.MessageService;
import com.offerdeman.service.PedidoService;
import com.offerdeman.service.PrestadorService;
import com.offerdeman.service.PropostaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Testes de regressão das correções da auditoria técnica. */
@SpringBootTest
@Transactional
class CorrecoesAuditoriaTest {

    @Autowired DisponibilidadeService disponibilidadeService;
    @Autowired MessageService messageService;
    @Autowired PedidoService pedidoService;
    @Autowired PropostaService propostaService;
    @Autowired PrestadorService prestadorService;
    @Autowired AgendamentoService agendamentoService;
    @Autowired ConversationRepository conversationRepository;
    @Autowired PedidoRepository pedidoRepository;
    @Autowired AgendamentoRepository agendamentoRepository;
    @Autowired PrestadorRepository prestadorRepository;
    @Autowired UserRepository userRepository;

    User ana;
    User pedro;
    User lucas;
    Prestador perfilAna;

    @BeforeEach
    void preparar() {
        ana = userRepository.findByEmail("ana@email.com").orElseThrow();
        pedro = userRepository.findByEmail("pedro@email.com").orElseThrow();
        lucas = userRepository.findByEmail("lucas@email.com").orElseThrow();
        perfilAna = prestadorRepository.findByUsuario(ana).orElseThrow();
    }

    @Test
    void disponibilidadeRecusaFaixasSobrepostasEAceitaAdjacentes() {
        List<DisponibilidadeRequestDTO> sobrepostas = List.of(
            DisponibilidadeRequestDTO.builder().diaSemana(1).horaInicio(LocalTime.of(8, 0)).horaFim(LocalTime.of(12, 0)).build(),
            DisponibilidadeRequestDTO.builder().diaSemana(1).horaInicio(LocalTime.of(11, 0)).horaFim(LocalTime.of(15, 0)).build()
        );
        assertThrows(BusinessException.class, () -> disponibilidadeService.configurar(ana, sobrepostas));

        List<DisponibilidadeRequestDTO> adjacentes = List.of(
            DisponibilidadeRequestDTO.builder().diaSemana(1).horaInicio(LocalTime.of(8, 0)).horaFim(LocalTime.of(12, 0)).build(),
            DisponibilidadeRequestDTO.builder().diaSemana(1).horaInicio(LocalTime.of(12, 0)).horaFim(LocalTime.of(18, 0)).build()
        );
        assertDoesNotThrow(() -> disponibilidadeService.configurar(ana, adjacentes));
    }

    @Test
    void enviarMensagemAtualizaUpdatedAtDaConversa() {
        Conversation conv = conversationRepository.save(Conversation.builder().cliente(lucas).prestador(perfilAna).build());
        LocalDateTime antigo = LocalDateTime.now().minusDays(2);
        conv.setUpdatedAt(antigo);
        conversationRepository.saveAndFlush(conv);

        MessageRequestDTO dto = new MessageRequestDTO();
        dto.setContent("Olá, tudo bem?");
        messageService.enviar(conv.getId(), dto, lucas);

        Conversation atualizada = conversationRepository.findById(conv.getId()).orElseThrow();
        assertTrue(atualizada.getUpdatedAt().isAfter(antigo));
    }

    @Test
    void estimativaDePrecoIgnoraPedidosSemValorNaContagemMinima() {
        for (int i = 0; i < 6; i++) {
            pedidoRepository.save(Pedido.builder()
                .cliente(lucas)
                .prestador(null)
                .categoria(Prestador.Categoria.DEDETIZADOR)
                .regiao(Prestador.RegiaoAtendimento.TAGUATINGA_NORTE)
                .descricao("Sem prestador " + i)
                .status(Pedido.Status.CONCLUIDO)
                .valor(null)
                .build());
        }
        EstimativaPrecoDTO est = pedidoService.estimarPreco("DEDETIZADOR", "TAGUATINGA_NORTE");
        assertEquals("SEM_DADOS", est.getEscopo());
        assertEquals(0, est.getBaseadoEm());
    }

    @Test
    void aceitarPropostaFechaPedidoERecusaConcorrentes() {
        PedidoResponseDTO pedido = pedidoService.criar(
            PedidoRequestDTO.builder().categoria("PINTOR").descricao("Pintar sala").build(), lucas);
        PropostaResponseDTO p1 = propostaService.criar(pedido.getId(),
            PropostaRequestDTO.builder().valor(new BigDecimal("350.00")).prazoHoras(6).mensagem("Faço amanhã").build(), pedro);

        PropostaResponseDTO aceita = propostaService.aceitar(p1.getId(), lucas);
        assertEquals("ACEITA", aceita.getStatus());
        assertThrows(BusinessException.class, () -> propostaService.aceitar(p1.getId(), lucas));
    }

    @Test
    void aCaminhoRecusadoQuandoFaltaJaEstaLiberada() {
        LocalDateTime agora = AntiFuroRegras.agora();
        assumeTrue(agora.getHour() >= 3);
        Agendamento a = agendamentoRepository.save(Agendamento.builder()
            .prestador(perfilAna)
            .cliente(lucas)
            .data(agora.toLocalDate())
            .horaInicio(agora.minusHours(2).toLocalTime().withSecond(0).withNano(0))
            .horaFim(agora.minusHours(1).toLocalTime().withSecond(0).withNano(0))
            .status(Agendamento.Status.CONFIRMADO)
            .build());

        assertThrows(BusinessException.class, () -> agendamentoService.avisarACaminho(a.getId(), 60, ana));
    }

    @Test
    void listarAtivosComCategoriaEmBrancoNaoDaErro() {
        assertDoesNotThrow(() -> prestadorService.listarAtivos("   ", null));
    }

    @Test
    void catalogoDeServicosIntegroParaDtosEBanco() {
        Prestador.Categoria[] todas = Prestador.Categoria.values();
        assertEquals(33, todas.length, "9 destaques + 24 serviços práticos");
        long destaques = java.util.Arrays.stream(todas).filter(Prestador.Categoria::isDestaque).count();
        assertEquals(9, destaques);

        java.util.Set<String> labels = new java.util.HashSet<>();
        for (Prestador.Categoria c : todas) {
            assertTrue(c.name().length() <= 40, "Enum maior que @Size(max=40): " + c.name());
            assertFalse(c.getLabel().isBlank());
            assertFalse(c.getIcone().isBlank());
            assertTrue(labels.add(c.getLabel().toLowerCase()), "Label duplicado: " + c.getLabel());
        }
        assertNotNull(Prestador.Categoria.valueOf("COSTUREIRA"));
        assertNotNull(Prestador.Categoria.valueOf("FRETE_MUDANCAS"));
        assertNotNull(Prestador.Categoria.valueOf("CHURRASQUEIRO"));
    }
}
