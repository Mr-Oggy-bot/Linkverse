package com.linkverse.exceptions;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;

import org.slf4j.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.*;

@RestControllerAdvice
public class ErrorHandler {
    private static final Logger log = LoggerFactory.getLogger(ErrorHandler.class);

    public record Failure(Error error, Instant timestamp, String path) {}

    public record Error(String code, String message, List<String> details) {}

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Failure> api(ApiException e, HttpServletRequest r) {
        return response(e.status(), e.code(), e.getMessage(), List.of(), r);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Failure> validation(MethodArgumentNotValidException e, HttpServletRequest r) {
        return response(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED",
                "Check request fields",
                e.getBindingResult().getFieldErrors().stream()
                        .map(f -> f.getField() + ": " + f.getDefaultMessage())
                        .toList(),
                r);
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        ConstraintViolationException.class
    })
    ResponseEntity<Failure> malformed(Exception e, HttpServletRequest r) {
        return response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Malformed request", List.of(), r);
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    ResponseEntity<Failure> notFound(Exception e, HttpServletRequest r) {
        return response(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found", List.of(), r);
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    ResponseEntity<Failure> wrongMethod(Exception e, HttpServletRequest r) {
        return response(
                HttpStatus.METHOD_NOT_ALLOWED,
                "METHOD_NOT_ALLOWED",
                "HTTP method is not supported for this resource",
                List.of(),
                r);
    }

    @ExceptionHandler({
        DataIntegrityViolationException.class,
        OptimisticLockingFailureException.class
    })
    ResponseEntity<Failure> conflict(Exception e, HttpServletRequest r) {
        return response(
                HttpStatus.CONFLICT,
                "CONFLICT",
                "Resource already exists or was changed; retry with fresh data",
                List.of(),
                r);
    }

    @ExceptionHandler(
            org.springframework.web.context.request.async.AsyncRequestNotUsableException.class)
    void disconnectedStream() {
        // The SSE client disconnected. Its committed response cannot accept a JSON error body.
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Failure> unexpected(Exception e, HttpServletRequest r) {
        log.error("Request failed: {}", r.getRequestURI(), e);
        return response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR",
                "Request could not be completed",
                List.of(),
                r);
    }

    private ResponseEntity<Failure> response(
            HttpStatus status,
            String code,
            String message,
            List<String> details,
            HttpServletRequest r) {
        var builder = ResponseEntity.status(status);
        if (status == HttpStatus.TOO_MANY_REQUESTS)
            builder.header("Retry-After", String.valueOf(60 - Instant.now().getEpochSecond() % 60));
        return builder.body(
                new Failure(new Error(code, message, details), Instant.now(), r.getRequestURI()));
    }
}
