package com.offerdeman.controller;

import com.offerdeman.exception.BusinessException;
import com.offerdeman.model.User;
import com.offerdeman.security.LimitadorDeTentativas;
import com.offerdeman.service.FileUploadService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/upload")
@RequiredArgsConstructor
public class FileUploadController {

    // Fotos de perfil: 20 envios por hora por pessoa é bem mais do que alguém trocando a foto precisa
    static final int MAXIMO_UPLOADS_POR_HORA = 20;

    private final FileUploadService fileUploadService;
    private final LimitadorDeTentativas limitador;

    @PostMapping
    public ResponseEntity<Map<String, String>> upload(@RequestParam("file") MultipartFile file,
                                                      @AuthenticationPrincipal User authenticatedUser) {
        limitador.consumir("upload", authenticatedUser.getId().toString(), MAXIMO_UPLOADS_POR_HORA, Duration.ofHours(1));
        if (file.isEmpty()) {
            throw new BusinessException("Nenhum arquivo enviado");
        }
        String url = fileUploadService.saveFile(file);
        return ResponseEntity.ok(Map.of("url", url));
    }
}
