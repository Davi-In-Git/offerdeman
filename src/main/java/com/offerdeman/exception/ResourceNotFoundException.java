package com.offerdeman.exception;

public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public ResourceNotFoundException(String resourceName, String field, Object value) {
        super(String.format("%s não encontrado(a) com %s: '%s'", resourceName, field, value));
    }
}
