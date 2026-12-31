package com.offerdeman.exception;

import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Conta temporariamente suspensa pela administração: devolve HTTP 403 com {@code codigo = "CONTA_SUSPENSA"},
 * motivo, data/hora de liberação, tempo restante e contato do suporte.
 */
@Getter
public class ContaSuspensaException extends RuntimeException {

    public static final String CODIGO = "CONTA_SUSPENSA";
    public static final String SUPORTE_EMAIL = "suporte@offerdeman.com.br";

    private final LocalDateTime suspensoAte;
    private final String suspensoAteFormatado;
    private final String tempoRestante;
    private final String motivo;

    public ContaSuspensaException(String message, LocalDateTime suspensoAte, String suspensoAteFormatado,
                                  String tempoRestante, String motivo) {
        super(message);
        this.suspensoAte = suspensoAte;
        this.suspensoAteFormatado = suspensoAteFormatado;
        this.tempoRestante = tempoRestante;
        this.motivo = motivo;
    }
}
