package com.offerdeman.service;

import com.offerdeman.dto.PropostaRequestDTO;
import com.offerdeman.dto.PropostaResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Proposta;
import com.offerdeman.model.Review;
import com.offerdeman.model.User;
import com.offerdeman.repository.PedidoRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.PropostaRepository;
import com.offerdeman.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PropostaService {

    private final PropostaRepository propostaRepository;
    private final PedidoRepository pedidoRepository;
    private final PrestadorRepository prestadorRepository;
    private final ReviewRepository reviewRepository;
    private final NotificationService notificationService;
    private final CadastroService cadastroService;
    private final FiltroOfensasService filtroOfensasService;

    @Transactional
    public PropostaResponseDTO criar(UUID pedidoId, PropostaRequestDTO dto, User prestadorUser) {
        Prestador prestador = prestadorRepository.findByUsuario(prestadorUser)
            .orElseThrow(() -> new BusinessException("Você não é um prestador de serviços"));
        cadastroService.exigirCompleto(prestadorUser);
        if (!prestador.isAtivo()) {
            throw new BusinessException("Seu anúncio está desativado. Ative-o em Minha Conta para enviar propostas.");
        }

        Pedido pedido = findPedido(pedidoId);

        if (pedido.getCliente().getId().equals(prestadorUser.getId())) {
            throw new BusinessException("Você não pode enviar proposta para o seu próprio pedido");
        }
        if (pedido.getStatus() != Pedido.Status.ABERTO) {
            throw new BusinessException("Este pedido não está mais aberto para propostas");
        }
        if (!prestador.atende(pedido.getRegiao())) {
            throw new BusinessException("Este pedido é de um local que você não atende");
        }
        if (dto.getValor() == null || dto.getValor().signum() <= 0) {
            throw new BusinessException("Informe um valor válido para a proposta");
        }
        if (dto.getPrazoHoras() == null || dto.getPrazoHoras() <= 0) {
            throw new BusinessException("Informe um prazo estimado válido");
        }
        if (propostaRepository.existsByPedidoAndPrestador(pedido, prestador)) {
            throw new BusinessException("Você já enviou uma proposta para este pedido");
        }
        filtroOfensasService.validarTextoPublico(dto.getMensagem());

        Proposta proposta = Proposta.builder()
            .pedido(pedido)
            .prestador(prestador)
            .valor(dto.getValor())
            .prazoHoras(dto.getPrazoHoras())
            .mensagem(dto.getMensagem())
            .status(Proposta.Status.ENVIADA)
            .build();

        PropostaResponseDTO responseDTO = toResponseDTO(propostaRepository.save(proposta));

        notificationService.criar(pedido.getCliente(), "PROPOSTA",
            prestador.getUsuario().getName() + " enviou uma proposta para o seu pedido"
                + (pedido.getDescricao() != null && !pedido.getDescricao().isBlank()
                    ? " \"" + pedido.getDescricao() + "\"" : ""),
            "/pages/propostas.html?pedido=" + pedido.getId());

        return responseDTO;
    }

    @Transactional(readOnly = true)
    public List<PropostaResponseDTO> listarPorPedido(UUID pedidoId, User user) {
        Pedido pedido = findPedido(pedidoId);
        if (pedido.getCliente().getId().equals(user.getId())) {
            return propostaRepository.findByPedidoOrderByCreatedAtAsc(pedido).stream()
                .map(this::toResponseDTO)
                .collect(Collectors.toList());
        }

        return propostaRepository.findByPedido(pedido).stream()
            .filter(p -> p.getPrestador().getUsuario().getId().equals(user.getId()))
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    @Transactional
    public PropostaResponseDTO aceitar(UUID propostaId, User user) {
        Proposta proposta = propostaRepository.findById(propostaId)
            .orElseThrow(() -> new ResourceNotFoundException("Proposta", "id", propostaId));
        Pedido pedido = pedidoRepository.findByIdWithLock(proposta.getPedido().getId())
            .orElseThrow(() -> new ResourceNotFoundException("Pedido", "id", proposta.getPedido().getId()));

        if (!pedido.getCliente().getId().equals(user.getId())) {
            throw new BusinessException("Apenas o cliente que abriu o pedido pode aceitar uma proposta");
        }
        if (pedido.getStatus() != Pedido.Status.ABERTO) {
            throw new BusinessException("Este pedido não está mais aberto");
        }
        if (proposta.getStatus() != Proposta.Status.ENVIADA) {
            throw new BusinessException("Esta proposta não está mais disponível");
        }
        cadastroService.exigirAtendendo(proposta.getPrestador());

        proposta.setStatus(Proposta.Status.ACEITA);
        for (Proposta outra : propostaRepository.findByPedidoAndStatus(pedido, Proposta.Status.ENVIADA)) {
            if (!outra.getId().equals(proposta.getId())) {
                outra.setStatus(Proposta.Status.RECUSADA);
            }
        }
        pedido.setPrestador(proposta.getPrestador());
        pedido.setStatus(Pedido.Status.EM_ANDAMENTO);
        // O valor combinado é o da proposta (é ele que entra na estimativa de preço da categoria)
        pedido.setValor(proposta.getValor());
        pedidoRepository.save(pedido);

        notificationService.criar(proposta.getPrestador().getUsuario(), "PROPOSTA",
            "Sua proposta foi aceita! O pedido"
                + (pedido.getDescricao() != null && !pedido.getDescricao().isBlank()
                    ? " \"" + pedido.getDescricao() + "\"" : "") + " agora está em andamento.",
            "/pages/propostas.html?pedido=" + pedido.getId());

        return toResponseDTO(propostaRepository.save(proposta));
    }

    private Pedido findPedido(UUID id) {
        return pedidoRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Pedido", "id", id));
    }

    private PropostaResponseDTO toResponseDTO(Proposta p) {
        Prestador prestador = p.getPrestador();
        List<Review> reviews = reviewRepository.findByPrestadorOrderByCreatedAtDesc(prestador);
        double media = reviews.isEmpty() ? 0
            : reviews.stream().mapToInt(Review::getRating).average().orElse(0);

        return PropostaResponseDTO.builder()
            .id(p.getId())
            .pedidoId(p.getPedido().getId())
            .prestadorId(prestador.getId())
            .prestadorNome(prestador.getUsuario().getName())
            .fotoPerfil(prestador.getFotoPerfil())
            .valor(p.getValor())
            .prazoHoras(p.getPrazoHoras())
            .mensagem(p.getMensagem())
            .notaMedia(Math.round(media * 10.0) / 10.0)
            .totalAvaliacoes(reviews.size())
            .areasResumo(prestador.resumirAreas())
            .status(p.getStatus().name())
            .createdAt(p.getCreatedAt())
            .build();
    }
}
