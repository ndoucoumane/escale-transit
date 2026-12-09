package com.escale.common.exception;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * Fabrique unique des réponses d'erreur RFC 9457, partagée par le gestionnaire global
 * d'exceptions et par les composants de sécurité (401 / 403 émis hors des contrôleurs).
 */
@Component
public class ProblemDetailFactory {

    public static final String ERROR_CODE = "errorCode";
    public static final String TIMESTAMP = "timestamp";
    public static final String PATH = "path";
    public static final String ERRORS = "errors";

    private final Clock clock;

    public ProblemDetailFactory(Clock clock) {
        this.clock = clock;
    }

    public ProblemDetail create(ErrorCode errorCode, @Nullable String detail, @Nullable String path) {
        return create(errorCode.status(), errorCode.code(), detail, path);
    }

    public ProblemDetail create(HttpStatusCode status, String errorCode, @Nullable String detail,
                                @Nullable String path) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        enrich(problem, errorCode, path);
        return problem;
    }

    /** Complète un ProblemDetail existant ; un errorCode déjà présent est conservé. */
    public void enrich(ProblemDetail problem, String defaultErrorCode, @Nullable String path) {
        if (problem.getTitle() == null) {
            HttpStatus resolved = HttpStatus.resolve(problem.getStatus());
            problem.setTitle(resolved != null ? resolved.getReasonPhrase() : "Error");
        }
        if (path != null) {
            problem.setInstance(URI.create(path));
        }
        Object existingCode = problem.getProperties() != null ? problem.getProperties().get(ERROR_CODE) : null;
        problem.setProperty(ERROR_CODE, existingCode != null ? existingCode : defaultErrorCode);
        problem.setProperty(TIMESTAMP, Instant.now(clock));
        problem.setProperty(PATH, path);
    }
}
