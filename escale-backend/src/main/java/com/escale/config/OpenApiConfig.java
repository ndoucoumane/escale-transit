package com.escale.config;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearer-jwt";
    private static final String PROBLEM_SCHEMA = "Problem";
    private static final String PROBLEM_REF = "#/components/schemas/" + PROBLEM_SCHEMA;
    private static final String PROBLEM_JSON = "application/problem+json";

    @Bean
    public OpenAPI escaleOpenApi(@Value("${spring.application.name}") String applicationName) {
        return new OpenAPI()
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Jeton obtenu via POST /api/v1/auth/login. Chaque opération exige en plus une permission précise.")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .info(new Info()
                        .title("ESCALE API")
                        .version("v1")
                        .description("""
                                API de gestion des dossiers de transit, documents et stocks (%s).

                                **Authentification** : `POST /api/v1/auth/login` renvoie un jeton d'accès (15 min) à \
                                transmettre dans `Authorization: Bearer <jeton>` ; le jeton de rafraîchissement est \
                                posé dans un cookie HttpOnly et renouvelé par `POST /api/v1/auth/refresh`.

                                **Autorisations** : chaque opération exige une permission (indiquée dans sa description). \
                                `GET /api/v1/auth/me` renvoie les permissions de l'utilisateur connecté.

                                **Erreurs** : format RFC 9457 (`application/problem+json`) enrichi de `errorCode` \
                                (identifiant stable à utiliser côté client), `timestamp`, `path` et, pour les erreurs \
                                de validation, `errors`.

                                **Concurrence** : les modifications exigent la `version` lue ; 409 \
                                `CONCURRENT_MODIFICATION` si la ressource a changé entre-temps.

                                **Pagination** : `page` (à partir de 0), `size` (100 au plus), `sort=champ,asc|desc` \
                                limité aux champs indiqués pour chaque liste.""".formatted(applicationName)));
    }

    /**
     * Ajoute à chaque opération les réponses d'erreur qu'elle peut renvoyer, au format RFC 9457 :
     * documentation exhaustive et homogène sans annoter chaque méthode.
     */
    @Bean
    public OpenApiCustomizer standardErrorResponses() {
        return openApi -> {
            // Enregistré ici et non dans le bean OpenAPI : springdoc reconstruit les schémas après sa création.
            openApi.getComponents().addSchemas(PROBLEM_SCHEMA, problemSchema());
            openApi.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
            boolean secured = operation.getSecurity() == null || !operation.getSecurity().isEmpty();
            boolean hasBody = method == PathItem.HttpMethod.POST || method == PathItem.HttpMethod.PUT
                    || method == PathItem.HttpMethod.PATCH;
            boolean writes = hasBody || method == PathItem.HttpMethod.DELETE;
            addError(operation, "400", "Requête invalide (VALIDATION_FAILED, MALFORMED_REQUEST)", hasBody || hasQuery(operation));
            addError(operation, "401", "Non authentifié ou jeton invalide (UNAUTHORIZED, TOKEN_EXPIRED, SESSION_REVOKED...)", true);
            addError(operation, "403", "Permission manquante (FORBIDDEN, INSUFFICIENT_PRIVILEGES)", secured);
            addError(operation, "404", "Ressource introuvable (RESOURCE_NOT_FOUND)", path.contains("{"));
            addError(operation, "409", "Conflit : doublon, version périmée ou règle métier (DUPLICATE_RESOURCE, CONCURRENT_MODIFICATION...)", writes);
            addError(operation, "500", "Erreur interne (INTERNAL_ERROR), sans détail technique", true);
            }));
        };
    }

    private static boolean hasQuery(Operation operation) {
        return operation.getParameters() != null
                && operation.getParameters().stream().anyMatch(parameter -> "query".equals(parameter.getIn()));
    }

    private static void addError(Operation operation, String status, String description, boolean applicable) {
        if (!applicable || operation.getResponses() == null || operation.getResponses().containsKey(status)) {
            return;
        }
        operation.getResponses().addApiResponse(status, new ApiResponse()
                .description(description)
                .content(new Content().addMediaType(PROBLEM_JSON,
                        new MediaType().schema(new Schema<>().$ref(PROBLEM_REF)))));
    }

    private static ObjectSchema problemSchema() {
        ObjectSchema fieldError = new ObjectSchema();
        fieldError.setProperties(Map.of("field", new StringSchema(), "message", new StringSchema()));
        ObjectSchema problem = new ObjectSchema();
        problem.description("Erreur au format RFC 9457 enrichi");
        problem.setProperties(Map.of(
                "type", new StringSchema().example("about:blank"),
                "title", new StringSchema().example("Conflict"),
                "status", new IntegerSchema().example(409),
                "detail", new StringSchema().description("Message destiné à l'utilisateur"),
                "instance", new StringSchema(),
                "errorCode", new StringSchema().description("Identifiant stable de l'erreur").example("INVALID_STATUS_TRANSITION"),
                "timestamp", new StringSchema().format("date-time"),
                "path", new StringSchema(),
                "errors", new ArraySchema().items(fieldError).description("Erreurs de validation par champ")));
        problem.setRequired(List.of("status", "errorCode", "timestamp"));
        return problem;
    }
}
