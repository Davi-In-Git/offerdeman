package com.offerdeman.exception;

import lombok.Getter;

/** Limite de tentativas estourado (LimitadorDeTentativas): vira HTTP 429 com o cabeçalho Retry-After. */
@Getter
public class MuitasTentativasException extends RuntimeException {

    private final long segundosParaTentarDeNovo;

    public MuitasTentativasException(String message, long segundosParaTentarDeNovo) {
        super(message);
        this.segundosParaTentarDeNovo = segundosParaTentarDeNovo;
    }
}
