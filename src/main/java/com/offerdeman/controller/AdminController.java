package com.offerdeman.controller;

import com.offerdeman.dto.AdminCreateUserRequestDTO;
import com.offerdeman.dto.AdminDTOs;
import com.offerdeman.dto.AdminUpdateUserRequestDTO;
import com.offerdeman.dto.MessageResponseDTO;
import com.offerdeman.dto.ResolverDenunciaRequestDTO;
import com.offerdeman.dto.SuporteDTOs;
import com.offerdeman.dto.SuspenderUsuarioRequestDTO;
import com.offerdeman.dto.VerificarRequestDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.AdminService;
import com.offerdeman.service.SuporteService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final SuporteService suporteService;

    @GetMapping("/resumo")
    public ResponseEntity<AdminDTOs.ResumoDTO> resumo(@AuthenticationPrincipal User admin, HttpServletRequest request) {
        return ResponseEntity.ok(adminService.obterResumo(admin, request.getRemoteAddr()));
    }

    @PostMapping("/ciencia-monitoramento")
    public ResponseEntity<Map<String, String>> ciencia(@AuthenticationPrincipal User admin, HttpServletRequest request) {
        adminService.registrarCienciaMonitoramento(admin, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.ok(Map.of("status", "registrado", "ip", request.getRemoteAddr()));
    }

    @GetMapping("/usuarios")
    public ResponseEntity<List<AdminDTOs.UserItemDTO>> listarUsuarios(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String q,
            @AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(adminService.listarUsuarios(admin, role, q));
    }

    @PostMapping("/usuarios")
    public ResponseEntity<AdminDTOs.UserItemDTO> criarUsuario(
            @RequestBody @Valid AdminCreateUserRequestDTO dto,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(adminService.criarUsuario(dto, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @PutMapping("/usuarios/{id}")
    public ResponseEntity<AdminDTOs.UserItemDTO> atualizarUsuario(
            @PathVariable UUID id,
            @RequestBody @Valid AdminUpdateUserRequestDTO dto,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        return ResponseEntity.ok(
            adminService.atualizarUsuario(id, dto, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @DeleteMapping("/usuarios/{id}")
    public ResponseEntity<Void> excluirUsuario(
            @PathVariable UUID id,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        adminService.excluirUsuario(id, admin, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/usuarios/{id}/suspender")
    public ResponseEntity<AdminDTOs.UserItemDTO> suspenderUsuario(
            @PathVariable UUID id,
            @RequestBody @Valid SuspenderUsuarioRequestDTO dto,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        return ResponseEntity.ok(adminService.suspenderUsuario(
            id, dto, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @DeleteMapping("/usuarios/{id}/suspender")
    public ResponseEntity<AdminDTOs.UserItemDTO> removerSuspensao(
            @PathVariable UUID id,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        return ResponseEntity.ok(adminService.removerSuspensao(
            id, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @GetMapping("/denuncias")
    public ResponseEntity<List<AdminDTOs.DenunciaItemDTO>> listarDenuncias(
            @RequestParam(required = false) String status,
            @AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(adminService.listarDenuncias(admin, status));
    }

    @PatchMapping("/denuncias/{id}")
    public ResponseEntity<AdminDTOs.DenunciaItemDTO> tratarDenuncia(
            @PathVariable UUID id,
            @RequestBody @Valid ResolverDenunciaRequestDTO dto,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        return ResponseEntity.ok(adminService.tratarDenuncia(
            id, dto, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @GetMapping("/suporte/chamados")
    public ResponseEntity<List<SuporteDTOs.ChamadoItemDTO>> listarChamadosSuporte(
            @RequestParam(required = false) String status,
            @AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(suporteService.listarTodosAdmin(admin, status));
    }

    @GetMapping("/suporte/chamados/{id}/mensagens")
    public ResponseEntity<List<SuporteDTOs.MensagemItemDTO>> listarMensagensSuporte(
            @PathVariable UUID id,
            @AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(suporteService.listarMensagensAdmin(id, admin));
    }

    @PostMapping("/suporte/chamados/{id}/mensagens")
    public ResponseEntity<SuporteDTOs.MensagemItemDTO> responderChamadoSuporte(
            @PathVariable UUID id,
            @RequestBody @Valid SuporteDTOs.EnviarMensagemRequest dto,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(suporteService.responderChamadoAdmin(
                id, dto, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @PatchMapping("/suporte/chamados/{id}")
    public ResponseEntity<SuporteDTOs.ChamadoItemDTO> atualizarChamadoSuporte(
            @PathVariable UUID id,
            @RequestBody @Valid SuporteDTOs.AtualizarStatusRequest dto,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        return ResponseEntity.ok(suporteService.atualizarStatusAdmin(
            id, dto, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @PostMapping("/usuarios/{id}/mensagem-suporte")
    public ResponseEntity<SuporteDTOs.ChamadoItemDTO> iniciarChatSuporteComUsuario(
            @PathVariable UUID id,
            @RequestBody @Valid SuporteDTOs.IniciarChatUsuarioRequest dto,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(suporteService.iniciarChatComUsuario(
                id, dto, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @PatchMapping("/prestadores/{id}/verificar")
    public ResponseEntity<AdminDTOs.UserItemDTO> verificarPrestador(
            @PathVariable UUID id,
            @RequestBody @Valid VerificarRequestDTO dto,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        return ResponseEntity.ok(adminService.verificarPrestador(
            id, Boolean.TRUE.equals(dto.getVerificado()), admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @PatchMapping("/prestadores/{id}/ativo")
    public ResponseEntity<AdminDTOs.UserItemDTO> alterarAtivoPrestador(
            @PathVariable UUID id,
            @RequestBody Map<String, Boolean> body,
            @AuthenticationPrincipal User admin,
            HttpServletRequest request) {
        boolean ativo = Boolean.TRUE.equals(body != null ? body.get("ativo") : null);
        return ResponseEntity.ok(adminService.alterarAtivoPrestador(
            id, ativo, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @GetMapping("/conversas")
    public ResponseEntity<List<AdminDTOs.ConversaItemDTO>> listarConversas(
            @AuthenticationPrincipal User admin, HttpServletRequest request) {
        return ResponseEntity.ok(adminService.listarConversas(admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @GetMapping("/conversas/{id}/mensagens")
    public ResponseEntity<List<MessageResponseDTO>> lerMensagens(
            @PathVariable UUID id, @AuthenticationPrincipal User admin, HttpServletRequest request) {
        return ResponseEntity.ok(adminService.lerMensagensConversa(id, admin, request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    @DeleteMapping("/conversas/{id}")
    public ResponseEntity<Void> excluirConversa(
            @PathVariable UUID id, @AuthenticationPrincipal User admin, HttpServletRequest request) {
        adminService.excluirConversa(id, admin, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/operacoes")
    public ResponseEntity<AdminDTOs.OperacoesDTO> operacoes(@AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(adminService.listarOperacoes(admin));
    }

    @DeleteMapping("/agendamentos/{id}")
    public ResponseEntity<Void> excluirAgendamento(
            @PathVariable UUID id, @AuthenticationPrincipal User admin, HttpServletRequest request) {
        adminService.excluirAgendamento(id, admin, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/pedidos/{id}")
    public ResponseEntity<Void> excluirPedido(
            @PathVariable UUID id, @AuthenticationPrincipal User admin, HttpServletRequest request) {
        adminService.excluirPedido(id, admin, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/avaliacoes/{id}")
    public ResponseEntity<Void> excluirAvaliacao(
            @PathVariable UUID id, @AuthenticationPrincipal User admin, HttpServletRequest request) {
        adminService.excluirAvaliacao(id, admin, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/logs")
    public ResponseEntity<List<AdminDTOs.AuditLogDTO>> logs(@AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(adminService.listarLogs(admin));
    }
}
