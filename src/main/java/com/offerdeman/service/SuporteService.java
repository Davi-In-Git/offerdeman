package com.offerdeman.service;

import com.offerdeman.dto.SuporteDTOs;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.ChamadoSuporte;
import com.offerdeman.model.MensagemSuporte;
import com.offerdeman.model.User;
import com.offerdeman.repository.ChamadoSuporteRepository;
import com.offerdeman.repository.MensagemSuporteRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.security.LimitadorDeTentativas;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SuporteService {

    public static final EnumSet<ChamadoSuporte.Status> ABERTOS =
        EnumSet.of(ChamadoSuporte.Status.ABERTO, ChamadoSuporte.Status.EM_ATENDIMENTO);

    private final ChamadoSuporteRepository chamadoRepository;
    private final MensagemSuporteRepository mensagemRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final FiltroOfensasService filtroOfensasService;
    private final LimitadorDeTentativas limitador;
    private final AdminAuditService auditService;

    /**
     * Cria um relatório/chamado de suporte (usuário logado, visitante ou conta suspensa contestando bloqueio).
     * Notifica todos os administradores ativos imediatamente e aparece na aba Denúncias & Suporte.
     */
    @Transactional
    public SuporteDTOs.ChamadoItemDTO criarChamado(SuporteDTOs.CriarChamadoRequest dto, User autenticado, String ip) {
        String chaveLimite = autenticado != null ? autenticado.getId().toString() : (ip != null ? ip : "anon");
        limitador.consumir("suporte-chamado", chaveLimite, 5, Duration.ofHours(1));

        ChamadoSuporte.Tipo tipo = parseTipo(dto.getTipo());
        String descricao = dto.getDescricao() == null ? "" : dto.getDescricao().trim();
        if (descricao.length() < 10) {
            throw new BusinessException("Descreva o problema com pelo menos 10 caracteres");
        }
        filtroOfensasService.validarTextoPublico(descricao);

        User dono = autenticado;
        String nome;
        String email;

        if (autenticado != null) {
            nome = autenticado.getName();
            email = autenticado.getEmail();
        } else {
            nome = dto.getNome() == null ? "" : dto.getNome().trim();
            email = dto.getEmail() == null ? "" : dto.getEmail().trim().toLowerCase();
            if (nome.length() < 2) {
                throw new BusinessException("Informe seu nome para podermos retornar o atendimento");
            }
            if (email.isBlank() || !email.contains("@") || !email.contains(".")) {
                throw new BusinessException("Informe um e-mail válido para retorno do suporte");
            }
            dono = userRepository.findByEmail(email).orElse(null);
        }

        LocalDateTime agora = AntiFuroRegras.agora();
        ChamadoSuporte chamado = chamadoRepository.save(ChamadoSuporte.builder()
            .usuario(dono)
            .nomeSolicitante(nome)
            .emailSolicitante(email)
            .tipo(tipo)
            .descricao(descricao)
            .status(ChamadoSuporte.Status.ABERTO)
            .ultimaAtualizacao(agora)
            .build());

        mensagemRepository.save(MensagemSuporte.builder()
            .chamado(chamado)
            .autor(dono)
            .autorNome(nome)
            .deAdmin(false)
            .conteudo(descricao)
            .enviadaEm(agora)
            .build());

        notificarAdmins("📩 Novo relatório de suporte (" + tipo.getLabel() + ") de " + nome + ": "
            + resumir(descricao, 90));

        return toChamadoDTO(chamado, agora);
    }

    /** Lista os chamados do próprio usuário logado (vinculados por conta ou mesmo e-mail). */
    @Transactional(readOnly = true)
    public List<SuporteDTOs.ChamadoItemDTO> listarMeus(User user) {
        LocalDateTime agora = AntiFuroRegras.agora();
        Map<UUID, ChamadoSuporte> mapa = new LinkedHashMap<>();
        for (ChamadoSuporte c : chamadoRepository.findByUsuarioOrderByUltimaAtualizacaoDesc(user)) {
            mapa.put(c.getId(), c);
        }
        for (ChamadoSuporte c : chamadoRepository.findByEmailSolicitanteIgnoreCaseOrderByUltimaAtualizacaoDesc(user.getEmail())) {
            mapa.putIfAbsent(c.getId(), c);
        }
        return mapa.values().stream()
            .sorted(Comparator.comparing(ChamadoSuporte::getUltimaAtualizacao, Comparator.nullsLast(Comparator.reverseOrder())))
            .map(c -> toChamadoDTO(c, agora))
            .toList();
    }

    /** Mensagens de um chamado para o usuário dono (ou admin). */
    @Transactional(readOnly = true)
    public List<SuporteDTOs.MensagemItemDTO> listarMensagensUsuario(UUID chamadoId, User user) {
        ChamadoSuporte c = buscarChamado(chamadoId);
        exigirDonoOuAdmin(c, user);
        return mensagemRepository.findByChamadoOrderByEnviadaEmAsc(c).stream()
            .map(this::toMensagemDTO)
            .toList();
    }

    /** Usuário responde dentro do seu chamado de suporte (direto pelo chat.html ou ajuda.html). */
    @Transactional
    public SuporteDTOs.MensagemItemDTO enviarMensagemUsuario(UUID chamadoId, SuporteDTOs.EnviarMensagemRequest dto, User user) {
        limitador.consumir("suporte-msg", user.getId().toString(), 30, Duration.ofMinutes(1));
        ChamadoSuporte c = buscarChamado(chamadoId);
        exigirDonoOuAdmin(c, user);
        if (c.getStatus() == ChamadoSuporte.Status.RESOLVIDO || c.getStatus() == ChamadoSuporte.Status.DESCARTADO) {
            throw new BusinessException("Este atendimento já foi encerrado. Abra um novo relatório em Ajuda e Suporte se precisar.");
        }

        String texto = dto.getConteudo() == null ? "" : dto.getConteudo().trim();
        if (texto.isEmpty()) throw new BusinessException("Escreva uma mensagem");
        filtroOfensasService.validarMensagemChat(texto);

        LocalDateTime agora = AntiFuroRegras.agora();
        MensagemSuporte msg = mensagemRepository.save(MensagemSuporte.builder()
            .chamado(c)
            .autor(user)
            .autorNome(user.getName())
            .deAdmin(false)
            .conteudo(texto)
            .enviadaEm(agora)
            .build());

        c.setUltimaAtualizacao(agora);
        if (c.getStatus() == ChamadoSuporte.Status.RESPONDIDO) {
            c.setStatus(ChamadoSuporte.Status.EM_ATENDIMENTO);
        }
        chamadoRepository.save(c);

        notificarAdmins("💬 " + user.getName() + " respondeu no atendimento (" + c.getTipo().getLabel() + "): "
            + resumir(texto, 90));

        return toMensagemDTO(msg);
    }

    // ── Operações exclusivas do Painel Master Admin ──

    @Transactional(readOnly = true)
    public List<SuporteDTOs.ChamadoItemDTO> listarTodosAdmin(User admin, String statusFiltro) {
        exigirAdmin(admin);
        LocalDateTime agora = AntiFuroRegras.agora();
        List<ChamadoSuporte> lista;
        if (statusFiltro != null && !statusFiltro.isBlank()) {
            ChamadoSuporte.Status st = parseStatus(statusFiltro);
            lista = chamadoRepository.findByStatusOrderByUltimaAtualizacaoDesc(st);
        } else {
            lista = chamadoRepository.findAllByOrderByUltimaAtualizacaoDesc();
        }
        return lista.stream().map(c -> toChamadoDTO(c, agora)).toList();
    }

    @Transactional(readOnly = true)
    public List<SuporteDTOs.MensagemItemDTO> listarMensagensAdmin(UUID chamadoId, User admin) {
        exigirAdmin(admin);
        ChamadoSuporte c = buscarChamado(chamadoId);
        return mensagemRepository.findByChamadoOrderByEnviadaEmAsc(c).stream()
            .map(this::toMensagemDTO)
            .toList();
    }

    /** Admin responde ao cliente/prestador no chat de suporte: cai no chat.html e no sininho do usuário. */
    @Transactional
    public SuporteDTOs.MensagemItemDTO responderChamadoAdmin(UUID chamadoId, SuporteDTOs.EnviarMensagemRequest dto,
                                                             User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        ChamadoSuporte c = buscarChamado(chamadoId);
        String texto = dto.getConteudo() == null ? "" : dto.getConteudo().trim();
        if (texto.isEmpty()) throw new BusinessException("Escreva a resposta para o usuário");

        LocalDateTime agora = AntiFuroRegras.agora();
        MensagemSuporte msg = mensagemRepository.save(MensagemSuporte.builder()
            .chamado(c)
            .autor(admin)
            .autorNome("Suporte OfferDeman")
            .deAdmin(true)
            .conteudo(texto)
            .enviadaEm(agora)
            .build());

        c.setUltimaAtualizacao(agora);
        if (c.getStatus() == ChamadoSuporte.Status.ABERTO || c.getStatus() == ChamadoSuporte.Status.EM_ATENDIMENTO) {
            c.setStatus(ChamadoSuporte.Status.RESPONDIDO);
        }
        chamadoRepository.save(c);

        User destinatario = resolverDestinatario(c);
        if (destinatario != null) {
            notificationService.criar(destinatario, "SUPORTE",
                "🛡️ Suporte OfferDeman respondeu seu atendimento: " + resumir(texto, 95),
                "/pages/chat.html?suporte=" + c.getId());
        }

        auditService.registrar(admin, "RESPONDER_SUPORTE", "CHAMADO_SUPORTE", chamadoId.toString(),
            "Respondeu atendimento de " + c.getNomeSolicitante() + " (" + c.getEmailSolicitante() + "): "
                + resumir(texto, 120),
            ip, userAgent);

        return toMensagemDTO(msg);
    }

    /** Admin altera status do chamado (Em atendimento / Resolvido / Descartado) e opcionalmente envia mensagem final. */
    @Transactional
    public SuporteDTOs.ChamadoItemDTO atualizarStatusAdmin(UUID chamadoId, SuporteDTOs.AtualizarStatusRequest dto,
                                                           User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        ChamadoSuporte c = buscarChamado(chamadoId);
        ChamadoSuporte.Status novoStatus = parseStatus(dto.getStatus());

        LocalDateTime agora = AntiFuroRegras.agora();
        String resp = dto.getMensagemResposta() == null ? "" : dto.getMensagemResposta().trim();
        if (!resp.isEmpty()) {
            mensagemRepository.save(MensagemSuporte.builder()
                .chamado(c)
                .autor(admin)
                .autorNome("Suporte OfferDeman")
                .deAdmin(true)
                .conteudo(resp)
                .enviadaEm(agora)
                .build());
        }

        c.setStatus(novoStatus);
        c.setUltimaAtualizacao(agora);
        if (novoStatus == ChamadoSuporte.Status.RESOLVIDO || novoStatus == ChamadoSuporte.Status.DESCARTADO) {
            c.setResolvidoPor(admin.getName() + " (" + admin.getEmail() + ")");
            c.setResolvidoEm(agora);
        }
        chamadoRepository.save(c);

        User destinatario = resolverDestinatario(c);
        if (destinatario != null) {
            String msgNotif = !resp.isEmpty()
                ? "🛡️ Suporte (" + novoStatus.getLabel() + "): " + resumir(resp, 95)
                : "🛡️ Seu atendimento de suporte foi marcado como \"" + novoStatus.getLabel() + "\".";
            notificationService.criar(destinatario, "SUPORTE", msgNotif, "/pages/chat.html?suporte=" + c.getId());
        }

        auditService.registrar(admin, "ATUALIZAR_SUPORTE", "CHAMADO_SUPORTE", chamadoId.toString(),
            "Marcou relatório de " + c.getEmailSolicitante() + " como " + novoStatus.getLabel()
                + (!resp.isEmpty() ? " — Resposta: " + resumir(resp, 100) : ""),
            ip, userAgent);

        return toChamadoDTO(c, agora);
    }

    /**
     * Admin inicia conversa de suporte diretamente com qualquer cliente/prestador (a partir de Denúncias ou Usuários).
     * A mensagem chega na hora no chat.html e no sininho do usuário!
     */
    @Transactional
    public SuporteDTOs.ChamadoItemDTO iniciarChatComUsuario(UUID userId, SuporteDTOs.IniciarChatUsuarioRequest dto,
                                                            User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        User alvo = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", userId));

        String texto = dto.getMensagem() == null ? "" : dto.getMensagem().trim();
        if (texto.length() < 2) throw new BusinessException("Escreva a mensagem para o usuário");

        ChamadoSuporte.Tipo tipo = (dto.getTipo() != null && !dto.getTipo().isBlank())
            ? parseTipo(dto.getTipo())
            : ChamadoSuporte.Tipo.ATENDIMENTO_DENUNCIA;

        LocalDateTime agora = AntiFuroRegras.agora();
        ChamadoSuporte c = chamadoRepository.save(ChamadoSuporte.builder()
            .usuario(alvo)
            .nomeSolicitante(alvo.getName())
            .emailSolicitante(alvo.getEmail())
            .tipo(tipo)
            .descricao("Atendimento iniciado pela equipe de moderação: " + resumir(texto, 300))
            .status(ChamadoSuporte.Status.RESPONDIDO)
            .ultimaAtualizacao(agora)
            .build());

        mensagemRepository.save(MensagemSuporte.builder()
            .chamado(c)
            .autor(admin)
            .autorNome("Suporte OfferDeman")
            .deAdmin(true)
            .conteudo(texto)
            .enviadaEm(agora)
            .build());

        notificationService.criar(alvo, "SUPORTE",
            "🛡️ Suporte OfferDeman enviou uma mensagem para você: " + resumir(texto, 95),
            "/pages/chat.html?suporte=" + c.getId());

        auditService.registrar(admin, "RESPONDER_SUPORTE", "CHAMADO_SUPORTE", c.getId().toString(),
            "Iniciou chat de suporte com " + alvo.getName() + " (" + alvo.getEmail() + "): " + resumir(texto, 120),
            ip, userAgent);

        return toChamadoDTO(c, agora);
    }

    @Transactional
    public void desvincularUsuario(User user) {
        for (ChamadoSuporte c : chamadoRepository.findByUsuarioOrderByUltimaAtualizacaoDesc(user)) {
            c.setUsuario(null);
            chamadoRepository.save(c);
        }
        for (MensagemSuporte m : mensagemRepository.findByAutor(user)) {
            m.setAutor(null);
            mensagemRepository.save(m);
        }
    }

    private User resolverDestinatario(ChamadoSuporte c) {
        if (c.getUsuario() != null) return c.getUsuario();
        return userRepository.findByEmail(c.getEmailSolicitante()).orElse(null);
    }

    private void notificarAdmins(String texto) {
        for (User adm : userRepository.findByRoleAndActiveTrue(User.Role.ROLE_ADMIN)) {
            notificationService.criar(adm, "DENUNCIA", texto, "/pages/admin.html?tab=denuncias");
        }
    }

    private ChamadoSuporte buscarChamado(UUID id) {
        return chamadoRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Chamado de suporte", "id", id));
    }

    private void exigirAdmin(User admin) {
        if (admin == null || admin.getRole() != User.Role.ROLE_ADMIN || !admin.isActive()) {
            throw new BusinessException("Acesso restrito a administradores ativos");
        }
    }

    private void exigirDonoOuAdmin(ChamadoSuporte c, User user) {
        if (user == null) throw new BusinessException("Autenticação obrigatória");
        if (user.getRole() == User.Role.ROLE_ADMIN) return;
        boolean mesmoUsuario = c.getUsuario() != null && c.getUsuario().getId().equals(user.getId());
        boolean mesmoEmail = c.getEmailSolicitante() != null && c.getEmailSolicitante().equalsIgnoreCase(user.getEmail());
        if (!mesmoUsuario && !mesmoEmail) {
            throw new BusinessException("Você não tem acesso a este atendimento");
        }
    }

    private SuporteDTOs.ChamadoItemDTO toChamadoDTO(ChamadoSuporte c, LocalDateTime agora) {
        List<MensagemSuporte> msgs = mensagemRepository.findByChamadoOrderByEnviadaEmAsc(c);
        MensagemSuporte ultima = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);
        User u = resolverDestinatario(c);
        return SuporteDTOs.ChamadoItemDTO.builder()
            .id(c.getId())
            .usuarioId(u != null ? u.getId() : null)
            .usuarioSuspenso(u != null && u.estaSuspenso(agora))
            .nomeSolicitante(c.getNomeSolicitante())
            .emailSolicitante(c.getEmailSolicitante())
            .tipo(c.getTipo().name())
            .tipoLabel(c.getTipo().getLabel())
            .descricao(c.getDescricao())
            .status(c.getStatus().name())
            .statusLabel(c.getStatus().getLabel())
            .totalMensagens(msgs.size())
            .ultimaMensagem(ultima != null ? ultima.getConteudo() : c.getDescricao())
            .ultimaAtualizacao(c.getUltimaAtualizacao() != null ? c.getUltimaAtualizacao() : c.getCreatedAt())
            .resolvidoPor(c.getResolvidoPor())
            .resolvidoEm(c.getResolvidoEm())
            .createdAt(c.getCreatedAt())
            .build();
    }

    private SuporteDTOs.MensagemItemDTO toMensagemDTO(MensagemSuporte m) {
        return SuporteDTOs.MensagemItemDTO.builder()
            .id(m.getId())
            .chamadoId(m.getChamado().getId())
            .autorId(m.getAutor() != null ? m.getAutor().getId() : null)
            .autorNome(m.getAutorNome())
            .deAdmin(m.isDeAdmin())
            .conteudo(m.getConteudo())
            .enviadaEm(m.getEnviadaEm())
            .build();
    }

    private static ChamadoSuporte.Tipo parseTipo(String raw) {
        if (raw == null || raw.isBlank()) throw new BusinessException("Selecione o tipo de problema");
        String norm = raw.trim().toUpperCase();
        try {
            return ChamadoSuporte.Tipo.valueOf(norm);
        } catch (IllegalArgumentException e) {
            // Aceita também o texto amigável enviado por clientes antigos
            for (ChamadoSuporte.Tipo t : ChamadoSuporte.Tipo.values()) {
                if (t.getLabel().equalsIgnoreCase(raw.trim())) return t;
            }
            throw new BusinessException("Tipo de problema inválido: " + raw);
        }
    }

    private static ChamadoSuporte.Status parseStatus(String raw) {
        try {
            return ChamadoSuporte.Status.valueOf(raw.trim().toUpperCase());
        } catch (Exception e) {
            throw new BusinessException("Status de chamado inválido: " + raw);
        }
    }

    private static String resumir(String s, int max) {
        if (s == null) return "";
        String limpo = s.replaceAll("\\s+", " ").trim();
        return limpo.length() <= max ? limpo : limpo.substring(0, max - 1) + "…";
    }
}
