package com.cartpool;

import jakarta.validation.ConstraintViolationException;
import java.util.NoSuchElementException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
class ApiErrors {
    record Failure(String error) {}

    @ExceptionHandler({NoSuchElementException.class, SecurityException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Failure unavailable() { return new Failure("Resource unavailable"); }

    @ExceptionHandler({IllegalArgumentException.class, ConstraintViolationException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Failure invalid() { return new Failure("Invalid request"); }

    @ExceptionHandler({IllegalStateException.class, DuplicateKeyException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    Failure conflict() { return new Failure("Request conflicts with existing state"); }
}
