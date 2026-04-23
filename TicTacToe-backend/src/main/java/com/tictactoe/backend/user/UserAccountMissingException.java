package com.tictactoe.backend.user;

/**
 * Thrown by use cases when a request references a {@code userId} that no longer
 * exists in the database. Mapped to HTTP 401 by {@code ApiExceptionHandler} —
 * an authenticated session whose user has been deleted is, from the client's
 * point of view, the same as not being authenticated.
 *
 * <p>Lives in the domain package (not {@code web}) so use cases never depend on
 * Spring's {@code ResponseStatusException}. HTTP status mapping is the
 * exception handler's job, not the use case's.
 */
public class UserAccountMissingException extends RuntimeException {

    private final String userId;

    public UserAccountMissingException(String userId) {
        super("User account no longer exists: " + userId);
        this.userId = userId;
    }

    public String userId() {
        return userId;
    }
}
