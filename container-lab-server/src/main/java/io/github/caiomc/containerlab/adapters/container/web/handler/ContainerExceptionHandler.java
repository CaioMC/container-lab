package io.github.caiomc.containerlab.adapters.container.web.handler;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.caiomc.containerlab.core.container.domain.exception.ContainerFileNotFoundException;

/** Exceções dos containers → respostas HTTP. */
@RestControllerAdvice
public class ContainerExceptionHandler {

    @ExceptionHandler(ContainerFileNotFoundException.class)
    ProblemDetail notFound(ContainerFileNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }
}
