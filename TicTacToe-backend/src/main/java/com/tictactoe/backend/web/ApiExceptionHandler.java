package com.tictactoe.backend.web;

import com.tictactoe.backend.api.model.Error;
import com.tictactoe.backend.auth.GoogleTokenVerifier;
import com.tictactoe.backend.auth.InvalidGoogleTokenException;
import com.tictactoe.backend.user.UserAccountMissingException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Translate exceptions into the {@code Error} schema from the OpenAPI contract.
 *
 * <p>Error codes are stable identifiers the frontend can branch on; messages
 * are human-readable. Stack traces never leak to clients.
 *
 * <p>This is the single place where domain exceptions are mapped to HTTP
 * status codes — use cases and repositories never throw transport-shaped
 * exceptions ({@code ResponseStatusException}).
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Error> handleValidation(MethodArgumentNotValidException ex) {
        return ResponseEntity.badRequest()
                .body(new Error("VALIDATION_FAILED", firstFieldError(ex)));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Error> handleConstraintViolation(ConstraintViolationException ex) {
        return ResponseEntity.badRequest()
                .body(new Error("VALIDATION_FAILED", ex.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Error> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(new Error("MALFORMED_REQUEST", "Request body is missing or malformed."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Error> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(new Error("METHOD_NOT_ALLOWED",
                        "HTTP method " + ex.getMethod() + " not allowed on this endpoint."));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Error> handleNoResource(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new Error("NOT_FOUND", "No such resource: " + ex.getResourcePath()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Error> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new Error("FORBIDDEN", "Not allowed."));
    }

    @ExceptionHandler(InvalidGoogleTokenException.class)
    public ResponseEntity<Error> handleInvalidGoogleToken(InvalidGoogleTokenException ex) {
        // Distinct from USER_NO_LONGER_EXISTS so the FE can branch: "redo the
        // Google OAuth dance" vs "you're logged out, log back in."
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new Error("INVALID_GOOGLE_TOKEN", "Invalid Google ID token."));
    }

    @ExceptionHandler(UserAccountMissingException.class)
    public ResponseEntity<Error> handleUserMissing(UserAccountMissingException ex) {
        // Authenticated session whose user has been deleted — same HTTP outcome
        // to the client as not being authenticated, but a distinct error code
        // so the FE can clear local state and prompt re-login. WARN so an
        // on-call engineer can correlate the 401 with whatever removed the row.
        log.warn("Authenticated session referenced missing user id={}", ex.userId());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new Error("USER_NO_LONGER_EXISTS", "User no longer exists."));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Error> handleResponseStatus(ResponseStatusException ex) {
        // Defensive fallback. Use cases and repositories should not throw this
        // (they throw domain exceptions instead) — but Spring itself raises it
        // in a few places, so we still need to map it.
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        String code = switch (status) {
            case UNAUTHORIZED -> "UNAUTHORIZED";
            case BAD_REQUEST  -> "BAD_REQUEST";
            case NOT_FOUND    -> "NOT_FOUND";
            case FORBIDDEN    -> "FORBIDDEN";
            default           -> "ERROR";
        };
        String msg = ex.getReason() != null ? ex.getReason() : status.getReasonPhrase();
        return ResponseEntity.status(status).body(new Error(code, msg));
    }

    @ExceptionHandler(GoogleTokenVerifier.TokenVerificationException.class)
    public ResponseEntity<Error> handleGoogleVerifyFailure(
            GoogleTokenVerifier.TokenVerificationException ex) {
        log.warn("Google token verification infrastructure error", ex);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new Error("UPSTREAM_UNAVAILABLE",
                        "Unable to verify Google ID token at this time."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Error> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new Error("INTERNAL_ERROR", "An unexpected error occurred."));
    }

    private static String firstFieldError(MethodArgumentNotValidException ex) {
        return ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .orElse("Request validation failed.");
    }
}
