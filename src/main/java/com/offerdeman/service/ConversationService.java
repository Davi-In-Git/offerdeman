package com.offerdeman.service;

import com.offerdeman.dto.ConversationResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Conversation;
import com.offerdeman.model.DenunciaConversa;
import com.offerdeman.model.Message;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.ConversationRepository;
import com.offerdeman.repository.DenunciaConversaRepository;
import com.offerdeman.repository.MessageRepository;
import com.offerdeman.repository.PrestadorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final PrestadorRepository prestadorRepository;
    private final MessageRepository messageRepository;
    private final DenunciaConversaRepository denunciaRepository;
    private final CadastroService cadastroService;

    @Transactional
    public ConversationResponseDTO criar(UUID prestadorId, User cliente) {
        if (cliente.getRole() != User.Role.CONSUMIDOR) {
            throw new BusinessException("Apenas clientes podem iniciar conversas");
        }
        cadastroService.exigirCompleto(cliente);

        Prestador prestador = prestadorRepository.findById(prestadorId)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", prestadorId));

        if (prestador.getUsuario().getId().equals(cliente.getId())) {
            throw new BusinessException("Você não pode iniciar uma conversa com você mesmo");
        }

        return conversationRepository.findByClienteAndPrestador(cliente, prestador)
            .map(this::toResponseDTO)
            .orElseGet(() -> {
                // conversa que já existe continua abrindo; uma nova só com quem está atendendo
                cadastroService.exigirAtendendo(prestador);
                Conversation c = Conversation.builder()
                    .cliente(cliente)
                    .prestador(prestador)
                    .build();
                return toResponseDTO(conversationRepository.save(c));
            });
    }

    @Transactional(readOnly = true)
    public List<ConversationResponseDTO> listarPorCliente(User cliente) {
        return conversationRepository.findByClienteOrderByUpdatedAtDesc(cliente).stream()
            .filter(c -> !messageRepository.findByConversationOrderByTimestampAsc(c).isEmpty())
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ConversationResponseDTO> listarPorPrestador(User prestadorUser) {
        return conversationRepository.findByPrestadorUsuarioOrderByUpdatedAtDesc(prestadorUser).stream()
            .filter(c -> !messageRepository.findByConversationOrderByTimestampAsc(c).isEmpty())
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    @Transactional
    public void deletar(UUID id, User user) {
        Conversation c = conversationRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Conversa", "id", id));

        boolean isParticipante = c.getCliente().getId().equals(user.getId()) ||
            c.getPrestador().getUsuario().getId().equals(user.getId());
        if (!isParticipante) {
            throw new BusinessException("Você não pode deletar esta conversa");
        }

        // Anti-trapaça: impede apagar as provas de uma conversa que está sob denúncia em aberto
        List<DenunciaConversa> denuncias = denunciaRepository.findByConversation(c);
        boolean temAberta = denuncias.stream().anyMatch(d ->
            d.getStatus() == DenunciaConversa.Status.ABERTA || d.getStatus() == DenunciaConversa.Status.EM_ANALISE);
        if (temAberta) {
            throw new BusinessException("Esta conversa está em análise pela moderação e não pode ser excluída no momento");
        }
        for (DenunciaConversa d : denuncias) {
            d.setConversation(null);
            denunciaRepository.save(d);
        }

        messageRepository.deleteByConversation(c);
        conversationRepository.delete(c);
    }

    private ConversationResponseDTO toResponseDTO(Conversation c) {
        List<Message> msgs = messageRepository.findByConversationOrderByTimestampAsc(c);
        String ultimaMsg = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1).getContent();

        return ConversationResponseDTO.builder()
            .id(c.getId())
            .clienteId(c.getCliente().getId())
            .clienteNome(c.getCliente().getName())
            .prestadorId(c.getPrestador().getId())
            .prestadorNome(c.getPrestador().getUsuario().getName())
            .prestadorCategoria(c.getPrestador().getCategoria() != null ? c.getPrestador().getCategoria().name() : null)
            .ultimaMensagem(ultimaMsg)
            .ultimaAtualizacao(c.getUpdatedAt())
            .build();
    }
}
