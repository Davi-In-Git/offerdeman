package com.offerdeman.service;

import com.offerdeman.dto.EquipeMembroDTO;
import com.offerdeman.dto.HistoricoServicoDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Favorito;
import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Review;
import com.offerdeman.model.User;
import com.offerdeman.repository.AgendamentoRepository;
import com.offerdeman.repository.FavoritoRepository;
import com.offerdeman.repository.PedidoRepository;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * "Minha equipe": os profissionais que o cliente salvou (coração), com o último serviço de cada um,
 * avisos quando não dá mais para agendar e o histórico de serviços concluídos.
 * Só clientes têm equipe; ninguém salva a si mesmo.
 */
@Service
@RequiredArgsConstructor
public class EquipeService {

    private final FavoritoRepository favoritoRepository;
    private final PrestadorRepository prestadorRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final PedidoRepository pedidoRepository;
    private final ReviewRepository reviewRepository;
    private final CadastroService cadastroService;

    @Transactional
    public void adicionar(UUID prestadorId, User cliente) {
        verificarCliente(cliente);
        Prestador prestador = buscarPrestador(prestadorId);
        if (prestador.getUsuario().getId().equals(cliente.getId())) {
            throw new BusinessException("Você não pode salvar você mesmo na sua equipe");
        }
        cadastroService.exigirAtendendo(prestador);
        if (favoritoRepository.existsByClienteAndPrestador(cliente, prestador)) return; // já está: nada a fazer
        favoritoRepository.save(Favorito.builder().cliente(cliente).prestador(prestador).build());
    }

    @Transactional
    public void remover(UUID prestadorId, User cliente) {
        verificarCliente(cliente);
        Prestador prestador = buscarPrestador(prestadorId);
        favoritoRepository.findByClienteAndPrestador(cliente, prestador).ifPresent(favoritoRepository::delete);
    }

    /** Ids dos profissionais salvos (para pintar os corações nas listas). Quem não é cliente recebe lista vazia. */
    @Transactional(readOnly = true)
    public List<UUID> listarIds(User usuario) {
        if (usuario.getRole() != User.Role.CONSUMIDOR) return List.of();
        return favoritoRepository.findByClienteOrderByCreatedAtAsc(usuario).stream()
            .map(f -> f.getPrestador().getId())
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<EquipeMembroDTO> listar(User cliente) {
        verificarCliente(cliente);
        return favoritoRepository.findByClienteOrderByCreatedAtAsc(cliente).stream()
            .map(f -> toMembro(f.getPrestador(), cliente))
            // agrupados por serviço (ordem da lista de serviços do site), depois pelo nome
            .sorted(Comparator.comparing((EquipeMembroDTO m) -> ordemCategoria(m.getCategoria()))
                .thenComparing(m -> m.getNome().toLowerCase()))
            .collect(Collectors.toList());
    }

    /** Serviços concluídos do cliente (agendamentos e pedidos), do mais recente para o mais antigo. */
    @Transactional(readOnly = true)
    public List<HistoricoServicoDTO> historico(User cliente) {
        verificarCliente(cliente);
        Set<UUID> naEquipe = Set.copyOf(listarIds(cliente));
        List<HistoricoServicoDTO> itens = new ArrayList<>();

        for (Agendamento a : agendamentoRepository.findByClienteAndStatusOrderByDataDescHoraInicioDesc(
                cliente, Agendamento.Status.CONCLUIDO)) {
            Prestador p = a.getPrestador();
            Integer nota = reviewRepository.findByAgendamento(a).map(Review::getRating).orElse(null);
            itens.add(HistoricoServicoDTO.builder()
                .tipo("AGENDAMENTO")
                .id(a.getId())
                .data(a.getData())
                .prestadorId(p.getId())
                .prestadorNome(p.getUsuario().getName())
                .categoriaLabel(p.getCategoria() != null ? p.getCategoria().getLabel() : null)
                .valor(a.getValorCombinado())
                .nota(nota)
                .podeAvaliar(nota == null)
                .naEquipe(naEquipe.contains(p.getId()))
                .build());
        }

        for (Pedido pedido : pedidoRepository.findByClienteAndStatusOrderByUpdatedAtDesc(cliente, Pedido.Status.CONCLUIDO)) {
            Prestador p = pedido.getPrestador();
            if (p == null) continue; // pedido sem profissional definido não é um serviço feito por alguém
            itens.add(HistoricoServicoDTO.builder()
                .tipo("PEDIDO")
                .id(pedido.getId())
                .data(pedido.getUpdatedAt() != null ? pedido.getUpdatedAt().toLocalDate() : null)
                .prestadorId(p.getId())
                .prestadorNome(p.getUsuario().getName())
                .categoriaLabel(pedido.getCategoria() != null ? pedido.getCategoria().getLabel() : null)
                .valor(pedido.getValor())
                .naEquipe(naEquipe.contains(p.getId()))
                .build());
        }

        itens.sort(Comparator.comparing(HistoricoServicoDTO::getData, Comparator.nullsLast(Comparator.reverseOrder())));
        return itens;
    }

    private EquipeMembroDTO toMembro(Prestador p, User cliente) {
        String aviso = null;
        String avisoTexto = null;
        String primeiroNome = p.getUsuario().getName().trim().split("\\s+")[0];
        if (!p.isAtivo()) {
            aviso = "INATIVO";
            avisoTexto = primeiroNome + " não está mais atendendo pelo site.";
        } else if (cliente.getRegiao() != null && !p.atende(cliente.getRegiao())) {
            aviso = "FORA_DO_LOCAL";
            avisoTexto = primeiroNome + " não atende mais o seu local (" + cliente.getRegiao().getLabel() + ").";
        } else if (!cadastroService.estaAtendendo(p)) {
            aviso = "INATIVO";
            avisoTexto = primeiroNome + " não está atendendo pelo site no momento.";
        }
        LocalDate ultimo = agendamentoRepository
            .findFirstByClienteAndPrestadorAndStatusOrderByDataDescHoraInicioDesc(cliente, p, Agendamento.Status.CONCLUIDO)
            .map(Agendamento::getData)
            .orElse(null);
        Prestador.Categoria c = p.getCategoria();
        return EquipeMembroDTO.builder()
            .prestadorId(p.getId())
            .nome(p.getUsuario().getName())
            .nomeCurto(nomeCurto(p.getUsuario().getName()))
            .fotoPerfil(p.getUsuario().getFotoPerfil())
            .categoria(c != null ? c.name() : null)
            .categoriaLabel(c != null ? c.getLabel() : null)
            .categoriaIcone(c != null ? c.getIcone() : null)
            .ultimoServico(ultimo)
            .aviso(aviso)
            .avisoTexto(avisoTexto)
            .build();
    }

    /** "Ana Souza Lima" -> "Ana S."; um nome só fica como está. */
    static String nomeCurto(String nome) {
        String[] partes = nome == null ? new String[0] : nome.trim().split("\\s+");
        if (partes.length == 0 || partes[0].isEmpty()) return "";
        if (partes.length == 1) return partes[0];
        return partes[0] + " " + Character.toUpperCase(partes[1].charAt(0)) + ".";
    }

    private static int ordemCategoria(String categoria) {
        if (categoria == null) return Integer.MAX_VALUE;
        try {
            return Prestador.Categoria.valueOf(categoria).ordinal();
        } catch (IllegalArgumentException e) {
            return Integer.MAX_VALUE;
        }
    }

    private void verificarCliente(User usuario) {
        if (usuario.getRole() != User.Role.CONSUMIDOR) {
            throw new BusinessException("Só clientes podem montar uma equipe de profissionais");
        }
    }

    private Prestador buscarPrestador(UUID id) {
        return prestadorRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", id));
    }
}
