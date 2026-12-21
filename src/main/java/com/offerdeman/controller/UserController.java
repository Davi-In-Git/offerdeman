package com.offerdeman.controller;

import com.offerdeman.dto.UserRequestDTO;
import com.offerdeman.dto.UserResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.model.User;
import com.offerdeman.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/{id}")
    public ResponseEntity<UserResponseDTO> findById(@PathVariable UUID id,
                                                     @AuthenticationPrincipal User authenticatedUser) {
        if (!authenticatedUser.getId().equals(id)) {
            throw new BusinessException("Você só pode acessar seus próprios dados");
        }
        return ResponseEntity.ok(userService.findById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserResponseDTO> update(@PathVariable UUID id,
                                                   @RequestBody @Valid UserRequestDTO dto,
                                                   @AuthenticationPrincipal User authenticatedUser) {
        if (!authenticatedUser.getId().equals(id)) {
            throw new BusinessException("Você só pode editar seus próprios dados");
        }
        return ResponseEntity.ok(userService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id,
                                        @AuthenticationPrincipal User authenticatedUser) {
        if (!authenticatedUser.getId().equals(id)) {
            throw new BusinessException("Você só pode deletar seus próprios dados");
        }
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
