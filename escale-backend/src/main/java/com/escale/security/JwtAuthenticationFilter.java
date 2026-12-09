package com.escale.security;

import java.io.IOException;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authentifie la requête à partir de l'en-tête {@code Authorization: Bearer <jwt>}.
 *
 * <p>Un jeton invalide n'interrompt pas la chaîne : la requête reste anonyme et la raison est mémorisée
 * pour que {@link RestAuthenticationEntryPoint} renvoie un 401 explicite si la ressource est protégée.
 * Ce filtre n'est pas un bean Spring afin de ne pas être enregistré une seconde fois hors de la chaîne
 * de sécurité.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    static final String AUTH_ERROR_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".error";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtTokenProvider tokenProvider;
    private final AuthenticatedPrincipalLoader principalLoader;

    public JwtAuthenticationFilter(JwtTokenProvider tokenProvider, AuthenticatedPrincipalLoader principalLoader) {
        this.tokenProvider = tokenProvider;
        this.principalLoader = principalLoader;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            authenticate(header.substring(BEARER_PREFIX.length()).trim(), request);
        }
        chain.doFilter(request, response);
    }

    private void authenticate(String token, HttpServletRequest request) {
        try {
            JwtTokenProvider.AccessTokenClaims claims = tokenProvider.parse(token);
            Optional<AuthenticatedUser> principal = principalLoader.load(claims.userId(), claims.sessionId());
            if (principal.isEmpty()) {
                request.setAttribute(AUTH_ERROR_ATTRIBUTE, SecurityErrorCode.SESSION_REVOKED);
                return;
            }
            var authentication = UsernamePasswordAuthenticationToken.authenticated(
                    principal.get(), null, principal.get().authorities());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
        } catch (JwtTokenProvider.InvalidAccessTokenException ex) {
            log.debug("Jeton d'accès refusé : {}", ex.reason());
            request.setAttribute(AUTH_ERROR_ATTRIBUTE, ex.reason());
        }
    }
}
