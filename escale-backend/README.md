# ESCALE — Backend

API REST d'ESCALE, logiciel de gestion des dossiers de transit, des documents douaniers et des stocks
d'une compagnie de transit et de logistique.

> **État d'avancement** : LOT 1 (fondations techniques), LOT 2 (utilisateurs, rôles, permissions,
> authentification JWT) et LOT 3 (clients et contacts) livrés. Le module transit arrive au LOT 4.

## Stack

| Élément | Version |
|---|---|
| Java | 21 |
| Spring Boot | 3.5.x (Web, Data JPA, Validation, Actuator) |
| Sécurité | Spring Security 6, JWT HS256 (jjwt 0.12), BCrypt |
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
| `JWT_SECRET` | Clé de signature des JWT, **≥ 32 octets** (`openssl rand -base64 48`) | — (obligatoire, démarrage refusé sinon) |
| `JWT_ACCESS_TOKEN_TTL` | Durée de vie du jeton d'accès | `15m` |
| `REFRESH_TOKEN_TTL` | Durée de vie glissante d'une session | `7d` |
| `REFRESH_COOKIE_SECURE` | Attribut `Secure` du cookie de rafraîchissement | `true` (`false` en `dev`) |
| `LOGIN_MAX_FAILED_ATTEMPTS` / `LOGIN_LOCK_DURATION` | Verrouillage temporaire après échecs | `5` / `15m` |
| `ESCALE_BOOTSTRAP_ADMIN_EMAIL` / `ESCALE_BOOTSTRAP_ADMIN_PASSWORD` | Premier administrateur (base vide uniquement) | — |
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

## Sécurité et authentification

### Premier démarrage

Aucun compte n'est livré par les migrations (pas de mot de passe connu à l'avance). Au premier démarrage
sur une base vide, définir `ESCALE_BOOTSTRAP_ADMIN_EMAIL` et `ESCALE_BOOTSTRAP_ADMIN_PASSWORD` (12 caractères
minimum) : un administrateur est créé, puis ces variables doivent être **retirées**. Elles sont ignorées
dès qu'un utilisateur existe.

### Endpoints

| Méthode | Chemin | Accès |
|---|---|---|
| POST | `/api/v1/auth/login` | public |
| POST | `/api/v1/auth/refresh` | public (cookie de rafraîchissement) |
| POST | `/api/v1/auth/logout` | public (idempotent) |
| GET | `/api/v1/auth/me` | authentifié |
| POST | `/api/v1/auth/change-password` | authentifié |
| GET | `/api/v1/users`, `/api/v1/users/{id}` | `USER_READ` |
| POST | `/api/v1/users` | `USER_CREATE` (+ `USER_ASSIGN_ROLES` si rôles fournis) |
| PUT | `/api/v1/users/{id}` | `USER_UPDATE` |
| PATCH | `/api/v1/users/{id}/enable`, `/disable` | `USER_ACTIVATION` |
| PUT | `/api/v1/users/{id}/roles` | `USER_ASSIGN_ROLES` |
| PUT | `/api/v1/users/{id}/password` | `USER_RESET_PASSWORD` |
| GET | `/api/v1/roles`, `/api/v1/roles/{id}` | `ROLE_READ` |
| POST / PUT / DELETE | `/api/v1/roles…`, `/api/v1/roles/{id}/permissions` | `ROLE_MANAGE` |
| GET | `/api/v1/permissions` | `ROLE_READ` |
| GET | `/api/v1/clients`, `/api/v1/clients/{id}`, `/api/v1/clients/code/{code}` | `CLIENT_READ` |
| POST | `/api/v1/clients` | `CLIENT_CREATE` |
| PUT | `/api/v1/clients/{id}` | `CLIENT_UPDATE` |
| PATCH | `/api/v1/clients/{id}/activate`, `/deactivate` | `CLIENT_ACTIVATION` |
| GET | `/api/v1/clients/{id}/contacts` | `CLIENT_READ` |
| POST / PUT / DELETE | `/api/v1/clients/{id}/contacts…` | `CLIENT_UPDATE` |

Tout autre endpoint exige une authentification ; être authentifié ne suffit jamais pour une opération
métier : chaque endpoint vérifie une permission précise (`@PreAuthorize`).

### Rôles initiaux (à valider métier)

| Rôle | Permissions actuelles |
|---|---|
| `ADMIN` | toutes (verrouillé : ses permissions ne sont pas modifiables) |
| `TRANSIT_MANAGER` | `USER_READ`, `ROLE_READ`, `CLIENT_READ`, `CLIENT_CREATE`, `CLIENT_UPDATE`, `CLIENT_ACTIVATION` |
| `TRANSIT_AGENT` | `CLIENT_READ`, `CLIENT_CREATE`, `CLIENT_UPDATE` |
| `WAREHOUSE_KEEPER`, `ACCOUNTANT` | `CLIENT_READ` |

Les permissions des modules métier (dossiers, clients, stocks...) seront ajoutées par les migrations
des lots correspondants. Les permissions sont définies par le code (`com.escale.permission.Permissions`)
et la base : l'API permet de composer des rôles, pas d'inventer des permissions.

### Mécanismes

- **Jeton d'accès** JWT HS256, 15 min, ne contenant que l'utilisateur (`sub`) et la session (`sid`).
  Rôles, permissions, état du compte et de la session sont **relus en base à chaque requête** :
  désactivation, déconnexion et retrait de droits s'appliquent immédiatement.
- **Jeton de rafraîchissement** opaque (256 bits), stocké haché (SHA-256), à usage unique (rotation).
  Rejouer un jeton déjà utilisé révoque toute la session (détection de vol). Transmis uniquement
  dans un cookie `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth`.
- **Mots de passe** : BCrypt (coût 12) via `DelegatingPasswordEncoder` ; 12 caractères minimum,
  72 octets maximum (limite BCrypt), sans l'identifiant de l'utilisateur.
- **Force brute** : 5 échecs → verrouillage 15 min. Email inconnu, mauvais mot de passe et compte
  désactivé renvoient la même erreur (`INVALID_CREDENTIALS`), en temps comparable.
- **Protection des comptes** : on ne peut ni se désactiver, ni modifier ses propres rôles ; on ne peut
  administrer un utilisateur, ou attribuer un rôle ou une permission, que si l'on détient soi-même toutes
  les permissions concernées (`403 INSUFFICIENT_PRIVILEGES`) ; le dernier administrateur actif ne peut
  être ni désactivé ni rétrogradé (`409 LAST_ACTIVE_ADMIN`).

### Intégration frontend (React)

- Envoyer `Authorization: Bearer <accessToken>` sur chaque appel.
- Appeler `/api/v1/auth/*` avec `credentials: 'include'` (cookie de rafraîchissement).
- Sur `401` avec `errorCode = TOKEN_EXPIRED` : appeler `/auth/refresh` puis rejouer la requête.
  **Sérialiser les rafraîchissements** (une seule requête `/refresh` à la fois, partagée par les appels
  en attente). Sur `SESSION_REVOKED` ou `INVALID_REFRESH_TOKEN` : renvoyer vers l'écran de connexion.
- Le frontend et l'API doivent être servis depuis le **même site** (ex. `app.exemple.sn` et
  `api.exemple.sn`) pour que le cookie `SameSite=Strict` soit transmis.
- `GET /api/v1/auth/me` fournit les permissions effectives pour adapter l'interface (l'API reste seule juge).

## Clients

- **Code client** attribué par le serveur (`CLI-00001`, séquence PostgreSQL : unique même en cas de
  créations simultanées). Un code envoyé par le frontend est refusé (champ inconnu → 400).
- **NINEA / NIF** facultatifs, normalisés (majuscules, sans espace ni séparateur, 5 à 20 caractères)
  et uniques lorsqu'ils sont renseignés (`409 DUPLICATE_RESOURCE`).
- **Pays** : code ISO 3166-1 alpha-2 vérifié contre la liste ISO.
- **Aucune suppression** : un client est désactivé (`PATCH …/deactivate`) ; il reste consultable avec
  son historique et ne pourra plus recevoir de nouveaux dossiers (LOT 4).
- **Modification concurrente** : `PUT /clients/{id}` exige la `version` lue. Si un autre utilisateur a
  modifié le client entre-temps : `409 CONCURRENT_MODIFICATION` (rien n'est écrasé ; recharger puis réessayer).
- **Recherche** `GET /clients?q=&clientType=&status=&city=&countryCode=&page=&size=&sort=` ;
  `q` cherche dans le code, la raison sociale (index trigramme), le NINEA, le NIF et l'email.
- **Contacts** : email ou téléphone obligatoire ; au plus un contact principal par client
  (garanti par un index unique) ; désigner un nouveau principal retire ce statut au précédent.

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
│   ├── persistence/ BaseEntity (UUID), AuditableEntity (auteurs, dates, @Version)
│   └── web/         filtre de corrélation
├── security/        chaîne de filtres, JWT, PrivilegeGuard (anti-élévation)
├── auth/            connexion, sessions, jetons de rafraîchissement
├── user/            comptes utilisateurs
├── role/            rôles
├── permission/      catalogue des permissions
├── client/          clients et contacts
└── <module>/        (lots suivants) transit, ...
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
