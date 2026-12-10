package com.escale.common.exception;

import static com.escale.common.exception.ProblemDetailFactory.ERRORS;

import java.util.Comparator;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduction centralisée des exceptions en réponses RFC 9457 ({@code application/problem+json}).
 *
 * <p>Chaque réponse d'erreur contient {@code status}, {@code title}, {@code detail} (message destiné à
 * l'utilisateur), {@code instance}, ainsi que les propriétés {@code errorCode}, {@code timestamp},
 * {@code path} et, pour les erreurs de validation, {@code errors}. Aucune trace d'exécution ni détail
 * de base de données n'est renvoyé au client : ces informations sont uniquement journalisées.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ProblemDetailFactory problems;

    public GlobalExceptionHandler(ProblemDetailFactory problems) {
        this.problems = problems;
    }

    // ---------------------------------------------------------------- exceptions applicatives

    @ExceptionHandler(EscaleException.class)
    public ResponseEntity<ProblemDetail> handleEscaleException(EscaleException ex, HttpServletRequest request) {
        ErrorCode errorCode = ex.getErrorCode();
        if (errorCode.status().is5xxServerError()) {
            log.error("Erreur applicative {} sur {}", errorCode.code(), request.getRequestURI(), ex);
        } else {
            log.debug("Erreur applicative {} sur {} : {}", errorCode.code(), request.getRequestURI(), ex.getMessage());
        }
        ProblemDetail problem = problems.create(errorCode, ex.getMessage(), request.getRequestURI());
        if (ex instanceof ValidationException validation && !validation.getViolations().isEmpty()) {
            problem.setProperty(ERRORS, validation.getViolations());
        }
        return ResponseEntity.status(errorCode.status()).body(problem);
    }

    // ---------------------------------------------------------------- sécurité (contrôle d'accès par méthode)

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.info("Accès refusé à {} {}", request.getMethod(), request.getRequestURI());
        return respond(CommonErrorCode.FORBIDDEN, "Vous n'avez pas les droits nécessaires pour cette opération.",
                request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return respond(CommonErrorCode.UNAUTHORIZED, "Authentification requise.", request);
    }

    // ---------------------------------------------------------------- persistance

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> handleOptimisticLock(OptimisticLockingFailureException ex,
                                                              HttpServletRequest request) {
        log.info("Conflit de modification concurrente sur {} : {}", request.getRequestURI(), ex.getMessage());
        return respond(CommonErrorCode.CONCURRENT_MODIFICATION,
                "La ressource a été modifiée par un autre utilisateur. Rechargez-la puis réessayez.", request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrity(DataIntegrityViolationException ex,
                                                             HttpServletRequest request) {
        // Le détail SQL (nom de contrainte, valeurs) reste côté serveur.
        log.warn("Violation d'intégrité sur {} : {}", request.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return respond(CommonErrorCode.DATA_INTEGRITY_VIOLATION,
                "L'opération viole une contrainte d'intégrité des données.", request);
    }

    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ProblemDetail> handleUnknownProperty(PropertyReferenceException ex,
                                                               HttpServletRequest request) {
        return respond(CommonErrorCode.MALFORMED_REQUEST,
                "Propriété inconnue dans les critères de tri : '%s'.".formatted(ex.getPropertyName()), request);
    }

    // ---------------------------------------------------------------- validation

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex,
                                                                   HttpServletRequest request) {
        List<FieldViolation> violations = ex.getConstraintViolations().stream()
                .map(v -> new FieldViolation(v.getPropertyPath().toString(), v.getMessage()))
                .sorted(Comparator.comparing(FieldViolation::field))
                .toList();
        ProblemDetail problem = problems.create(CommonErrorCode.VALIDATION_FAILED,
                "La requête contient des données invalides.", request.getRequestURI());
        problem.setProperty(ERRORS, violations);
        return ResponseEntity.badRequest().body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        List<FieldViolation> violations = ex.getBindingResult().getAllErrors().stream()
                .map(error -> new FieldViolation(
                        error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName(),
                        error.getDefaultMessage()))
                .sorted(Comparator.comparing(FieldViolation::field))
                .toList();
        return validationFailure(violations, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
                                                                            HttpHeaders headers,
                                                                            HttpStatusCode status,
                                                                            WebRequest request) {
        List<FieldViolation> violations = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldViolation(
                                result.getMethodParameter().getParameterName(), messageOf(error))))
                .sorted(Comparator.comparing(FieldViolation::field))
                .toList();
        return validationFailure(violations, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        log.debug("Corps de requête illisible sur {} : {}", pathOf(request), ex.getMessage());
        ProblemDetail problem = problems.create(CommonErrorCode.MALFORMED_REQUEST,
                "Le corps de la requête est absent ou mal formé.", pathOf(request));
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex,
                                                                          HttpHeaders headers, HttpStatusCode status,
                                                                          WebRequest request) {
        ProblemDetail problem = problems.create(CommonErrorCode.PAYLOAD_TOO_LARGE,
                "Le fichier dépasse la taille maximale autorisée (10 Mo).", pathOf(request));
        return handleExceptionInternal(ex, problem, headers, HttpStatus.PAYLOAD_TOO_LARGE, request);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
                                                        HttpStatusCode status, WebRequest request) {
        String parameter = ex.getPropertyName() != null ? ex.getPropertyName() : "paramètre";
        ProblemDetail problem = problems.create(CommonErrorCode.MALFORMED_REQUEST,
                "La valeur du paramètre '%s' est invalide.".formatted(parameter), pathOf(request));
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    // ---------------------------------------------------------------- filet de sécurité

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Erreur inattendue sur {} {}", request.getMethod(), request.getRequestURI(), ex);
        return respond(CommonErrorCode.INTERNAL_ERROR,
                "Une erreur interne est survenue. Si le problème persiste, contactez le support.", request);
    }

    /**
     * Point de passage de toutes les exceptions Spring MVC standard (404, 405, 415...) :
     * on y ajoute les propriétés communes au format d'erreur ESCALE.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        if (statusCode.is5xxServerError()) {
            log.error("Erreur serveur sur {}", pathOf(request), ex);
        }
        Object enrichedBody = body;
        if (body instanceof ProblemDetail problem) {
            problems.enrich(problem, defaultCodeFor(statusCode), pathOf(request));
        } else if (body == null) {
            enrichedBody = problems.create(statusCode, defaultCodeFor(statusCode), null, pathOf(request));
        }
        return super.handleExceptionInternal(ex, enrichedBody, headers, statusCode, request);
    }

    // ---------------------------------------------------------------- construction des réponses

    private ResponseEntity<Object> validationFailure(List<FieldViolation> violations, HttpHeaders headers,
                                                     WebRequest request) {
        ProblemDetail problem = problems.create(CommonErrorCode.VALIDATION_FAILED,
                "La requête contient des données invalides.", pathOf(request));
        problem.setProperty(ERRORS, violations);
        return ResponseEntity.badRequest().headers(headers).body(problem);
    }

    private ResponseEntity<ProblemDetail> respond(ErrorCode errorCode, String detail, HttpServletRequest request) {
        return ResponseEntity.status(errorCode.status())
                .body(problems.create(errorCode, detail, request.getRequestURI()));
    }

    private static String defaultCodeFor(HttpStatusCode statusCode) {
        if (statusCode.value() == HttpStatus.NOT_FOUND.value()) {
            return CommonErrorCode.RESOURCE_NOT_FOUND.code();
        }
        if (statusCode.value() == HttpStatus.BAD_REQUEST.value()) {
            return CommonErrorCode.MALFORMED_REQUEST.code();
        }
        if (statusCode.is5xxServerError()) {
            return CommonErrorCode.INTERNAL_ERROR.code();
        }
        HttpStatus resolved = HttpStatus.resolve(statusCode.value());
        return resolved != null ? resolved.name() : "HTTP_" + statusCode.value();
    }

    private static String pathOf(WebRequest request) {
        if (request instanceof ServletWebRequest servletRequest) {
            return servletRequest.getRequest().getRequestURI();
        }
        return null;
    }

    private static String messageOf(MessageSourceResolvable error) {
        return error.getDefaultMessage() != null ? error.getDefaultMessage() : "valeur invalide";
    }
}
