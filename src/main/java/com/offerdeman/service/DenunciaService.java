package com.offerdeman.service;

import com.offerdeman.dto.AdminDTOs;
import com.offerdeman.dto.DenunciaRequestDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Conversation;
import com.offerdeman.model.DenunciaConversa;
import com.offerdeman.model.User;
import com.offerdeman.repository.ConversationRepository;
import com.offerdeman.repository.DenunciaConversaRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.security.LimitadorDeTentativas;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DenunciaService {

    private static final EnumSet<DenunciaConversa.Status> PENDENTES =
        EnumSet.of(DenunciaConversa.Status.ABERTA, DenunciaConversa.Status.EM_ANALISE);

    private final DenunciaConversaRepository denunciaRepository;
    private final ConversationRepository conversationRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final LimitadorDeTentativas limitador;

    @Transactional
    public AdminDTOs.DenunciaItemDTO denunciarConversa(UUID conversationId, DenunciaRequestDTO dto, User denunciante) {
        limitador.consumir("denuncia", denunciante.getId().toString(), 5, Duration.ofHours(1));

        Conversation c = conversationRepository.findById(conversationId)
            .orElseThrow(() -> new ResourceNotFoundException("Conversa", "id", conversationId));

        boolean isCliente = c.getCliente().getId().equals(denunciante.getId());
        boolean isPrestador = c.getPrestador().getUsuario().getId().equals(denunciante.getId());
        if (!isCliente && !isPrestador) {
            throw new BusinessException("Você só pode denunciar conversas das quais participa");
        }

        if (denunciaRepository.existsByConversationAndDenuncianteAndStatusIn(c, denunciante, PENDENTES)) {
            throw new BusinessException("Você já possui uma denúncia em aberto para esta conversa. Nossa equipe já foi notificada.");
        }

        DenunciaConversa.Motivo motivo = parseMotivo(dto.getMotivo());
        String descricao = dto.getDescricao() == null ? "" : dto.getDescricao().trim();
        if (descricao.length() < 10) {
            throw new BusinessException("Explique o motivo da denúncia com pelo menos 10 caracteres");
        }

        User denunciado = isCliente ? c.getPrestador().getUsuario() : c.getCliente();

        DenunciaConversa salva = denunciaRepository.save(DenunciaConversa.builder()
            .conversation(c)
            .denunciante(denunciante)
            .denunciado(denunciado)
            .denuncianteNome(denunciante.getName())
            .denuncianteEmail(denunciante.getEmail())
            .denunciadoNome(denunciado.getName())
            .denunciadoEmail(denunciado.getEmail())
            .motivo(motivo)
            .descricao(descricao)
            .status(DenunciaConversa.Status.ABERTA)
            .build());

        // Notifica todos os administradores ativos para ação imediata
        List<User> admins = userRepository.findByRoleAndActiveTrue(User.Role.ROLE_ADMIN);
        for (User adm : admins) {
            notificationService.criar(adm, "DENUNCIA",
                "🚩 Nova denúncia de conversa (" + motivo.getLabel() + "): "
                    + denunciante.getName() + " denunciou " + denunciado.getName(),
                "/pages/admin.html?tab=denuncias");
        }

        return toDTO(salva);
    }

    public static AdminDTOs.DenunciaItemDTO toDTO(DenunciaConversa d) {
        return AdminDTOs.DenunciaItemDTO.builder()
            .id(d.getId())
            .conversationId(d.getConversation() != null ? d.getConversation().getId() : null)
            .denuncianteId(d.getDenunciante() != null ? d.getDenunciante().getId() : null)
            .denuncianteNome(d.getDenuncianteNome())
            .denuncianteEmail(d.getDenuncianteEmail())
            .denunciadoId(d.getDenunciado() != null ? d.getDenunciado().getId() : null)
            .denunciadoNome(d.getDenunciadoNome())
            .denunciadoEmail(d.getDenunciadoEmail())
            .motivo(d.getMotivo().name())
            .motivoLabel(d.getMotivo().getLabel())
            .descricao(d.getDescricao())
            .status(d.getStatus().name())
            .statusLabel(d.getStatus().getLabel())
            .observacaoAdmin(d.getObservacaoAdmin())
            .resolvidaPor(d.getResolvidaPor())
            .resolvidaEm(d.getResolvidaEm())
            .createdAt(d.getCreatedAt())
            .build();
    }

    private static DenunciaConversa.Motivo parseMotivo(String raw) {
        try {
            return DenunciaConversa.Motivo.valueOf(raw.trim().toUpperCase());
        } catch (Exception e) {
            throw new BusinessException("Motivo de denúncia inválido");
        }
    }
}
