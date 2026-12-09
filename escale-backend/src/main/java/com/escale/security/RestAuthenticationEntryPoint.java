package com.escale.security;

import java.io.IOException;

import com.escale.common.exception.CommonErrorCode;
import com.escale.common.exception.ErrorCode;
import com.escale.common.exception.ProblemDetailFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/** Réponse 401 au format d'erreur ESCALE, avec la raison précise lorsqu'un jeton a été présenté. */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ProblemDetailFactory problems;
    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ProblemDetailFactory problems, ObjectMapper objectMapper) {
        this.problems = problems;
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        ErrorCode code = request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE) instanceof SecurityErrorCode reason
                ? reason
                : CommonErrorCode.UNAUTHORIZED;
        ProblemDetail problem = problems.create(code, messageFor(code), request.getRequestURI());
        response.setStatus(code.status().value());
        response.setHeader("WWW-Authenticate", "Bearer");
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }

    private static String messageFor(ErrorCode code) {
        if (code == SecurityErrorCode.TOKEN_EXPIRED) {
            return "Le jeton d'accès a expiré.";
        }
        if (code == SecurityErrorCode.SESSION_REVOKED) {
            return "La session n'est plus valide. Veuillez vous reconnecter.";
        }
        if (code == SecurityErrorCode.INVALID_TOKEN) {
            return "Le jeton d'accès est invalide.";
        }
        return "Authentification requise.";
    }
}
