package com.resolveai.common;

import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class Api {
  public record Error(String message) {}

  public static ResponseStatusException bad(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  public static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found.");
  }

  public static ResponseStatusException forbidden() {
    return new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied.");
  }

  public static void check(long actual, long expected) {
    if (actual != expected)
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "This record changed. Refresh and try again.");
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Error> status(ResponseStatusException ex) {
    return ResponseEntity.status(ex.getStatusCode()).body(new Error(ex.getReason()));
  }

  @ExceptionHandler({
    OptimisticLockingFailureException.class,
    OptimisticLockException.class,
    DataIntegrityViolationException.class
  })
  ResponseEntity<Error> conflict() {
    return ResponseEntity.status(409)
        .body(new Error("Duplicate or changed record. Refresh and check your input."));
  }

  @ExceptionHandler({
    MethodArgumentNotValidException.class,
    ConstraintViolationException.class,
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class,
    ServletRequestBindingException.class
  })
  ResponseEntity<Error> invalid() {
    return ResponseEntity.badRequest()
        .body(new Error("Check all required fields, lengths and values."));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<Error> notFound() {
    return status(missing());
  }
}

@RestController
class Readiness {
  private final JdbcTemplate db;

  Readiness(JdbcTemplate db) {
    this.db = db;
  }

  record Health(String status) {}

  @GetMapping("/ready")
  ResponseEntity<Health> ready() {
    try {
      db.queryForObject("select count(*) from policies", Long.class);
      return ResponseEntity.ok(new Health("UP"));
    } catch (DataAccessException ex) {
      return ResponseEntity.status(503).body(new Health("DOWN"));
    }
  }
}
