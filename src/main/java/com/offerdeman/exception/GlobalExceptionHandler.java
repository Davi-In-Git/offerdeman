package com.offerdeman.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.validation.ConstraintViolationException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        Map<String, Object> body = new HashMap<>();
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String field = error instanceof FieldError ? ((FieldError) error).getField() : error.getObjectName();
            String message = error.getDefaultMessage();
            errors.put(field, message);
        });
        body.put("timestamp", LocalDateTime.now());
        body.put("status", HttpStatus.BAD_REQUEST.value());
        body.put("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Map<String, Object>> handleBusinessException(BusinessException ex) {
        return resposta(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    /** Mensagem/texto bloqueado pelo filtro anti-palavrão e anti-ofensas. */
    @ExceptionHandler(ConteudoOfensivoException.class)
    public ResponseEntity<Map<String, Object>> handleConteudoOfensivo(ConteudoOfensivoException ex) {
        Map<String, Object> body = corpo(HttpStatus.BAD_REQUEST, ex.getMessage());
        body.put("codigo", ConteudoOfensivoException.CODIGO);
        return ResponseEntity.badRequest().body(body);
    }

    /** Conta temporariamente suspensa pela moderação: 403 + motivo + previsão de liberação + suporte. */
    @ExceptionHandler(ContaSuspensaException.class)
    public ResponseEntity<Map<String, Object>> handleContaSuspensa(ContaSuspensaException ex) {
        Map<String, Object> body = corpo(HttpStatus.FORBIDDEN, ex.getMessage());
        body.put("codigo", ContaSuspensaException.CODIGO);
        body.put("motivo", ex.getMotivo());
        body.put("suspensoAte", ex.getSuspensoAte());
        body.put("suspensoAteFormatado", ex.getSuspensoAteFormatado());
        body.put("tempoRestante", ex.getTempoRestante());
        body.put("suporteEmail", ContaSuspensaException.SUPORTE_EMAIL);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    /** Falta dado obrigatório no cadastro: 409 + codigo, para a tela mostrar o atalho de concluir. */
    @ExceptionHandler(CadastroIncompletoException.class)
    public ResponseEntity<Map<String, Object>> handleCadastroIncompleto(CadastroIncompletoException ex) {
        Map<String, Object> body = corpo(HttpStatus.CONFLICT, ex.getMessage());
        body.put("codigo", CadastroIncompletoException.CODIGO);
        body.put("pendencias", ex.getPendencias());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleResourceNotFound(ResourceNotFoundException ex) {
        return resposta(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /** Firewall de tentativas (LimitadorDeTentativas): 429 + Retry-After, com a mensagem para a tela. */
    @ExceptionHandler(MuitasTentativasException.class)
    public ResponseEntity<Map<String, Object>> handleMuitasTentativas(MuitasTentativasException ex) {
        Map<String, Object> body = corpo(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getSegundosParaTentarDeNovo()))
            .body(body);
    }

    @ExceptionHandler(NaoAutenticadoException.class)
    public ResponseEntity<Map<String, Object>> handleNaoAutenticado(NaoAutenticadoException ex) {
        return resposta(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    // Pedidos malformados são erro de quem chamou (400), não do servidor (antes viravam 500 e enchiam o log)
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class, MissingServletRequestPartException.class,
        ConstraintViolationException.class})
    public ResponseEntity<Map<String, Object>> handleRequisicaoInvalida(Exception ex) {
        return resposta(HttpStatus.BAD_REQUEST, "Dados inválidos na requisição");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleUploadGrande(MaxUploadSizeExceededException ex) {
        return resposta(HttpStatus.PAYLOAD_TOO_LARGE, "Arquivo grande demais (máximo 5 MB)");
    }

    // Endereço que não existe. No Spring 6 isso vira NoResourceFoundException, que caía no tratamento
    // genérico abaixo (erro 500 com a pilha toda no log a cada robô procurando páginas).
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNaoEncontrado(NoResourceFoundException ex) {
        return resposta(HttpStatus.NOT_FOUND, "Endereço não encontrado");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMetodo(HttpRequestMethodNotSupportedException ex) {
        return resposta(HttpStatus.METHOD_NOT_ALLOWED, "Método não permitido");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGenericException(Exception ex) {
        log.error("Erro não tratado", ex);
        return resposta(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno do servidor");
    }

    private static ResponseEntity<Map<String, Object>> resposta(HttpStatus status, String mensagem) {
        return ResponseEntity.status(status).body(corpo(status, mensagem));
    }

    private static Map<String, Object> corpo(HttpStatus status, String mensagem) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now());
        body.put("status", status.value());
        body.put("message", mensagem);
        return body;
    }
}
