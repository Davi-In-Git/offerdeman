package com.offerdeman.service;

import com.offerdeman.dto.NotificationResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Notification;
import com.offerdeman.model.User;
import com.offerdeman.repository.ChamadoSuporteRepository;
import com.offerdeman.repository.ConversationRepository;
import com.offerdeman.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NotificationService {

    // Mesmos começos de link usados por MessageService e SuporteService ao criar o aviso
    private static final String LINK_CONVERSA = "/pages/chat.html?conversa=";
    private static final String LINK_SUPORTE = "/pages/chat.html?suporte=";

    private final NotificationRepository notificationRepository;
    private final ConversationRepository conversationRepository;
    private final ChamadoSuporteRepository chamadoSuporteRepository;

    @Transactional
    public void criar(User usuario, String tipo, String mensagem, String link) {
        notificationRepository.save(Notification.builder()
            .usuario(usuario)
            .tipo(tipo)
            .mensagem(mensagem)
            .link(link)
            .lida(false)
            .build());
    }

    @Transactional(readOnly = true)
    public List<NotificationResponseDTO> listarMinhas(User usuario) {
        return notificationRepository.findByUsuarioOrderByCreatedAtDesc(usuario).stream()
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public long naoLidas(User usuario) {
        return notificationRepository.countByUsuarioAndLidaFalse(usuario);
    }

    /**
     * Número no ícone do Chat: quantas conversas (não mensagens) têm aviso não lido, contando as do suporte.
     * Conversa excluída não conta: não haveria como abri-la para o número sumir.
     */
    @Transactional(readOnly = true)
    public long conversasNovas(User usuario) {
        return idsNaoLidos(usuario, LINK_CONVERSA).stream().filter(conversationRepository::existsById).count()
            + idsNaoLidos(usuario, LINK_SUPORTE).stream().filter(chamadoSuporteRepository::existsById).count();
    }

    private List<UUID> idsNaoLidos(User usuario, String inicioDoLink) {
        return notificationRepository.linksNaoLidosQueComecamCom(usuario, inicioDoLink + "%").stream()
            .map(link -> UUID.fromString(link.substring(inicioDoLink.length())))
            .toList();
    }

    /** A pessoa abriu a conversa (ou o atendimento do suporte): todos os avisos dela ficam lidos. */
    @Transactional
    public void marcarConversaLida(UUID conversaId, User usuario) {
        notificationRepository.findByUsuarioAndLidaFalseAndLinkIn(usuario,
            List.of(LINK_CONVERSA + conversaId, LINK_SUPORTE + conversaId)).forEach(n -> n.setLida(true));
    }

    @Transactional
    public void marcarLida(UUID id, User usuario) {
        Notification notification = notificationRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Notificação", "id", id));
        verificarDono(notification, usuario);
        notification.setLida(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public void marcarTodasLidas(User usuario) {
        notificationRepository.findByUsuarioAndLidaFalse(usuario).forEach(n -> n.setLida(true));
    }

    @Transactional
    public void excluir(UUID id, User usuario) {
        Notification notification = notificationRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Notificação", "id", id));
        verificarDono(notification, usuario);
        notificationRepository.delete(notification);
    }

    @Transactional
    public void excluirTodas(User usuario) {
        notificationRepository.deleteByUsuario(usuario);
    }

    private void verificarDono(Notification notification, User usuario) {
        if (!notification.getUsuario().getId().equals(usuario.getId())) {
            throw new BusinessException("Você não tem permissão para alterar esta notificação");
        }
    }

    private NotificationResponseDTO toResponseDTO(Notification n) {
        return NotificationResponseDTO.builder()
            .id(n.getId())
            .tipo(n.getTipo())
            .mensagem(n.getMensagem())
            .link(n.getLink())
            .lida(n.isLida())
            .createdAt(n.getCreatedAt())
            .build();
    }
}
