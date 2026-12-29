package com.papermarkets.common;

import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every failure into an RFC 9457 problem document. Internal details never leave the server.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(RateLimitedException.class)
  ResponseEntity<ProblemDetail> handleRateLimit(RateLimitedException ex) {
    return ResponseEntity.status(ex.status())
        .header(HttpHeaders.RETRY_AFTER, Long.toString(ex.retryAfterSeconds()))
        .body(Problems.of(ex.status(), ex.code(), ex.getMessage()));
  }

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ProblemDetail> handleApi(ApiException ex) {
    return respond(Problems.of(ex.status(), ex.code(), ex.getMessage()));
  }

  @ExceptionHandler(ConstraintViolationException.class)
  ResponseEntity<ProblemDetail> handleConstraint(ConstraintViolationException ex) {
    return respond(
        Problems.of(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "The request is not valid."));
  }

  @ExceptionHandler(ConcurrencyFailureException.class)
  ResponseEntity<ProblemDetail> handleConcurrency(ConcurrencyFailureException ex) {
    log.warn("Concurrent update gave up after retries: {}", ex.getClass().getSimpleName());
    return respond(
        Problems.of(
            HttpStatus.CONFLICT,
            "CONCURRENT_UPDATE",
            "Another update happened at the same time. Please try again."));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) throws Exception {
    if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
      throw ex; // Spring Security renders these.
    }
    log.error("Unexpected error", ex);
    return respond(
        Problems.of(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "INTERNAL_ERROR",
            "Something went wrong on our side."));
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return invalidFields(ex.getBindingResult().getFieldErrors());
  }

  /** Spring reports a bad body this way when the method also has constrained parameters. */
  @Override
  protected ResponseEntity<Object> handleHandlerMethodValidationException(
      HandlerMethodValidationException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<FieldError> fields =
        ex.getBeanResults().stream().flatMap(r -> r.getFieldErrors().stream()).toList();
    return fields.isEmpty()
        ? handleExceptionInternal(ex, null, headers, status, request)
        : invalidFields(fields);
  }

  private static ResponseEntity<Object> invalidFields(List<FieldError> fields) {
    Map<String, String> errors = new TreeMap<>();
    fields.forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
    ProblemDetail problem =
        Problems.of(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Some fields are not valid.");
    problem.setProperty("errors", errors);
    return ResponseEntity.badRequest().body(problem);
  }

  /** Gives every framework error (bad parameter, wrong method, unreadable body) a code as well. */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    HttpStatus known = HttpStatus.valueOf(status.value());
    ProblemDetail problem =
        known.is5xxServerError()
            ? Problems.of(known, known.name(), "Something went wrong on our side.")
            : Problems.of(known, known.name(), "The request is not valid.");
    return ResponseEntity.status(status).headers(headers).body(problem);
  }

  private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
    return ResponseEntity.status(problem.getStatus()).body(problem);
  }
}
