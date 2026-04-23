package com.tictactoe.backend.web;

import com.tictactoe.backend.api.model.ErrorDTO;
import com.tictactoe.backend.auth.InvalidOAuthCredentialException;
import com.tictactoe.backend.auth.OAuthVerifierUnavailableException;
import com.tictactoe.backend.auth.UnknownOAuthProviderException;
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
    public ResponseEntity<ErrorDTO> handleValidation(MethodArgumentNotValidException ex) {
        return ResponseEntity.badRequest()
                .body(new ErrorDTO("VALIDATION_FAILED", firstFieldError(ex)));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorDTO> handleConstraintViolation(ConstraintViolationException ex) {
        return ResponseEntity.badRequest()
                .body(new ErrorDTO("VALIDATION_FAILED", ex.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorDTO> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(new ErrorDTO("MALFORMED_REQUEST", "Request body is missing or malformed."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorDTO> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(new ErrorDTO("METHOD_NOT_ALLOWED",
                        "HTTP method " + ex.getMethod() + " not allowed on this endpoint."));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorDTO> handleNoResource(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorDTO("NOT_FOUND", "No such resource: " + ex.getResourcePath()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorDTO> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ErrorDTO("FORBIDDEN", "Not allowed."));
    }

    @ExceptionHandler(UnknownOAuthProviderException.class)
    public ResponseEntity<ErrorDTO> handleUnknownProvider(UnknownOAuthProviderException ex) {
        // Contract: unknown providers are 400. Code is stable so the FE can
        // distinguish "fix the provider path" from a generic validation error.
        return ResponseEntity.badRequest()
                .body(new ErrorDTO("UNKNOWN_PROVIDER",
                        "Unknown OAuth provider: " + ex.provider()));
    }

    @ExceptionHandler(InvalidOAuthCredentialException.class)
    public ResponseEntity<ErrorDTO> handleInvalidCredential(InvalidOAuthCredentialException ex) {
        // Distinct from USER_NO_LONGER_EXISTS so the FE can branch: "redo the
        // OAuth dance with the provider" vs "you're logged out, log back in."
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ErrorDTO("INVALID_OAUTH_CREDENTIAL",
                        "Invalid OAuth credential for provider " + ex.provider() + "."));
    }

    @ExceptionHandler(UserAccountMissingException.class)
    public ResponseEntity<ErrorDTO> handleUserMissing(UserAccountMissingException ex) {
        // Authenticated session whose user has been deleted — same HTTP outcome
        // to the client as not being authenticated, but a distinct error code
        // so the FE can clear local state and prompt re-login. WARN so an
        // on-call engineer can correlate the 401 with whatever removed the row.
        log.warn("Authenticated session referenced missing user id={}", ex.userId());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ErrorDTO("USER_NO_LONGER_EXISTS", "User no longer exists."));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorDTO> handleResponseStatus(ResponseStatusException ex) {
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
        return ResponseEntity.status(status).body(new ErrorDTO(code, msg));
    }

    @ExceptionHandler(OAuthVerifierUnavailableException.class)
    public ResponseEntity<ErrorDTO> handleVerifierUnavailable(OAuthVerifierUnavailableException ex) {
        log.warn("OAuth verifier infrastructure error for provider={}", ex.provider(), ex);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ErrorDTO("UPSTREAM_UNAVAILABLE",
                        "Unable to verify OAuth credential for provider " + ex.provider()
                                + " at this time."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorDTO> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorDTO("INTERNAL_ERROR", "An unexpected error occurred."));
    }

    private static String firstFieldError(MethodArgumentNotValidException ex) {
        return ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .orElse("Request validation failed.");
    }
}
