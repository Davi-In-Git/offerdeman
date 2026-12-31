package com.offerdeman.service;

import com.offerdeman.model.AdminAuditLog;
import com.offerdeman.model.User;
import com.offerdeman.repository.AdminAuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Grava permanentemente toda ação de administrador no banco ({@code admin_audit_logs}),
 * no log do servidor (SLF4J) e em arquivo append-only ({@code logs/admin-audit.log}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAuditService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AdminAuditLogRepository auditRepository;

    @Value("${app.audit.log-file:logs/admin-audit.log}")
    private String logFilePath;

    @Value("${app.audit.file-enabled:true}")
    private boolean fileEnabled;

    @Transactional
    public AdminAuditLog registrar(User admin, String acao, String entidadeAlvo, String alvoId,
                                   String detalhes, String ip, String userAgent) {
        String ipLimpo = (ip == null || ip.isBlank()) ? "desconhecido" : truncar(ip.trim(), 64);
        String uaLimpo = userAgent == null ? null : truncar(userAgent.trim(), 300);

        AdminAuditLog registro = auditRepository.save(AdminAuditLog.builder()
            .adminId(admin != null ? admin.getId() : null)
            .adminEmail(admin != null ? admin.getEmail() : "sistema")
            .adminNome(admin != null ? admin.getName() : "Sistema")
            .acao(truncar(acao, 60))
            .entidadeAlvo(truncar(entidadeAlvo, 40))
            .alvoId(alvoId != null ? truncar(alvoId, 120) : null)
            .detalhes(detalhes)
            .ipAddress(ipLimpo)
            .userAgent(uaLimpo)
            .build());

        String linha = String.format("[%s BRT] ADMIN=%s (%s) IP=%s ACAO=%s ALVO=%s:%s DETALHES=%s",
            AntiFuroRegras.agora().format(FMT),
            registro.getAdminEmail(),
            registro.getAdminNome(),
            ipLimpo,
            registro.getAcao(),
            registro.getEntidadeAlvo(),
            registro.getAlvoId() != null ? registro.getAlvoId() : "-",
            sanitizarLinha(detalhes));

        log.warn("AUDITORIA_ADMIN | {}", linha);
        gravarEmArquivo(linha);
        return registro;
    }

    @Transactional(readOnly = true)
    public List<AdminAuditLog> listarRecentes() {
        return auditRepository.findTop200ByOrderByCreatedAtDesc();
    }

    private void gravarEmArquivo(String linha) {
        if (!fileEnabled || logFilePath == null || logFilePath.isBlank()) return;
        try {
            Path path = Path.of(logFilePath).toAbsolutePath().normalize();
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            Files.writeString(path, linha + System.lineSeparator(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.warn("Não foi possível gravar trilha de auditoria em arquivo ({}): {}", logFilePath, e.getMessage());
        }
    }

    private static String truncar(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static String sanitizarLinha(String s) {
        if (s == null) return "";
        return s.replace('\r', ' ').replace('\n', ' ');
    }
}
