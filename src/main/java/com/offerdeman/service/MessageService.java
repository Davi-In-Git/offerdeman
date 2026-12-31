package com.offerdeman.service;

import com.offerdeman.dto.MessageRequestDTO;
import com.offerdeman.dto.MessageResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Conversation;
import com.offerdeman.model.Message;
import com.offerdeman.model.User;
import com.offerdeman.repository.ConversationRepository;
import com.offerdeman.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MessageService {

    private final MessageRepository messageRepository;
    private final ConversationRepository conversationRepository;
    private final NotificationService notificationService;
    private final CadastroService cadastroService;
    private final ChatSafetyService chatSafetyService;
    private final FiltroOfensasService filtroOfensasService;

    @Transactional
    public MessageResponseDTO enviar(UUID conversationId, MessageRequestDTO dto, User sender) {
        Conversation conversation = conversationRepository.findById(conversationId)
            .orElseThrow(() -> new ResourceNotFoundException("Conversa", "id", conversationId));

        boolean isParticipante = conversation.getCliente().getId().equals(sender.getId())
            || conversation.getPrestador().getUsuario().getId().equals(sender.getId());

        if (!isParticipante) {
            throw new BusinessException("Você não faz parte desta conversa");
        }
        // Vale para a conta, não para o "lado": um profissional incompleto também não escreve nas conversas
        // de quando era cliente.
        cadastroService.exigirCompleto(sender);
        filtroOfensasService.validarMensagemChat(dto.getContent());

        LocalDateTime agora = AntiFuroRegras.agora();
        Message message = Message.builder()
            .conversation(conversation)
            .sender(sender)
            .content(dto.getContent())
            .timestamp(agora)
            .alerta(chatSafetyService.analisar(dto.getContent()))
            .build();

        MessageResponseDTO responseDTO = toResponseDTO(messageRepository.save(message));
        conversation.setUpdatedAt(agora);
        conversationRepository.save(conversation);

        User destinatario = sender.getId().equals(conversation.getCliente().getId())
            ? conversation.getPrestador().getUsuario()
            : conversation.getCliente();
        notificationService.criar(destinatario, "MENSAGEM",
            sender.getName() + " enviou uma nova mensagem",
            "/pages/chat.html?conversa=" + conversation.getId());

        return responseDTO;
    }

    @Transactional(readOnly = true)
    public List<MessageResponseDTO> listar(UUID conversationId, User user) {
        Conversation conversation = conversationRepository.findById(conversationId)
            .orElseThrow(() -> new ResourceNotFoundException("Conversa", "id", conversationId));

        boolean isParticipante = conversation.getCliente().getId().equals(user.getId())
            || conversation.getPrestador().getUsuario().getId().equals(user.getId());

        if (!isParticipante) {
            throw new BusinessException("Você não faz parte desta conversa");
        }

        return messageRepository.findByConversationOrderByTimestampAsc(conversation).stream()
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    private MessageResponseDTO toResponseDTO(Message m) {
        return MessageResponseDTO.builder()
            .id(m.getId())
            .conversationId(m.getConversation().getId())
            .senderId(m.getSender().getId())
            .senderNome(m.getSender().getName())
            .content(m.getContent())
            .timestamp(m.getTimestamp())
            .alerta(m.getAlerta() == null ? null : m.getAlerta().name())
            .build();
    }
}
