package com.tictactoe.backend.session;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Optional;

/**
 * Reads the session cookie on every request, verifies the JWT and, on success,
 * populates the {@code SecurityContext} with an {@link AuthenticatedUser}
 * principal.
 *
 * <p>Failure is silent: unauthenticated requests simply proceed without an
 * authentication — Spring Security's authorization rules downstream decide
 * whether 401 is appropriate.
 *
 * <p><strong>Note for {@code @WebMvcTest} slice tests</strong>: this class is a
 * {@code @Component} and will be picked up by the slice. If your controller
 * doesn't otherwise need {@link SessionService}, add a
 * {@code @MockitoBean SessionService} to satisfy the filter's transitive
 * constructor dependency — otherwise the slice context fails to load.
 */
@Component
public class SessionAuthenticationFilter extends OncePerRequestFilter {

    private final SessionService sessionService;

    public SessionAuthenticationFilter(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            findSessionCookie(request, sessionService.cookieName())
                    .flatMap(sessionService::parse)
                    .ifPresent(userId -> {
                        AuthenticatedUser principal = new AuthenticatedUser(userId);
                        SessionAuthenticationToken token = new SessionAuthenticationToken(principal);
                        token.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(token);
                    });
        }

        filterChain.doFilter(request, response);
    }

    private static Optional<String> findSessionCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return Optional.empty();
        for (Cookie c : cookies) {
            if (name.equals(c.getName())) {
                return Optional.ofNullable(c.getValue())
                        .filter(v -> !v.isBlank());
            }
        }
        return Optional.empty();
    }

    /**
     * Internal marker token — authenticated, no roles, principal is the
     * {@link AuthenticatedUser} record.
     */
    private static final class SessionAuthenticationToken extends AbstractAuthenticationToken {
        private final AuthenticatedUser principal;

        SessionAuthenticationToken(AuthenticatedUser principal) {
            super(Collections.emptyList());
            this.principal = principal;
            setAuthenticated(true);
        }

        @Override
        public Object getCredentials() {
            return "N/A";
        }

        @Override
        public Object getPrincipal() {
            return principal;
        }

        @Override
        public String getName() {
            return principal.userId();
        }
    }
}
