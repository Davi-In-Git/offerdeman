package com.offerdeman;

import com.offerdeman.dto.AgendamentoRequestDTO;
import com.offerdeman.dto.EquipeMembroDTO;
import com.offerdeman.dto.HistoricoServicoDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.FavoritoRepository;
import com.offerdeman.repository.NotificationRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.service.AgendamentoService;
import com.offerdeman.service.AntiFuroRegras;
import com.offerdeman.service.EquipeLembreteService;
import com.offerdeman.service.EquipeService;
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

/** "Minha equipe" com o banco de teste (cada teste desfaz o que gravou). Ana = diarista, Lucas = cliente. */
@SpringBootTest
@Transactional
class EquipeFluxoTest {

    @Autowired EquipeService equipeService;
    @Autowired EquipeLembreteService lembreteService;
    @Autowired AgendamentoService agendamentoService;
    @Autowired AgendamentoRepository agendamentoRepository;
    @Autowired FavoritoRepository favoritoRepository;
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

    private Agendamento servicoConcluidoHa(int dias) {
        return agendamentoRepository.save(Agendamento.builder()
            .prestador(prestador).cliente(cliente)
            .data(AntiFuroRegras.agora().toLocalDate().minusDays(dias))
            .horaInicio(LocalTime.of(9, 0)).horaFim(LocalTime.of(10, 0))
            .status(Agendamento.Status.CONCLUIDO).build());
    }

    private long notificacoesDoCliente() {
        return notificationRepository.findAll().stream()
            .filter(n -> n.getUsuario().getId().equals(cliente.getId()) && "EQUIPE".equals(n.getTipo()))
            .count();
    }

    private LocalDateTime hojeAs(int hora) {
        return LocalDateTime.of(AntiFuroRegras.agora().toLocalDate(), LocalTime.of(hora, 0));
    }

    @Test
    void clienteSalvaERemoveDaEquipeSemDuplicar() {
        equipeService.adicionar(prestador.getId(), cliente);
        equipeService.adicionar(prestador.getId(), cliente); // de novo: não duplica
        assertEquals(List.of(prestador.getId()), equipeService.listarIds(cliente));

        List<EquipeMembroDTO> equipe = equipeService.listar(cliente);
        assertEquals(1, equipe.size());
        assertEquals("DIARISTA", equipe.get(0).getCategoria());
        assertEquals("Ana O.", equipe.get(0).getNomeCurto());
        assertNull(equipe.get(0).getAviso());

        equipeService.remover(prestador.getId(), cliente);
        assertTrue(equipeService.listarIds(cliente).isEmpty());
    }

    @Test
    void soClientesTemEquipe() {
        BusinessException e = assertThrows(BusinessException.class,
            () -> equipeService.adicionar(prestador.getId(), profissional));
        assertTrue(e.getMessage().contains("Só clientes"));
        assertTrue(equipeService.listarIds(profissional).isEmpty());
    }

    @Test
    void naoSalvaProfissionalQueParouDeAtender() {
        prestador.setAtivo(false);
        prestadorRepository.save(prestador);
        assertThrows(BusinessException.class, () -> equipeService.adicionar(prestador.getId(), cliente));
    }

    @Test
    void cartaoAvisaQuandoNaoDaMaisParaAgendar() {
        equipeService.adicionar(prestador.getId(), cliente);

        // deixou de atender o local do cliente
        prestador.setAtendeTodoDf(false);
        prestador.getLocais().clear();
        prestador.getRegioesInteiras().clear();
        prestadorRepository.save(prestador);
        EquipeMembroDTO m = equipeService.listar(cliente).get(0);
        assertEquals("FORA_DO_LOCAL", m.getAviso());
        assertTrue(m.getAvisoTexto().contains("não atende mais o seu local"));

        // parou de atender pelo site (tem prioridade sobre o local)
        prestador.setAtivo(false);
        prestadorRepository.save(prestador);
        assertEquals("INATIVO", equipeService.listar(cliente).get(0).getAviso());
    }

    @Test
    void cartaoMostraUltimoServicoConcluido() {
        equipeService.adicionar(prestador.getId(), cliente);
        servicoConcluidoHa(40);
        Agendamento recente = servicoConcluidoHa(10);
        assertEquals(recente.getData(), equipeService.listar(cliente).get(0).getUltimoServico());
    }

    @Test
    void valorCombinadoAoConcluirVaiParaOHistorico() {
        Agendamento a = servicoConcluidoHa(1);
        a.setStatus(Agendamento.Status.CONFIRMADO);
        agendamentoRepository.save(a);

        AgendamentoRequestDTO dto = new AgendamentoRequestDTO();
        dto.setStatus("CONCLUIDO");
        dto.setValorCombinado(new BigDecimal("150.50"));
        assertEquals(new BigDecimal("150.50"), agendamentoService.atualizar(a.getId(), dto, profissional).getValorCombinado());

        HistoricoServicoDTO item = equipeService.historico(cliente).stream()
            .filter(h -> h.getId().equals(a.getId())).findFirst().orElseThrow();
        assertEquals("AGENDAMENTO", item.getTipo());
        assertEquals(0, new BigDecimal("150.50").compareTo(item.getValor()));
        assertNull(item.getNota());
        assertTrue(item.isPodeAvaliar());
        assertFalse(item.isNaEquipe());
    }

    @Test
    void lembraDeRepetirUmaVezSoDepoisDoPrazo() {
        equipeService.adicionar(prestador.getId(), cliente);
        Agendamento ultimo = servicoConcluidoHa(31); // diarista: repete a cada 30 dias
        long antes = notificacoesDoCliente();

        assertEquals(1, lembreteService.processar(hojeAs(10)));
        assertEquals(antes + 1, notificacoesDoCliente());
        assertNotNull(agendamentoRepository.findById(ultimo.getId()).orElseThrow().getLembreteRepetirEm());

        assertEquals(0, lembreteService.processar(hojeAs(11))); // não repete o aviso
    }

    @Test
    void naoLembraAntesDoPrazo() {
        equipeService.adicionar(prestador.getId(), cliente);
        servicoConcluidoHa(20);
        assertEquals(0, lembreteService.processar(hojeAs(10)));
    }

    @Test
    void soLembraEntreNoveEVinteHoras() {
        equipeService.adicionar(prestador.getId(), cliente);
        servicoConcluidoHa(31);
        assertEquals(0, lembreteService.processar(hojeAs(7)));
        assertEquals(0, lembreteService.processar(hojeAs(22)));
        assertEquals(1, lembreteService.processar(hojeAs(9)));
    }

    @Test
    void naoLembraQuemJaTemServicoMarcadoNemQuemNaoEstaNaEquipe() {
        servicoConcluidoHa(31);
        assertEquals(0, lembreteService.processar(hojeAs(10))); // não está na equipe

        equipeService.adicionar(prestador.getId(), cliente);
        agendamentoRepository.save(Agendamento.builder()
            .prestador(prestador).cliente(cliente)
            .data(AntiFuroRegras.agora().toLocalDate().plusDays(3))
            .horaInicio(LocalTime.of(9, 0)).horaFim(LocalTime.of(10, 0))
            .status(Agendamento.Status.PENDENTE).build());
        assertEquals(0, lembreteService.processar(hojeAs(10))); // já marcou de novo
    }
}
