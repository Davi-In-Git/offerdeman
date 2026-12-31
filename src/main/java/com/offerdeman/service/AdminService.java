package com.offerdeman.service;

import com.offerdeman.dto.AdminCreateUserRequestDTO;
import com.offerdeman.dto.AdminDTOs;
import com.offerdeman.dto.AdminUpdateUserRequestDTO;
import com.offerdeman.dto.MessageResponseDTO;
import com.offerdeman.dto.ResolverDenunciaRequestDTO;
import com.offerdeman.dto.SuspenderUsuarioRequestDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.*;
import com.offerdeman.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Serviços do Painel Master do Administrador.
 * Todas as operações exigem {@code ROLE_ADMIN} e gravam trilha de auditoria imutável (banco + arquivo) com IP.
 */
@Service
@RequiredArgsConstructor
public class AdminService {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private final UserRepository userRepository;
    private final PrestadorRepository prestadorRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final PedidoRepository pedidoRepository;
    private final PropostaRepository propostaRepository;
    private final ReviewRepository reviewRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final FavoritoRepository favoritoRepository;
    private final NotificationRepository notificationRepository;
    private final DisponibilidadePrestadorRepository disponibilidadeRepository;
    private final VideoCallRepository videoCallRepository;
    private final AdminAuditLogRepository auditLogRepository;
    private final DenunciaConversaRepository denunciaRepository;
    private final ChamadoSuporteRepository chamadoSuporteRepository;
    private final SuporteService suporteService;
    private final SessaoService sessaoService;
    private final NotificationService notificationService;
    private final PasswordEncoder passwordEncoder;
    private final CadastroService cadastroService;
    private final RespostaService respostaService;
    private final PrestadorDashboardService prestadorDashboardService;
    private final AdminAuditService auditService;

    private void exigirAdmin(User admin) {
        if (admin == null || admin.getRole() != User.Role.ROLE_ADMIN || !admin.isActive()) {
            throw new BusinessException("Acesso restrito a administradores ativos");
        }
    }

    @Transactional
    public void registrarCienciaMonitoramento(User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        auditService.registrar(admin, "CIENCIA_MONITORAMENTO_ADMIN", "SISTEMA", admin.getId().toString(),
            "Administrador confirmou ciência do monitoramento integral de ações e IP", ip, userAgent);
    }

    @Transactional(readOnly = true)
    public AdminDTOs.ResumoDTO obterResumo(User admin, String ip) {
        exigirAdmin(admin);
        LocalDateTime agora = AntiFuroRegras.agora();
        YearMonth mesAtual = YearMonth.from(agora.toLocalDate());

        List<User> usuarios = userRepository.findAll();
        List<Prestador> prestadores = prestadorRepository.findAll();
        List<Agendamento> agendamentos = agendamentoRepository.findAll();
        List<Pedido> pedidos = pedidoRepository.findAll();
        List<Review> reviews = reviewRepository.findAll();

        long clientes = usuarios.stream().filter(u -> u.getRole() == User.Role.CONSUMIDOR).count();
        long prestUsers = usuarios.stream().filter(u -> u.getRole() == User.Role.PRESTADOR).count();
        long admins = usuarios.stream().filter(u -> u.getRole() == User.Role.ROLE_ADMIN).count();
        long ativos = usuarios.stream().filter(User::isActive).count();
        long incompletos = usuarios.stream()
            .filter(u -> u.getRole() != User.Role.ROLE_ADMIN && !cadastroService.pendencias(u).isEmpty())
            .count();

        Map<String, Long> niveis = new LinkedHashMap<>();
        niveis.put("DIAMANTE", 0L);
        niveis.put("OURO", 0L);
        niveis.put("PRATA", 0L);
        niveis.put("BRONZE", 0L);

        long atendendo = 0;
        long verificados = 0;
        for (Prestador p : prestadores) {
            if (cadastroService.estaAtendendo(p)) atendendo++;
            if (p.isVerificado()) verificados++;
            List<Review> rvs = reviewRepository.findByPrestadorOrderByCreatedAtDesc(p);
            double media = rvs.stream().mapToInt(Review::getRating).average().orElse(0.0);
            long comp = agendamentoRepository.countByPrestadorAndPrestadorCompareceuTrue(p);
            long reg = agendamentoRepository.countByPrestadorAndPrestadorCompareceuNotNull(p);
            RespostaService.MetricasResposta resp = respostaService.calcularMetricas(p, agora);
            PrestadorNivelRegras.ResultadoNivel n = prestadorDashboardService.calcularNivel(
                p, media, comp, reg, resp.taxaRespostaPercentual());
            niveis.merge(n.codigo(), 1L, Long::sum);
        }

        BigDecimal movMes = BigDecimal.ZERO;
        BigDecimal movTotal = BigDecimal.ZERO;
        for (Agendamento a : agendamentos) {
            if (a.getStatus() == Agendamento.Status.CONCLUIDO && a.getValorCombinado() != null) {
                movTotal = movTotal.add(a.getValorCombinado());
                if (YearMonth.from(a.getData()).equals(mesAtual)) {
                    movMes = movMes.add(a.getValorCombinado());
                }
            }
        }
        for (Pedido p : pedidos) {
            if (p.getStatus() == Pedido.Status.CONCLUIDO && p.getValor() != null && p.getPrestador() != null) {
                movTotal = movTotal.add(p.getValor());
                LocalDate dt = p.getUpdatedAt() != null ? p.getUpdatedAt().toLocalDate()
                    : (p.getCreatedAt() != null ? p.getCreatedAt().toLocalDate() : agora.toLocalDate());
                if (YearMonth.from(dt).equals(mesAtual)) {
                    movMes = movMes.add(p.getValor());
                }
            }
        }

        // Rankings reais de serviços e regiões
        Map<String, Long> porServico = new HashMap<>();
        for (Pedido p : pedidos) {
            if (p.getCategoria() != null) porServico.merge(p.getCategoria().getLabel(), 1L, Long::sum);
        }
        for (Agendamento a : agendamentos) {
            if (a.getPrestador().getCategoria() != null) {
                porServico.merge(a.getPrestador().getCategoria().getLabel(), 1L, Long::sum);
            }
        }
        List<AdminDTOs.ContagemItem> topServicos = porServico.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(8)
            .map(e -> new AdminDTOs.ContagemItem(e.getKey(), e.getValue()))
            .toList();

        Map<String, Long> porRegiao = new HashMap<>();
        for (User u : usuarios) {
            if (u.getRole() == User.Role.CONSUMIDOR && u.getRegiao() != null) {
                porRegiao.merge(u.getRegiao().getLabel(), 1L, Long::sum);
            }
        }
        for (Pedido p : pedidos) {
            if (p.getRegiao() != null) porRegiao.merge(p.getRegiao().getLabel(), 1L, Long::sum);
        }
        List<AdminDTOs.ContagemItem> topRegioes = porRegiao.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(8)
            .map(e -> new AdminDTOs.ContagemItem(e.getKey(), e.getValue()))
            .toList();

        double mediaGeral = Math.round(reviews.stream().mapToInt(Review::getRating).average().orElse(0.0) * 10.0) / 10.0;
        String nomeMes = mesAtual.getMonth().getDisplayName(TextStyle.FULL, PT_BR);
        nomeMes = nomeMes.substring(0, 1).toUpperCase(PT_BR) + nomeMes.substring(1) + "/" + mesAtual.getYear();

        return AdminDTOs.ResumoDTO.builder()
            .saudacao(PrestadorNivelRegras.saudacaoPorHorario(agora.toLocalTime()))
            .adminNome(admin.getName())
            .adminEmail(admin.getEmail())
            .ipAtual(ip != null ? ip : "desconhecido")
            .mesReferenciaLabel(nomeMes)
            .totalUsuarios(usuarios.size())
            .totalClientes(clientes)
            .totalPrestadores(prestUsers)
            .totalAdmins(admins)
            .usuariosAtivos(ativos)
            .usuariosInativos(usuarios.size() - ativos)
            .prestadoresAtendendo(atendendo)
            .prestadoresVerificados(verificados)
            .cadastrosIncompletos(incompletos)
            .niveisPrestadores(niveis)
            .totalAgendamentos(agendamentos.size())
            .agendamentosPendentes(agendamentos.stream().filter(a -> a.getStatus() == Agendamento.Status.PENDENTE).count())
            .agendamentosConfirmados(agendamentos.stream().filter(a -> a.getStatus() == Agendamento.Status.CONFIRMADO).count())
            .agendamentosConcluidos(agendamentos.stream().filter(a -> a.getStatus() == Agendamento.Status.CONCLUIDO).count())
            .agendamentosCancelados(agendamentos.stream().filter(a -> a.getStatus() == Agendamento.Status.CANCELADO).count())
            .faltasPrestadores(agendamentos.stream().filter(a -> Boolean.FALSE.equals(a.getPrestadorCompareceu())).count())
            .faltasClientes(agendamentos.stream().filter(a -> Boolean.FALSE.equals(a.getClienteCompareceu())).count())
            .totalPedidos(pedidos.size())
            .pedidosAbertos(pedidos.stream().filter(p -> p.getStatus() == Pedido.Status.ABERTO).count())
            .pedidosEmAndamento(pedidos.stream().filter(p -> p.getStatus() == Pedido.Status.EM_ANDAMENTO).count())
            .pedidosConcluidos(pedidos.stream().filter(p -> p.getStatus() == Pedido.Status.CONCLUIDO).count())
            .pedidosCancelados(pedidos.stream().filter(p -> p.getStatus() == Pedido.Status.CANCELADO).count())
            .totalPropostas(propostaRepository.count())
            .movimentacaoMes(movMes)
            .movimentacaoTotal(movTotal)
            .totalAvaliacoes(reviews.size())
            .mediaGeralAvaliacoes(mediaGeral)
            .totalConversas(conversationRepository.count())
            .totalMensagens(messageRepository.count())
            .alertasChatDisparados(messageRepository.countByAlertaIsNotNull())
            .totalLogsAuditoria(auditLogRepository.count())
            .denunciasAbertas(denunciaRepository.countByStatusIn(
                EnumSet.of(DenunciaConversa.Status.ABERTA, DenunciaConversa.Status.EM_ANALISE)))
            .chamadosSuporteAbertos(chamadoSuporteRepository.countByStatusIn(SuporteService.ABERTOS))
            .usuariosSuspensos(usuarios.stream().filter(u -> u.estaSuspenso(agora)).count())
            .topServicos(topServicos)
            .topRegioes(topRegioes)
            .build();
    }

    @Transactional(readOnly = true)
    public List<AdminDTOs.UserItemDTO> listarUsuarios(User admin, String roleFiltro, String busca) {
        exigirAdmin(admin);
        LocalDateTime agora = AntiFuroRegras.agora();
        String termo = busca == null ? "" : busca.trim().toLowerCase();
        Map<UUID, Prestador> prestPorUsuario = prestadorRepository.findAll().stream()
            .collect(Collectors.toMap(p -> p.getUsuario().getId(), p -> p, (a, b) -> a));

        return userRepository.findAll().stream()
            .filter(u -> roleFiltro == null || roleFiltro.isBlank() || u.getRole().name().equalsIgnoreCase(roleFiltro.trim()))
            .filter(u -> termo.isEmpty()
                || (u.getName() != null && u.getName().toLowerCase().contains(termo))
                || (u.getEmail() != null && u.getEmail().toLowerCase().contains(termo)))
            .sorted(Comparator.comparing(User::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
            .map(u -> toUserItem(u, prestPorUsuario.get(u.getId()), agora))
            .toList();
    }

    @Transactional
    public AdminDTOs.UserItemDTO criarUsuario(AdminCreateUserRequestDTO dto, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        String email = AuthService.normalizarEmail(dto.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessException("Email já cadastrado");
        }

        User.Role role = parseRoleAdmin(dto.getRole());
        Prestador.RegiaoAtendimento regiao = null;
        if (dto.getRegiao() != null && !dto.getRegiao().isBlank()) {
            regiao = Prestador.RegiaoAtendimento.deNome(dto.getRegiao());
            if (regiao == null) throw new BusinessException("Região inválida: " + dto.getRegiao());
        }

        User novo = userRepository.save(User.builder()
            .name(dto.getName().trim())
            .email(email)
            .password(passwordEncoder.encode(dto.getPassword()))
            .role(role)
            .regiao(regiao)
            .cep(CadastroService.normalizarCep(dto.getCep()))
            .active(true)
            .build());

        Prestador perfil = null;
        if (role == User.Role.PRESTADOR) {
            Prestador.Categoria cat = null;
            if (dto.getCategoria() != null && !dto.getCategoria().isBlank()) {
                cat = parseCategoria(dto.getCategoria());
            }
            perfil = prestadorRepository.save(Prestador.builder()
                .usuario(novo)
                .categoria(cat)
                .cep(CadastroService.normalizarCep(dto.getCep()))
                .atendeTodoDf(Boolean.TRUE.equals(dto.getAtendeTodoDf()))
                .descricao(dto.getDescricao())
                .verificado(Boolean.TRUE.equals(dto.getVerificado()))
                .ativo(true)
                .build());
        }

        String acao = role == User.Role.ROLE_ADMIN ? "CRIAR_ADMIN" : "CRIAR_USUARIO";
        auditService.registrar(admin, acao, "USER", novo.getId().toString(),
            "Conta criada: " + novo.getName() + " <" + novo.getEmail() + "> papel=" + role.name()
                + (perfil != null && perfil.isVerificado() ? " [VERIFICADO/DIAMANTE]" : ""),
            ip, userAgent);

        return toUserItem(novo, perfil, AntiFuroRegras.agora());
    }

    @Transactional
    public AdminDTOs.UserItemDTO atualizarUsuario(UUID id, AdminUpdateUserRequestDTO dto, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        User alvo = userRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", id));

        List<String> mudancas = new ArrayList<>();

        if (dto.getName() != null && !dto.getName().isBlank() && !dto.getName().trim().equals(alvo.getName())) {
            mudancas.add("nome: '" + alvo.getName() + "' -> '" + dto.getName().trim() + "'");
            alvo.setName(dto.getName().trim());
        }

        // Troca de e-mail/Gmail preservando 100% dos dados vinculados ao UUID do usuário
        if (dto.getEmail() != null && !dto.getEmail().isBlank()) {
            String novoEmail = AuthService.normalizarEmail(dto.getEmail());
            if (!novoEmail.equalsIgnoreCase(alvo.getEmail())) {
                if (userRepository.existsByEmailIgnoreCase(novoEmail)) {
                    throw new BusinessException("Este e-mail já está em uso por outra conta");
                }
                mudancas.add("email: " + alvo.getEmail() + " -> " + novoEmail);
                alvo.setEmail(novoEmail);
                alvo.setSenhaAlteradaEm(Instant.now());
            }
        }

        // Redefinição de senha preservando dados + invalidando sessões antigas (nunca registra a senha em texto puro)
        if (dto.getNovaSenha() != null && !dto.getNovaSenha().isBlank()) {
            alvo.setPassword(passwordEncoder.encode(dto.getNovaSenha()));
            alvo.setSenhaAlteradaEm(Instant.now());
            mudancas.add("senha redefinida (sessões antigas invalidadas)");
        }

        if (dto.getCep() != null) {
            alvo.setCep(CadastroService.normalizarCep(dto.getCep()));
            mudancas.add("cep atualizado");
        }

        if (dto.getRegiao() != null) {
            if (dto.getRegiao().isBlank()) {
                alvo.setRegiao(null);
                mudancas.add("região removida");
            } else {
                Prestador.RegiaoAtendimento reg = Prestador.RegiaoAtendimento.deNome(dto.getRegiao());
                if (reg == null) throw new BusinessException("Região inválida: " + dto.getRegiao());
                alvo.setRegiao(reg);
                mudancas.add("região: " + reg.getLabel());
            }
        }

        if (dto.getActive() != null && dto.getActive() != alvo.isActive()) {
            if (!dto.getActive()) {
                if (alvo.getId().equals(admin.getId())) {
                    throw new BusinessException("Você não pode desativar sua própria conta de administrador");
                }
                if (alvo.getRole() == User.Role.ROLE_ADMIN && userRepository.countByRoleAndActiveTrue(User.Role.ROLE_ADMIN) <= 1) {
                    throw new BusinessException("Não é possível desativar o último administrador ativo do sistema");
                }
            }
            alvo.setActive(dto.getActive());
            mudancas.add(dto.getActive() ? "conta ativada" : "conta desativada");
        }

        userRepository.save(alvo);

        Prestador perfil = prestadorRepository.findByUsuario(alvo).orElse(null);
        if (perfil != null) {
            if (dto.getCategoria() != null && !dto.getCategoria().isBlank()) {
                Prestador.Categoria cat = parseCategoria(dto.getCategoria());
                perfil.setCategoria(cat);
                mudancas.add("categoria: " + cat.getLabel());
            }
            if (dto.getVerificado() != null && dto.getVerificado() != perfil.isVerificado()) {
                perfil.setVerificado(dto.getVerificado());
                mudancas.add(dto.getVerificado() ? "verificado=true (Diamante)" : "verificado=false");
            }
            if (dto.getPrestadorAtivo() != null && dto.getPrestadorAtivo() != perfil.isAtivo()) {
                perfil.setAtivo(dto.getPrestadorAtivo());
                mudancas.add(dto.getPrestadorAtivo() ? "anúncio ativado" : "anúncio desativado");
            }
            prestadorRepository.save(perfil);
        }

        String resumo = mudancas.isEmpty() ? "Nenhuma alteração aplicada" : String.join("; ", mudancas);
        auditService.registrar(admin, "EDITAR_USUARIO", "USER", alvo.getId().toString(),
            "Alvo: " + alvo.getEmail() + " | " + resumo, ip, userAgent);

        return toUserItem(alvo, perfil, AntiFuroRegras.agora());
    }

    @Transactional
    public void excluirUsuario(UUID id, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        User alvo = userRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", id));

        if (alvo.getId().equals(admin.getId())) {
            throw new BusinessException("Você não pode excluir sua própria conta de administrador");
        }
        if (alvo.getRole() == User.Role.ROLE_ADMIN && userRepository.countByRoleAndActiveTrue(User.Role.ROLE_ADMIN) <= 1) {
            throw new BusinessException("Não é possível excluir o último administrador ativo do sistema");
        }

        String resumoAlvo = alvo.getName() + " <" + alvo.getEmail() + "> (" + alvo.getRole().name() + ")";
        Prestador perfil = prestadorRepository.findByUsuario(alvo).orElse(null);

        // Limpeza em ordem segura de integridade referencial
        desvincularDenunciasDoUsuario(alvo);
        suporteService.desvincularUsuario(alvo);
        sessaoService.apagarDoUsuario(alvo);
        notificationRepository.deleteByUsuario(alvo);
        favoritoRepository.deleteByCliente(alvo);
        videoCallRepository.deleteByCreatedBy(alvo);
        reviewRepository.deleteByCliente(alvo);

        if (perfil != null) {
            favoritoRepository.deleteByPrestador(perfil);
            reviewRepository.deleteByPrestador(perfil);
            propostaRepository.deleteByPrestador(perfil);
            for (Agendamento a : agendamentoRepository.findByPrestador(perfil)) {
                excluirAgendamentoInterno(a);
            }
            for (Conversation c : conversationRepository.findByPrestador(perfil)) {
                desvincularDenunciasDaConversa(c);
                messageRepository.deleteByConversation(c);
                conversationRepository.delete(c);
            }
            for (Pedido p : pedidoRepository.findByPrestador(perfil)) {
                p.setPrestador(null);
                pedidoRepository.save(p);
            }
            disponibilidadeRepository.deleteByPrestador(perfil);
            prestadorRepository.delete(perfil);
        }

        for (Agendamento a : agendamentoRepository.findByCliente(alvo)) {
            excluirAgendamentoInterno(a);
        }
        for (Conversation c : conversationRepository.findByClienteOrderByUpdatedAtDesc(alvo)) {
            desvincularDenunciasDaConversa(c);
            messageRepository.deleteByConversation(c);
            conversationRepository.delete(c);
        }
        messageRepository.deleteBySender(alvo);
        for (Pedido p : pedidoRepository.findByCliente(alvo)) {
            propostaRepository.deleteByPedido(p);
            pedidoRepository.delete(p);
        }

        userRepository.delete(alvo);

        auditService.registrar(admin, "EXCLUIR_USUARIO", "USER", id.toString(),
            "Conta excluída com limpeza de dependências: " + resumoAlvo, ip, userAgent);
    }

    @Transactional
    public AdminDTOs.UserItemDTO verificarPrestador(UUID prestadorId, boolean verificado, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        Prestador p = prestadorRepository.findById(prestadorId)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", prestadorId));
        p.setVerificado(verificado);
        prestadorRepository.save(p);

        auditService.registrar(admin, verificado ? "VERIFICAR_PRESTADOR" : "REMOVER_VERIFICACAO",
            "PRESTADOR", prestadorId.toString(),
            p.getUsuario().getName() + " <" + p.getUsuario().getEmail() + "> -> verificado=" + verificado
                + (verificado ? " (Nível Diamante concedido)" : ""),
            ip, userAgent);

        return toUserItem(p.getUsuario(), p, AntiFuroRegras.agora());
    }

    @Transactional
    public AdminDTOs.UserItemDTO alterarAtivoPrestador(UUID prestadorId, boolean ativo, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        Prestador p = prestadorRepository.findById(prestadorId)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", prestadorId));
        p.setAtivo(ativo);
        prestadorRepository.save(p);

        auditService.registrar(admin, ativo ? "ATIVAR_PRESTADOR" : "DESATIVAR_PRESTADOR",
            "PRESTADOR", prestadorId.toString(),
            p.getUsuario().getName() + " <" + p.getUsuario().getEmail() + "> -> anuncioAtivo=" + ativo,
            ip, userAgent);

        return toUserItem(p.getUsuario(), p, AntiFuroRegras.agora());
    }

    @Transactional
    public List<AdminDTOs.ConversaItemDTO> listarConversas(User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        List<Conversation> conversas = conversationRepository.findAll().stream()
            .sorted(Comparator.comparing(Conversation::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
            .toList();

        auditService.registrar(admin, "VISUALIZAR_CONVERSAS", "CONVERSATION", "TODAS",
            "Listou " + conversas.size() + " conversas da plataforma", ip, userAgent);

        return conversas.stream().map(c -> {
            List<Message> msgs = messageRepository.findByConversationOrderByTimestampAsc(c);
            Message ultima = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);
            long alertas = msgs.stream().filter(m -> m.getAlerta() != null).count();
            return AdminDTOs.ConversaItemDTO.builder()
                .id(c.getId())
                .clienteId(c.getCliente().getId())
                .clienteNome(c.getCliente().getName())
                .clienteEmail(c.getCliente().getEmail())
                .prestadorId(c.getPrestador().getId())
                .prestadorNome(c.getPrestador().getUsuario().getName())
                .prestadorEmail(c.getPrestador().getUsuario().getEmail())
                .categoriaLabel(c.getPrestador().getCategoria() != null ? c.getPrestador().getCategoria().getLabel() : null)
                .totalMensagens(msgs.size())
                .alertasSeguranca(alertas)
                .ultimaMensagem(ultima != null ? ultima.getContent() : null)
                .ultimaAtualizacao(ultima != null ? ultima.getTimestamp() : c.getUpdatedAt())
                .build();
        }).toList();
    }

    @Transactional
    public List<MessageResponseDTO> lerMensagensConversa(UUID conversaId, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        Conversation c = conversationRepository.findById(conversaId)
            .orElseThrow(() -> new ResourceNotFoundException("Conversa", "id", conversaId));

        List<Message> msgs = messageRepository.findByConversationOrderByTimestampAsc(c);

        auditService.registrar(admin, "VISUALIZAR_MENSAGENS_CONVERSA", "CONVERSATION", conversaId.toString(),
            "Acessou conversa entre " + c.getCliente().getEmail() + " e " + c.getPrestador().getUsuario().getEmail()
                + " (" + msgs.size() + " mensagens)", ip, userAgent);

        return msgs.stream().map(m -> MessageResponseDTO.builder()
            .id(m.getId())
            .conversationId(c.getId())
            .senderId(m.getSender().getId())
            .senderNome(m.getSender().getName())
            .content(m.getContent())
            .timestamp(m.getTimestamp())
            .alerta(m.getAlerta() != null ? m.getAlerta().name() : null)
            .build()).toList();
    }

    @Transactional
    public void excluirConversa(UUID conversaId, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        Conversation c = conversationRepository.findById(conversaId)
            .orElseThrow(() -> new ResourceNotFoundException("Conversa", "id", conversaId));
        String info = c.getCliente().getEmail() + " <-> " + c.getPrestador().getUsuario().getEmail();
        desvincularDenunciasDaConversa(c);
        messageRepository.deleteByConversation(c);
        conversationRepository.delete(c);
        auditService.registrar(admin, "EXCLUIR_CONVERSA", "CONVERSATION", conversaId.toString(),
            "Conversa removida: " + info, ip, userAgent);
    }

    @Transactional
    public AdminDTOs.UserItemDTO suspenderUsuario(UUID userId, SuspenderUsuarioRequestDTO dto, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        User alvo = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", userId));

        if (alvo.getId().equals(admin.getId())) {
            throw new BusinessException("Você não pode suspender sua própria conta de administrador");
        }
        if (alvo.getRole() == User.Role.ROLE_ADMIN) {
            long adminsDisponiveis = userRepository.findByRoleAndActiveTrue(User.Role.ROLE_ADMIN).stream()
                .filter(u -> !u.estaSuspenso(AntiFuroRegras.agora()))
                .count();
            if (adminsDisponiveis <= 1) {
                throw new BusinessException("Não é possível suspender o último administrador ativo do sistema");
            }
        }

        SuspensaoRegras.Duracao duracao = SuspensaoRegras.Duracao.deCodigo(dto.getDuracao());
        String motivo = dto.getMotivo() == null ? "" : dto.getMotivo().trim();
        if (motivo.length() < 5) {
            throw new BusinessException("Informe o motivo da suspensão (mínimo 5 caracteres)");
        }

        LocalDateTime agora = AntiFuroRegras.agora();
        LocalDateTime ate = SuspensaoRegras.calcularTermino(agora, duracao);

        alvo.setSuspensoEm(agora);
        alvo.setSuspensoAte(ate);
        alvo.setMotivoSuspensao(motivo);
        alvo.setSenhaAlteradaEm(Instant.now());
        userRepository.save(alvo);

        notificationService.criar(alvo, "SUSPENSAO",
            "Sua conta foi suspensa da plataforma por " + duracao.getLabel()
                + " (liberação em " + SuspensaoRegras.formatarLiberacao(ate) + "). Motivo: " + motivo,
            "/pages/ajuda.html");

        auditService.registrar(admin, "SUSPENDER_USUARIO", "USER", alvo.getId().toString(),
            "Suspendeu " + alvo.getName() + " (" + alvo.getEmail() + ") por " + duracao.getLabel()
                + " até " + SuspensaoRegras.formatarLiberacao(ate) + ". Motivo: " + motivo,
            ip, userAgent);

        Prestador perfil = prestadorRepository.findByUsuario(alvo).orElse(null);
        return toUserItem(alvo, perfil, agora);
    }

    @Transactional
    public AdminDTOs.UserItemDTO removerSuspensao(UUID userId, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        User alvo = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", userId));

        alvo.setSuspensoAte(null);
        alvo.setMotivoSuspensao(null);
        alvo.setSuspensoEm(null);
        userRepository.save(alvo);

        notificationService.criar(alvo, "SUSPENSAO",
            "A suspensão da sua conta foi removida pela moderação. Você já pode acessar a plataforma normalmente.",
            "/pages/dashboard.html");

        auditService.registrar(admin, "REMOVER_SUSPENSAO", "USER", alvo.getId().toString(),
            "Removeu a suspensão da conta de " + alvo.getName() + " (" + alvo.getEmail() + ")",
            ip, userAgent);

        Prestador perfil = prestadorRepository.findByUsuario(alvo).orElse(null);
        return toUserItem(alvo, perfil, AntiFuroRegras.agora());
    }

    @Transactional(readOnly = true)
    public List<AdminDTOs.DenunciaItemDTO> listarDenuncias(User admin, String statusFiltro) {
        exigirAdmin(admin);
        List<DenunciaConversa> lista;
        if (statusFiltro != null && !statusFiltro.isBlank()) {
            try {
                DenunciaConversa.Status st = DenunciaConversa.Status.valueOf(statusFiltro.trim().toUpperCase());
                lista = denunciaRepository.findByStatusOrderByCreatedAtDesc(st);
            } catch (IllegalArgumentException e) {
                throw new BusinessException("Status de denúncia inválido: " + statusFiltro);
            }
        } else {
            lista = denunciaRepository.findAllByOrderByCreatedAtDesc();
        }
        return lista.stream().map(DenunciaService::toDTO).toList();
    }

    @Transactional
    public AdminDTOs.DenunciaItemDTO tratarDenuncia(UUID denunciaId, ResolverDenunciaRequestDTO dto, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        DenunciaConversa d = denunciaRepository.findById(denunciaId)
            .orElseThrow(() -> new ResourceNotFoundException("Denúncia", "id", denunciaId));

        DenunciaConversa.Status novoStatus;
        try {
            novoStatus = DenunciaConversa.Status.valueOf(dto.getStatus().trim().toUpperCase());
        } catch (Exception e) {
            throw new BusinessException("Status inválido. Use: EM_ANALISE, RESOLVIDA ou DESCARTADA");
        }

        d.setStatus(novoStatus);
        if (dto.getObservacaoAdmin() != null) {
            String obs = dto.getObservacaoAdmin().trim();
            d.setObservacaoAdmin(obs.isEmpty() ? null : obs);
        }
        d.setResolvidaPor(admin.getName() + " (" + admin.getEmail() + ")");
        d.setResolvidaEm(AntiFuroRegras.agora());
        denunciaRepository.save(d);

        if (d.getDenunciante() != null && (novoStatus == DenunciaConversa.Status.RESOLVIDA || novoStatus == DenunciaConversa.Status.DESCARTADA)) {
            notificationService.criar(d.getDenunciante(), "DENUNCIA",
                "Sua denúncia contra " + d.getDenunciadoNome() + " foi marcada como \"" + novoStatus.getLabel() + "\" pela equipe de moderação.",
                "/pages/notificacoes.html");
        }

        auditService.registrar(admin, "TRATAR_DENUNCIA", "DENUNCIA", denunciaId.toString(),
            "Atualizou denúncia (" + d.getMotivo().getLabel() + ") de " + d.getDenuncianteEmail()
                + " contra " + d.getDenunciadoEmail() + " para " + novoStatus.getLabel()
                + (d.getObservacaoAdmin() != null ? " — Obs.: " + d.getObservacaoAdmin() : ""),
            ip, userAgent);

        return DenunciaService.toDTO(d);
    }

    @Transactional(readOnly = true)
    public AdminDTOs.OperacoesDTO listarOperacoes(User admin) {
        exigirAdmin(admin);

        List<AdminDTOs.AgendamentoAdminItem> ags = agendamentoRepository.findAll().stream()
            .sorted(Comparator.comparing(Agendamento::getData).reversed().thenComparing(Agendamento::getHoraInicio).reversed())
            .limit(80)
            .map(a -> AdminDTOs.AgendamentoAdminItem.builder()
                .id(a.getId())
                .data(a.getData())
                .horaInicio(AntiFuroRegras.formatarHora(a.getHoraInicio()))
                .clienteNome(a.getCliente().getName())
                .prestadorNome(a.getPrestador().getUsuario().getName())
                .categoriaLabel(a.getPrestador().getCategoria() != null ? a.getPrestador().getCategoria().getLabel() : null)
                .status(a.getStatus().name())
                .valorCombinado(a.getValorCombinado())
                .build())
            .toList();

        List<AdminDTOs.PedidoAdminItem> peds = pedidoRepository.findAll().stream()
            .sorted(Comparator.comparing(Pedido::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
            .limit(80)
            .map(p -> AdminDTOs.PedidoAdminItem.builder()
                .id(p.getId())
                .clienteNome(p.getCliente().getName())
                .prestadorNome(p.getPrestador() != null ? p.getPrestador().getUsuario().getName() : null)
                .categoriaLabel(p.getCategoria() != null ? p.getCategoria().getLabel() : null)
                .regiaoLabel(p.getRegiao() != null ? p.getRegiao().getLabel() : null)
                .descricao(p.getDescricao())
                .status(p.getStatus().name())
                .valor(p.getValor())
                .createdAt(p.getCreatedAt())
                .build())
            .toList();

        List<AdminDTOs.ReviewAdminItem> rvs = reviewRepository.findAll().stream()
            .sorted(Comparator.comparing(Review::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
            .limit(80)
            .map(r -> AdminDTOs.ReviewAdminItem.builder()
                .id(r.getId())
                .clienteNome(r.getCliente().getName())
                .prestadorNome(r.getPrestador().getUsuario().getName())
                .rating(r.getRating())
                .comment(r.getComment())
                .verificada(r.getAgendamento() != null)
                .createdAt(r.getCreatedAt())
                .build())
            .toList();

        return AdminDTOs.OperacoesDTO.builder()
            .agendamentos(ags)
            .pedidos(peds)
            .avaliacoes(rvs)
            .build();
    }

    @Transactional
    public void excluirAgendamento(UUID id, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        Agendamento a = agendamentoRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Agendamento", "id", id));
        String info = a.getCliente().getEmail() + " -> " + a.getPrestador().getUsuario().getEmail() + " em " + a.getData();
        excluirAgendamentoInterno(a);
        auditService.registrar(admin, "EXCLUIR_AGENDAMENTO", "AGENDAMENTO", id.toString(),
            "Agendamento excluído: " + info, ip, userAgent);
    }

    @Transactional
    public void excluirPedido(UUID id, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        Pedido p = pedidoRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Pedido", "id", id));
        String info = "Cliente " + p.getCliente().getEmail() + " | " + (p.getDescricao() != null ? p.getDescricao() : "");
        propostaRepository.deleteByPedido(p);
        pedidoRepository.delete(p);
        auditService.registrar(admin, "EXCLUIR_PEDIDO", "PEDIDO", id.toString(),
            "Pedido excluído: " + info, ip, userAgent);
    }

    @Transactional
    public void excluirAvaliacao(UUID id, User admin, String ip, String userAgent) {
        exigirAdmin(admin);
        Review r = reviewRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Avaliação", "id", id));
        String info = r.getCliente().getEmail() + " -> " + r.getPrestador().getUsuario().getEmail() + " (" + r.getRating() + "★)";
        reviewRepository.delete(r);
        auditService.registrar(admin, "EXCLUIR_AVALIACAO", "REVIEW", id.toString(),
            "Avaliação moderada/removida: " + info, ip, userAgent);
    }

    @Transactional(readOnly = true)
    public List<AdminDTOs.AuditLogDTO> listarLogs(User admin) {
        exigirAdmin(admin);
        return auditService.listarRecentes().stream()
            .map(l -> AdminDTOs.AuditLogDTO.builder()
                .id(l.getId())
                .adminId(l.getAdminId())
                .adminEmail(l.getAdminEmail())
                .adminNome(l.getAdminNome())
                .acao(l.getAcao())
                .entidadeAlvo(l.getEntidadeAlvo())
                .alvoId(l.getAlvoId())
                .detalhes(l.getDetalhes())
                .ipAddress(l.getIpAddress())
                .userAgent(l.getUserAgent())
                .createdAt(l.getCreatedAt())
                .build())
            .toList();
    }

    private void desvincularDenunciasDaConversa(Conversation c) {
        List<DenunciaConversa> lista = denunciaRepository.findByConversation(c);
        for (DenunciaConversa d : lista) {
            d.setConversation(null);
            denunciaRepository.save(d);
        }
    }

    private void desvincularDenunciasDoUsuario(User u) {
        for (DenunciaConversa d : denunciaRepository.findByDenunciante(u)) {
            d.setDenunciante(null);
            denunciaRepository.save(d);
        }
        for (DenunciaConversa d : denunciaRepository.findByDenunciado(u)) {
            d.setDenunciado(null);
            denunciaRepository.save(d);
        }
    }

    private void excluirAgendamentoInterno(Agendamento a) {
        videoCallRepository.deleteByAgendamento(a);
        reviewRepository.deleteByAgendamento(a);
        agendamentoRepository.delete(a);
    }

    private AdminDTOs.UserItemDTO toUserItem(User u, Prestador p, LocalDateTime agora) {
        List<String> pendencias = cadastroService.pendencias(u);
        AdminDTOs.UserItemDTO.UserItemDTOBuilder b = AdminDTOs.UserItemDTO.builder()
            .id(u.getId())
            .name(u.getName())
            .email(u.getEmail())
            .role(u.getRole().name())
            .roleLabel(u.getRole().getDisplayName())
            .active(u.isActive())
            .regiao(u.getRegiao() != null ? u.getRegiao().name() : null)
            .regiaoLabel(u.getRegiao() != null ? u.getRegiao().getLabel() : null)
            .cep(u.getCep())
            .cadastroCompleto(pendencias.isEmpty())
            .pendencias(pendencias)
            .createdAt(u.getCreatedAt())
            .suspenso(u.estaSuspenso(agora))
            .suspensoAte(u.estaSuspenso(agora) ? u.getSuspensoAte() : null)
            .suspensoAteFormatado(u.estaSuspenso(agora) ? SuspensaoRegras.formatarLiberacao(u.getSuspensoAte()) : null)
            .tempoRestanteSuspensao(u.estaSuspenso(agora) ? SuspensaoRegras.formatarTempoRestante(agora, u.getSuspensoAte()) : null)
            .motivoSuspensao(u.estaSuspenso(agora) ? u.getMotivoSuspensao() : null);

        if (p != null) {
            List<Review> rvs = reviewRepository.findByPrestadorOrderByCreatedAtDesc(p);
            double media = Math.round(rvs.stream().mapToInt(Review::getRating).average().orElse(0.0) * 10.0) / 10.0;
            long comp = agendamentoRepository.countByPrestadorAndPrestadorCompareceuTrue(p);
            long reg = agendamentoRepository.countByPrestadorAndPrestadorCompareceuNotNull(p);
            RespostaService.MetricasResposta resp = respostaService.calcularMetricas(p, agora);

            List<Agendamento> ags = agendamentoRepository
                .findByPrestadorAndStatusOrderByDataDescHoraInicioDesc(p, Agendamento.Status.CONCLUIDO);
            List<Pedido> peds = pedidoRepository
                .findByPrestadorAndStatusOrderByUpdatedAtDesc(p, Pedido.Status.CONCLUIDO);
            BigDecimal mov = BigDecimal.ZERO;
            for (Agendamento a : ags) if (a.getValorCombinado() != null) mov = mov.add(a.getValorCombinado());
            for (Pedido pd : peds) if (pd.getValor() != null) mov = mov.add(pd.getValor());

            PrestadorNivelRegras.ResultadoNivel n = PrestadorNivelRegras.avaliar(
                p.isVerificado(), ags.size() + peds.size(), media,
                reg > 0 ? (int) Math.round((comp * 100.0) / reg) : null,
                resp.taxaRespostaPercentual());

            b.prestadorId(p.getId())
                .categoria(p.getCategoria() != null ? p.getCategoria().name() : null)
                .categoriaLabel(p.getCategoria() != null ? p.getCategoria().getLabel() : null)
                .verificado(p.isVerificado())
                .prestadorAtivo(p.isAtivo())
                .nivel(n.codigo())
                .nivelLabel(n.label())
                .nivelIcone(n.icone())
                .mediaAvaliacoes(media)
                .totalAvaliacoes(rvs.size())
                .servicosConcluidos(ags.size() + peds.size())
                .movimentacaoTotal(mov);
        }
        return b.build();
    }

    private User.Role parseRoleAdmin(String valor) {
        if (valor == null) throw new BusinessException("Papel inválido");
        String v = valor.trim().toUpperCase();
        if ("ADMIN".equals(v) || "ROLE_ADMIN".equals(v)) return User.Role.ROLE_ADMIN;
        if ("PRESTADOR".equals(v)) return User.Role.PRESTADOR;
        if ("CONSUMIDOR".equals(v) || "CLIENTE".equals(v)) return User.Role.CONSUMIDOR;
        throw new BusinessException("Papel inválido: " + valor);
    }

    private Prestador.Categoria parseCategoria(String value) {
        try {
            return Prestador.Categoria.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Categoria inválida: " + value);
        }
    }
}
