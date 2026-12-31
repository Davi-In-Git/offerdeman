package com.offerdeman.service;

import com.offerdeman.dto.EstimativaPrecoDTO;
import com.offerdeman.dto.PedidoRequestDTO;
import com.offerdeman.dto.PedidoResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.PedidoRepository;
import com.offerdeman.repository.PrestadorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PedidoService {

    private static final int MINIMO_SERVICOS_REGIONAL = 5;
    private static final int MINIMO_SERVICOS_NACIONAL = 5;

    private final PedidoRepository pedidoRepository;
    private final PrestadorRepository prestadorRepository;
    private final CadastroService cadastroService;
    private final FiltroOfensasService filtroOfensasService;

    @Transactional
    public PedidoResponseDTO criar(PedidoRequestDTO dto, User cliente) {
        if (cliente.getRole() != User.Role.CONSUMIDOR) {
            throw new BusinessException("Apenas clientes podem abrir pedidos");
        }
        // O pedido nasce no local informado no cadastro do cliente (ele não escolhe a região de novo).
        cadastroService.exigirCompleto(cliente);
        filtroOfensasService.validarTextoPublico(dto.getDescricao());

        Pedido pedido = Pedido.builder()
            .cliente(cliente)
            .categoria(parseCategoria(dto.getCategoria()))
            .regiao(cliente.getRegiao())
            .descricao(dto.getDescricao())
            .status(Pedido.Status.ABERTO)
            .build();

        return toResponseDTO(pedidoRepository.save(pedido));
    }

    @Transactional
    public PedidoResponseDTO atualizar(UUID id, PedidoRequestDTO dto, User user) {
        Pedido pedido = findPedido(id);

        boolean isCliente = pedido.getCliente().getId().equals(user.getId());
        boolean isPrestador = pedido.getPrestador() != null
            && pedido.getPrestador().getUsuario().getId().equals(user.getId());

        if (!isCliente && !isPrestador) {
            throw new BusinessException("Você não tem permissão para alterar este pedido");
        }

        // O valor do pedido é o da proposta aceita (PropostaService.aceitar). Deixar alguém digitar o valor
        // permitia inventar preços e bagunçar a "estimativa de preço" pública da categoria.
        if (dto.getValor() != null) {
            throw new BusinessException("O valor do pedido é o da proposta aceita e não pode ser alterado");
        }

        if (dto.getDescricao() != null) {
            if (!isCliente || pedido.getStatus() != Pedido.Status.ABERTO) {
                throw new BusinessException("Só o cliente pode mudar a descrição, e só enquanto o pedido está aberto");
            }
            filtroOfensasService.validarTextoPublico(dto.getDescricao());
            pedido.setDescricao(dto.getDescricao());
        }

        if (dto.getStatus() != null) {
            Pedido.Status novo = parseStatus(dto.getStatus());
            validarMudancaDeStatus(pedido.getStatus(), novo, isCliente);
            pedido.setStatus(novo);
        }

        return toResponseDTO(pedidoRepository.save(pedido));
    }

    /**
     * Caminhos permitidos: ABERTO -> CANCELADO (só o cliente) e EM_ANDAMENTO -> CONCLUIDO/CANCELADO
     * (cliente ou profissional escolhido). ABERTO -> EM_ANDAMENTO só acontece ao aceitar uma proposta, e
     * CONCLUIDO/CANCELADO são finais.
     */
    private void validarMudancaDeStatus(Pedido.Status atual, Pedido.Status novo, boolean isCliente) {
        if (novo == atual) return;
        boolean permitido;
        switch (atual) {
            case ABERTO:
                permitido = novo == Pedido.Status.CANCELADO && isCliente;
                break;
            case EM_ANDAMENTO:
                permitido = novo == Pedido.Status.CONCLUIDO || novo == Pedido.Status.CANCELADO;
                break;
            default:
                permitido = false;
        }
        if (!permitido) {
            throw new BusinessException("Não é possível mudar o pedido de " + atual + " para " + novo);
        }
    }

    @Transactional(readOnly = true)
    public PedidoResponseDTO buscarPorId(UUID id, User user) {
        Pedido pedido = findPedido(id);

        boolean isCliente = pedido.getCliente().getId().equals(user.getId());
        boolean isPrestador = pedido.getPrestador() != null
            && pedido.getPrestador().getUsuario().getId().equals(user.getId());
        // Um profissional que atende o local pode abrir um pedido aberto para mandar proposta
        // (é o mesmo pedido que ele já vê em /pedidos/abertos).
        boolean podeProposta = !isCliente && pedido.getStatus() == Pedido.Status.ABERTO
            && prestadorRepository.findByUsuario(user).map(p -> p.atende(pedido.getRegiao())).orElse(false);

        if (!isCliente && !isPrestador && !podeProposta) {
            throw new BusinessException("Você não tem permissão para acessar este pedido");
        }

        return toResponseDTO(pedido);
    }

    @Transactional(readOnly = true)
    public List<PedidoResponseDTO> listarMeus(User user) {
        List<Pedido> meus = new ArrayList<>(pedidoRepository.findByClienteOrderByCreatedAtDesc(user));
        if (user.getRole() == User.Role.PRESTADOR) {
            prestadorRepository.findByUsuario(user)
                .map(pedidoRepository::findByPrestadorOrderByCreatedAtDesc)
                .ifPresent(meus::addAll);
        }
        return meus.stream()
            .distinct()
            .sorted(Comparator.comparing(Pedido::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<PedidoResponseDTO> listarAbertos(String categoria, User user) {
        Prestador.Categoria cat = null;
        if (categoria != null && !categoria.isBlank()) {
            cat = parseCategoria(categoria);
        }

        List<Pedido> pedidos = cat != null
            ? pedidoRepository.findByStatusAndCategoria(Pedido.Status.ABERTO, cat)
            : pedidoRepository.findByStatus(Pedido.Status.ABERTO);

        // Só profissionais veem pedidos abertos, e só dos locais que atendem. Antes um cliente qualquer
        // listava os pedidos de todo o DF (descrição e região de outras pessoas).
        Prestador prestador = prestadorRepository.findByUsuario(user).orElse(null);
        if (prestador == null || user.getRole() != User.Role.PRESTADOR) {
            return List.of();
        }

        return pedidos.stream()
            .filter(p -> !p.getCliente().getId().equals(user.getId()))
            .filter(p -> prestador.atende(p.getRegiao()))
            .sorted(Comparator.comparing(Pedido::getCreatedAt).reversed())
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public EstimativaPrecoDTO estimarPreco(String categoria, String regiao) {
        Prestador.Categoria cat = parseCategoria(categoria);

        if (regiao != null && !regiao.isBlank()) {
            Prestador.RegiaoAtendimento reg = parseRegiao(regiao);
            List<BigDecimal> valoresRegionais = extrairValoresValidos(
                pedidoRepository.findByStatusAndCategoriaAndRegiao(Pedido.Status.CONCLUIDO, cat, reg));
            if (valoresRegionais.size() >= MINIMO_SERVICOS_REGIONAL) {
                return montarEstimativa(valoresRegionais, "REGIONAL");
            }
        }

        List<BigDecimal> valoresNacionais = extrairValoresValidos(
            pedidoRepository.findByStatusAndCategoria(Pedido.Status.CONCLUIDO, cat));
        if (valoresNacionais.size() >= MINIMO_SERVICOS_NACIONAL) {
            return montarEstimativa(valoresNacionais, "NACIONAL");
        }

        return EstimativaPrecoDTO.builder()
            .baseadoEm(valoresNacionais.size())
            .escopo("SEM_DADOS")
            .build();
    }

    private List<BigDecimal> extrairValoresValidos(List<Pedido> pedidos) {
        // Só entram serviços com um profissional de verdade (proposta aceita), e nunca um "pedido consigo mesmo"
        return pedidos.stream()
            .filter(p -> p.getPrestador() != null
                && !p.getPrestador().getUsuario().getId().equals(p.getCliente().getId()))
            .map(Pedido::getValor)
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
    }

    private EstimativaPrecoDTO montarEstimativa(List<BigDecimal> valores, String escopo) {
        BigDecimal min = valores.stream().min(BigDecimal::compareTo).get();
        BigDecimal max = valores.stream().max(BigDecimal::compareTo).get();
        BigDecimal soma = valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal medio = soma.divide(BigDecimal.valueOf(valores.size()), 2, RoundingMode.HALF_UP);

        return EstimativaPrecoDTO.builder()
            .precoMinimo(min)
            .precoMedio(medio)
            .precoMaximo(max)
            .baseadoEm(valores.size())
            .escopo(escopo)
            .build();
    }

    private Pedido findPedido(UUID id) {
        return pedidoRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Pedido", "id", id));
    }

    private Prestador.Categoria parseCategoria(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessException("Informe a categoria do serviço");
        }
        try {
            return Prestador.Categoria.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Categoria inválida: " + value);
        }
    }

    private Prestador.RegiaoAtendimento parseRegiao(String value) {
        try {
            return Prestador.RegiaoAtendimento.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Região de atendimento inválida: " + value);
        }
    }

    private Pedido.Status parseStatus(String value) {
        try {
            return Pedido.Status.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Status inválido: " + value);
        }
    }

    private PedidoResponseDTO toResponseDTO(Pedido p) {
        return PedidoResponseDTO.builder()
            .id(p.getId())
            .clienteId(p.getCliente().getId())
            .clienteNome(p.getCliente().getName())
            .prestadorId(p.getPrestador() != null ? p.getPrestador().getId() : null)
            .prestadorNome(p.getPrestador() != null ? p.getPrestador().getUsuario().getName() : null)
            .categoria(p.getCategoria() != null ? p.getCategoria().name() : null)
            .categoriaLabel(p.getCategoria() != null ? p.getCategoria().getLabel() : null)
            .regiao(p.getRegiao() != null ? p.getRegiao().name() : null)
            .descricao(p.getDescricao())
            .status(p.getStatus().name())
            .valor(p.getValor())
            .createdAt(p.getCreatedAt())
            .build();
    }
}
