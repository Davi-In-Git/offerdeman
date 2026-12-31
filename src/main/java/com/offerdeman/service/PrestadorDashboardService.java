package com.offerdeman.service;

import com.offerdeman.dto.PrestadorDashboardDTO;
import com.offerdeman.dto.ReviewResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Review;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.PedidoRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PrestadorDashboardService {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private final PrestadorRepository prestadorRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final PedidoRepository pedidoRepository;
    private final ReviewRepository reviewRepository;
    private final RespostaService respostaService;

    @Transactional(readOnly = true)
    public PrestadorDashboardDTO montarDashboard(User user, Integer mes, Integer ano) {
        if (user.getRole() != User.Role.PRESTADOR) {
            throw new BusinessException("Apenas prestadores acessam o painel do profissional");
        }
        Prestador prestador = prestadorRepository.findByUsuario(user)
            .orElseThrow(() -> new ResourceNotFoundException("Perfil de prestador não encontrado"));

        LocalDateTime agora = AntiFuroRegras.agora();
        YearMonth ym = resolverMesAno(mes, ano, agora.toLocalDate());

        // Todos os agendamentos e pedidos reais (exclui eventual auto-contratação antiga)
        UUID prestadorUserId = user.getId();
        List<Agendamento> todosAgendamentos = agendamentoRepository.findByPrestadorOrderByDataAscHoraInicioAsc(prestador);
        List<Agendamento> agendConcluidos = todosAgendamentos.stream()
            .filter(a -> a.getStatus() == Agendamento.Status.CONCLUIDO)
            .filter(a -> !a.getCliente().getId().equals(prestadorUserId))
            .toList();
        int pendentes = (int) todosAgendamentos.stream().filter(a -> a.getStatus() == Agendamento.Status.PENDENTE).count();
        int confirmados = (int) todosAgendamentos.stream().filter(a -> a.getStatus() == Agendamento.Status.CONFIRMADO).count();

        List<Pedido> pedidosConcluidos = pedidoRepository
            .findByPrestadorAndStatusOrderByUpdatedAtDesc(prestador, Pedido.Status.CONCLUIDO).stream()
            .filter(p -> !p.getCliente().getId().equals(prestadorUserId))
            .toList();

        // Acumulados reais + recorte do mês selecionado
        Set<UUID> clientesTotais = new HashSet<>();
        Set<UUID> clientesMes = new HashSet<>();
        BigDecimal movimentacaoTotal = BigDecimal.ZERO;
        BigDecimal movimentacaoMes = BigDecimal.ZERO;
        int servicosMes = 0;
        List<PrestadorDashboardDTO.MovimentacaoItemDTO> movimentacoesMes = new ArrayList<>();

        for (Agendamento a : agendConcluidos) {
            clientesTotais.add(a.getCliente().getId());
            if (a.getValorCombinado() != null) movimentacaoTotal = movimentacaoTotal.add(a.getValorCombinado());
            if (YearMonth.from(a.getData()).equals(ym)) {
                servicosMes++;
                clientesMes.add(a.getCliente().getId());
                if (a.getValorCombinado() != null) movimentacaoMes = movimentacaoMes.add(a.getValorCombinado());
                movimentacoesMes.add(PrestadorDashboardDTO.MovimentacaoItemDTO.builder()
                    .id(a.getId())
                    .tipo("AGENDAMENTO")
                    .data(a.getData())
                    .clienteNome(a.getCliente().getName())
                    .descricao((prestador.getCategoria() != null ? prestador.getCategoria().getLabel() : "Serviço")
                        + " · " + AntiFuroRegras.formatarHora(a.getHoraInicio()))
                    .valor(a.getValorCombinado())
                    .build());
            }
        }

        for (Pedido p : pedidosConcluidos) {
            clientesTotais.add(p.getCliente().getId());
            if (p.getValor() != null) movimentacaoTotal = movimentacaoTotal.add(p.getValor());
            LocalDate dataPedido = p.getUpdatedAt() != null
                ? p.getUpdatedAt().toLocalDate()
                : (p.getCreatedAt() != null ? p.getCreatedAt().toLocalDate() : agora.toLocalDate());
            if (YearMonth.from(dataPedido).equals(ym)) {
                servicosMes++;
                clientesMes.add(p.getCliente().getId());
                if (p.getValor() != null) movimentacaoMes = movimentacaoMes.add(p.getValor());
                movimentacoesMes.add(PrestadorDashboardDTO.MovimentacaoItemDTO.builder()
                    .id(p.getId())
                    .tipo("PEDIDO")
                    .data(dataPedido)
                    .clienteNome(p.getCliente().getName())
                    .descricao(p.getDescricao() != null && !p.getDescricao().isBlank()
                        ? p.getDescricao()
                        : (p.getCategoria() != null ? p.getCategoria().getLabel() : "Pedido concluído"))
                    .valor(p.getValor())
                    .build());
            }
        }

        movimentacoesMes.sort(Comparator.comparing(PrestadorDashboardDTO.MovimentacaoItemDTO::getData).reversed());

        // Avaliações (somente leitura)
        List<Review> reviews = reviewRepository.findByPrestadorOrderByCreatedAtDesc(prestador);
        double media = reviews.stream().mapToInt(Review::getRating).average().orElse(0.0);
        media = Math.round(media * 10.0) / 10.0;
        List<ReviewResponseDTO> avaliacoes = reviews.stream()
            .map(r -> ReviewResponseDTO.builder()
                .id(r.getId())
                .clienteNome(r.getCliente().getName())
                .rating(r.getRating())
                .comment(r.getComment())
                .createdAt(r.getCreatedAt())
                .verificada(r.getAgendamento() != null)
                .build())
            .toList();

        long comparecidos = agendamentoRepository.countByPrestadorAndPrestadorCompareceuTrue(prestador);
        long registrados = agendamentoRepository.countByPrestadorAndPrestadorCompareceuNotNull(prestador);
        Integer taxaComparecimento = registrados > 0
            ? (int) Math.round((comparecidos * 100.0) / registrados)
            : null;

        RespostaService.MetricasResposta resposta = respostaService.calcularMetricas(prestador, agora);
        int servicosTotais = agendConcluidos.size() + pedidosConcluidos.size();

        PrestadorNivelRegras.ResultadoNivel nivel = PrestadorNivelRegras.avaliar(
            prestador.isVerificado(), servicosTotais, media, taxaComparecimento, resposta.taxaRespostaPercentual());

        String nomeMes = ym.getMonth().getDisplayName(TextStyle.FULL, PT_BR);
        nomeMes = nomeMes.substring(0, 1).toUpperCase(PT_BR) + nomeMes.substring(1) + "/" + ym.getYear();

        return PrestadorDashboardDTO.builder()
            .saudacao(PrestadorNivelRegras.saudacaoPorHorario(agora.toLocalTime()))
            .nomePrestador(user.getName())
            .mesReferencia(ym.toString())
            .mesReferenciaLabel(nomeMes)
            .nivel(nivel.codigo())
            .nivelLabel(nivel.label())
            .nivelIcone(nivel.icone())
            .proximoNivel(nivel.proximoNivel())
            .progressoPercentual(nivel.progressoPercentual())
            .requisitosFaltantes(nivel.faltam())
            .verificado(prestador.isVerificado())
            .clientesAtendidosMes(clientesMes.size())
            .servicosConcluidosMes(servicosMes)
            .movimentacaoMes(movimentacaoMes)
            .agendamentosPendentes(pendentes)
            .agendamentosConfirmados(confirmados)
            .servicosConcluidosTotal(servicosTotais)
            .clientesAtendidosTotal(clientesTotais.size())
            .movimentacaoTotal(movimentacaoTotal)
            .mediaAvaliacoes(media)
            .totalAvaliacoes(reviews.size())
            .servicosComparecidos(comparecidos)
            .servicosRegistrados(registrados)
            .taxaComparecimentoPercentual(taxaComparecimento)
            .tempoMedioRespostaMinutos(resposta.tempoMedianoMinutos())
            .taxaRespostaPercentual(resposta.taxaRespostaPercentual())
            .totalRespostasAvaliadas(resposta.totalRespostasAvaliadas())
            .nivelResposta(resposta.nivelResposta())
            .movimentacoesMes(movimentacoesMes)
            .avaliacoes(avaliacoes)
            .build();
    }

    /** Calcula o nível real de qualquer prestador (usado em cards públicos e no Painel Master). */
    @Transactional(readOnly = true)
    public PrestadorNivelRegras.ResultadoNivel calcularNivel(Prestador prestador,
                                                             double mediaAvaliacoes,
                                                             long comparecidos,
                                                             long registrados,
                                                             Integer taxaResposta) {
        UUID prestadorUserId = prestador.getUsuario().getId();
        int agend = (int) agendamentoRepository
            .findByPrestadorAndStatusOrderByDataDescHoraInicioDesc(prestador, Agendamento.Status.CONCLUIDO).stream()
            .filter(a -> !a.getCliente().getId().equals(prestadorUserId))
            .count();
        int ped = (int) pedidoRepository
            .findByPrestadorAndStatusOrderByUpdatedAtDesc(prestador, Pedido.Status.CONCLUIDO).stream()
            .filter(p -> !p.getCliente().getId().equals(prestadorUserId))
            .count();
        Integer taxaComp = registrados > 0 ? (int) Math.round((comparecidos * 100.0) / registrados) : null;
        return PrestadorNivelRegras.avaliar(prestador.isVerificado(), agend + ped, mediaAvaliacoes, taxaComp, taxaResposta);
    }

    private YearMonth resolverMesAno(Integer mes, Integer ano, LocalDate hoje) {
        if (mes == null && ano == null) return YearMonth.from(hoje);
        int m = mes != null ? mes : hoje.getMonthValue();
        int a = ano != null ? ano : hoje.getYear();
        if (m < 1 || m > 12 || a < 2020 || a > hoje.getYear() + 1) {
            throw new BusinessException("Mês ou ano de referência inválido");
        }
        return YearMonth.of(a, m);
    }
}
