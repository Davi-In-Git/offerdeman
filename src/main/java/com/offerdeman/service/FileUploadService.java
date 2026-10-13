package com.offerdeman.service;

import com.offerdeman.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class FileUploadService {

    @Value("${upload.dir:uploads}")
    private String uploadDir;

    private Path uploadPath;

    @PostConstruct
    public void init() {
        uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(uploadPath);
        } catch (IOException e) {
            throw new RuntimeException("Could not create upload directory: " + uploadPath, e);
        }
    }

    public String saveFile(MultipartFile file) {
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new RuntimeException("Failed to read uploaded file", e);
        }

        String extension = detectImageExtension(content);
        if (extension == null) {
            throw new BusinessException("Apenas imagens JPEG, PNG ou WEBP são permitidas");
        }

        String fileName = UUID.randomUUID() + extension;
        Path targetPath = uploadPath.resolve(fileName);
        try {
            Files.write(targetPath, content);
        } catch (IOException e) {
            throw new RuntimeException("Failed to save file: " + fileName, e);
        }
        return "/uploads/" + fileName;
    }

    /**
     * Determines the real image type from its content (magic bytes), ignoring
     * whatever filename/extension/content-type the client claims, since those
     * are trivially spoofable and were previously used as-is to name the
     * stored file.
     */
    private String detectImageExtension(byte[] content) {
        if (matchesSignature(content, 0, 0xFF, 0xD8, 0xFF)) {
            return ".jpg";
        }
        if (matchesSignature(content, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return ".png";
        }
        if (matchesSignature(content, 0, 0x52, 0x49, 0x46, 0x46) && matchesSignature(content, 8, 0x57, 0x45, 0x42, 0x50)) {
            return ".webp";
        }
        return null;
    }

    private boolean matchesSignature(byte[] content, int offset, int... signature) {
        if (content.length < offset + signature.length) return false;
        for (int i = 0; i < signature.length; i++) {
            if ((content[offset + i] & 0xFF) != signature[i]) return false;
        }
        return true;
    }
}
