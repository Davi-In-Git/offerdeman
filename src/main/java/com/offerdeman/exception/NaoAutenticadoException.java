package com.offerdeman.exception;

/** Rota que precisa de login foi chamada sem um token válido: vira HTTP 401 (o site manda para o login). */
public class NaoAutenticadoException extends RuntimeException {

    public NaoAutenticadoException() {
        super("Faça login para continuar");
    }
}
