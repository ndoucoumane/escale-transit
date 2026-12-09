# ESCALE — Backend

API REST d'ESCALE, logiciel de gestion des dossiers de transit, des documents douaniers et des stocks
d'une compagnie de transit et de logistique.

> **État d'avancement** : LOT 1 (fondations techniques) livré. Les modules métier
> (utilisateurs, authentification JWT, clients, transit...) arrivent dans les lots suivants.
> Aucun endpoint métier n'est encore exposé.

## Stack

| Élément | Version |
|---|---|
| Java | 21 |
| Spring Boot | 3.5.x (Web, Data JPA, Validation, Actuator) |
| Base de données | PostgreSQL 16 |
| Migrations | Flyway |
| Documentation API | springdoc-openapi 2.8 (Swagger UI) |
| Tests | JUnit 5, AssertJ, Mockito, Spring Boot Test, Testcontainers |
| Conteneurs | Docker, Docker Compose |

## Prérequis

- JDK 21
- Docker (requis pour PostgreSQL en développement **et** pour les tests d'intégration Testcontainers)
- Maven n'est pas nécessaire : utiliser le wrapper `./mvnw`.

## Configuration

Toute la configuration sensible passe par des variables d'environnement. Aucun secret n'est versionné.

```bash
cp .env.example .env   # puis remplacer les valeurs « change-me »
```

| Variable | Rôle | Défaut |
|---|---|---|
| `DB_URL` | URL JDBC PostgreSQL | — (obligatoire) |
| `DB_USERNAME` / `DB_PASSWORD` | Identifiants de la base | — (obligatoires) |
| `DB_POOL_MAX_SIZE` / `DB_POOL_MIN_IDLE` | Pool HikariCP | 10 / 2 |
| `SERVER_PORT` | Port HTTP | 8080 |
| `CORS_ALLOWED_ORIGINS` | Origines autorisées, séparées par des virgules | vide (CORS désactivé) ; dev : `localhost:5173,3000` |
| `SWAGGER_ENABLED` | Expose Swagger UI et `/v3/api-docs` | `false` (activé en `dev`) |
| `FORWARD_HEADERS_STRATEGY` | `framework` uniquement derrière un reverse proxy de confiance | `none` |
| `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` / `POSTGRES_HOST_PORT` | Conteneur PostgreSQL (compose) | port hôte 5434 |

Profils Spring :

- `dev` : activé automatiquement par `./mvnw spring-boot:run` ; charge `.env` s'il existe, Swagger actif,
  logs DEBUG sur `com.escale`.
- Aucun profil n'est activé implicitement par le jar : un déploiement mal configuré ne démarre donc
  jamais en mode développement (Swagger fermé, pas de lecture de `.env`).
- `test` : utilisé par les tests ; la datasource est fournie par Testcontainers.
- `prod` : aucune valeur par défaut pour les paramètres sensibles, Swagger désactivé sauf `SWAGGER_ENABLED=true`.

> Les variables d'environnement du shell sont **prioritaires** sur le fichier `.env`. Si votre shell exporte
> déjà `DB_PASSWORD` (pour un autre projet), lancez `env -u DB_PASSWORD ./mvnw spring-boot:run`.

Dates et heures : la JVM conteneurisée, les sessions PostgreSQL (`SET TIME ZONE 'UTC'`), Hibernate et
Jackson travaillent en **UTC**. Les instants sont sérialisés au format ISO-8601 (`2026-12-09T12:00:00Z`).

## Démarrage

### PostgreSQL seul, API depuis l'IDE ou Maven

```bash
docker compose up -d          # PostgreSQL 16 sur 127.0.0.1:5434
./mvnw spring-boot:run        # profil dev, lit .env
```

### Tout conteneurisé

```bash
docker compose --profile app up -d --build
```

Les ports ne sont publiés que sur `127.0.0.1`.

### Image de production

```bash
docker build -t escale-backend .
docker run -e SPRING_PROFILES_ACTIVE=prod -e DB_URL=... -e DB_USERNAME=... -e DB_PASSWORD=... -p 8080:8080 escale-backend
```

L'image est multi-stage, s'exécute avec un utilisateur non-root, et définit un `HEALTHCHECK` sur
`/actuator/health/liveness`.

## Migrations de base de données

- Emplacement : `src/main/resources/db/migration`, nommage `V<n>__<description>.sql`.
- Exécutées automatiquement au démarrage par Flyway ; Hibernate valide ensuite le mapping (`ddl-auto=validate`).
  Hibernate ne crée ni ne modifie jamais le schéma.
- `flyway clean` est désactivé dans tous les profils.
- **Règle d'équipe** : une migration appliquée dans un environnement partagé n'est jamais modifiée.
  Toute correction passe par une nouvelle migration versionnée.

## Tests

```bash
./mvnw verify
```

Docker doit être démarré : les tests d'intégration (`*IntegrationTest`) lancent un PostgreSQL 16 réel
via Testcontainers, exécutent les migrations Flyway et valident le mapping JPA.

## Documentation de l'API

En profil `dev` : <http://localhost:8080/swagger-ui.html> (spécification JSON : `/v3/api-docs`).

## Supervision

| Endpoint | Exposition |
|---|---|
| `/actuator/health` | public, sans détail des composants |
| `/actuator/health/liveness`, `/actuator/health/readiness` | sondes Kubernetes / Docker |
| `/actuator/info` | public |
| Tous les autres (`env`, `beans`, `heapdump`...) | **non exposés** |

## Conventions de l'API

### Réponse de succès

```json
{
  "success": true,
  "message": "Dossier créé avec succès",
  "data": { "id": "…", "dossierNumber": "ESC-2026-00001" },
  "timestamp": "2026-12-09T12:00:00Z"
}
```

Les listes de ressources métier sont toujours paginées (`?page=0&size=20&sort=createdAt,desc`,
taille maximale 100) et renvoient dans `data` :
`content`, `page` (à partir de 0), `size`, `totalElements`, `totalPages`, `first`, `last`.

### Réponse d'erreur (RFC 9457, `application/problem+json`)

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "La requête contient des données invalides.",
  "instance": "/api/v1/transit/dossiers",
  "errorCode": "VALIDATION_FAILED",
  "timestamp": "2026-12-09T12:00:00Z",
  "path": "/api/v1/transit/dossiers",
  "errors": [ { "field": "clientId", "message": "ne doit pas être nul" } ]
}
```

Un champ JSON inconnu dans une requête est rejeté (`400 MALFORMED_REQUEST`) plutôt qu'ignoré.
`detail` porte le message destiné à l'utilisateur ; `errorCode` est un identifiant stable à utiliser
côté frontend. Les traces d'exécution et les messages SQL ne sont jamais renvoyés.

| Exception | HTTP | `errorCode` |
|---|---|---|
| `ValidationException`, Bean Validation | 400 | `VALIDATION_FAILED` |
| JSON illisible, paramètre de type invalide | 400 | `MALFORMED_REQUEST` |
| `UnauthorizedException` | 401 | `UNAUTHORIZED` |
| `ForbiddenException` | 403 | `FORBIDDEN` |
| `ResourceNotFoundException` | 404 | `RESOURCE_NOT_FOUND` |
| `DuplicateResourceException` | 409 | `DUPLICATE_RESOURCE` |
| Verrou optimiste (`@Version`) | 409 | `CONCURRENT_MODIFICATION` |
| Contrainte SQL violée | 409 | `DATA_INTEGRITY_VIOLATION` |
| `BusinessException` | 422 (ou statut du code métier) | `BUSINESS_RULE_VIOLATION` ou code du module |
| Erreur inattendue | 500 | `INTERNAL_ERROR` |

Un module métier déclare ses propres codes en implémentant `com.escale.common.exception.ErrorCode`
(ex. une transition de statut interdite → `409 INVALID_STATUS_TRANSITION`).

### Corrélation

Chaque réponse porte un en-tête `X-Request-Id` (repris de la requête s'il est sûr, sinon généré),
également présent dans chaque ligne de log. Il permet de retrouver une erreur signalée par un utilisateur.

## Architecture

Monolithe modulaire, découpé par domaine métier :

```text
com.escale
├── config/          configuration transverse (OpenAPI, CORS, horloge)
├── common/
│   ├── exception/   hiérarchie d'exceptions + GlobalExceptionHandler
│   ├── response/    ApiResponse
│   ├── pagination/  PageResponse
│   └── web/         filtre de corrélation
└── <module>/        (lots suivants) auth, user, client, transit, ...
    ├── controller/  REST, sans logique métier
    ├── service/     règles métier, frontières transactionnelles
    ├── repository/  Spring Data JPA
    ├── entity/      entités JPA, jamais exposées par l'API
    ├── dto/request|response/
    └── mapper/
```

Règles de développement :

- Aucune logique métier dans les contrôleurs ; aucune entité JPA dans les réponses REST.
- `open-in-view` est désactivé : tout chargement de données a lieu dans la couche service.
- Les modules ne dépendent que de `common` et des API publiques des autres modules, sans cycle.
- Les données métier historisées ne sont jamais supprimées physiquement : on archive ou on désactive.
- L'instant courant s'obtient via le bean `Clock` (testabilité).
