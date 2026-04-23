package com.tictactoe.backend.session;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

/**
 * Principal value stored on the Spring {@code SecurityContext} after a request
 * has been authenticated by {@link SessionAuthenticationFilter}. Just the
 * user id — the rest is loaded from the database when needed.
 */
public record AuthenticatedUser(String userId) {

    /**
     * Fetch the current authenticated principal or 401 if none is set.
     *
     * <p>Controllers can't use {@code @AuthenticationPrincipal} easily because
     * their method signatures are fixed by the OpenAPI-generated {@code *Api}
     * interfaces. Centralising the lookup here avoids copy-pasted helpers.
     */
    public static AuthenticatedUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser u)) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "No authenticated principal");
        }
        return u;
    }
}
