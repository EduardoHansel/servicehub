package com.servicehub.servicehubapi.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Violação de regra de negócio (requisição bem formada, mas que viola regra do domínio).
 */
@ResponseStatus(HttpStatus.CONFLICT) // 409
public class BusinessRuleException extends RuntimeException {
    public BusinessRuleException(String message) {
        super(message);
    }
}
