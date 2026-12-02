package com.servicehub.servicehubapi.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Violação na máquina de estados de uma ordem de serviço.
 */
@ResponseStatus(HttpStatus.CONFLICT) // 409
public class InvalidStatusTransitionException extends RuntimeException {
    public InvalidStatusTransitionException(String message) {
        super(message);
    }
}
