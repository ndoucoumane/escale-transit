# ESCALE — Backend

API REST d'ESCALE, logiciel de gestion des dossiers de transit, des documents douaniers et des stocks
d'une compagnie de transit et de logistique.

> **État d'avancement** : socle et module transit livrés (LOT 1 à 6) : sécurité, utilisateurs et rôles,
> clients, dossiers de transit, déclarations douanières, BL, conteneurs, affectations. Hors périmètre à ce
> jour : gestion documentaire (fichiers), finances, stocks et entrepôts, notifications, intégration
> Orbis Infinity.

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
| `BUSINESS_TIME_ZONE` | Fuseau métier (année de numérotation, recherches par date) | `Africa/Dakar` |
| `escale.transit.container.verify-check-digit` | Vérification du chiffre de contrôle ISO 6346 | `true` |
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

### Avec make (recommandé)

```bash
make env     # première fois : crée .env avec des secrets générés et affiche le mot de passe admin
make dev     # démarre PostgreSQL puis l'API (profil dev) ; Swagger : http://localhost:8080/swagger-ui.html
make help    # toutes les commandes : db, db-reset, psql, up, down, logs, test, test-unit, test-it, build...
```

`make` ignore les variables `DB_*` / `JWT_SECRET` éventuellement exportées par le shell (autre projet),
qui primeraient sinon sur `.env`. `make env` ne remplace jamais un `.env` existant.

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
| GET | `/api/v1/clients/{id}/dossiers` | `CLIENT_READ` + `TRANSIT_DOSSIER_READ` |
| GET | `/api/v1/transit/dossiers`, `/{id}`, `/reference/{numero}`, `/{id}/history` | `TRANSIT_DOSSIER_READ` |
| POST | `/api/v1/transit/dossiers` | `TRANSIT_DOSSIER_CREATE` |
| PUT | `/api/v1/transit/dossiers/{id}` | `TRANSIT_DOSSIER_UPDATE` |
| PATCH | `/api/v1/transit/dossiers/{id}/status` | `TRANSIT_DOSSIER_UPDATE` (+ `TRANSIT_DOSSIER_CLOSE` pour clôturer, annuler, rouvrir) |
| PATCH | `/api/v1/transit/dossiers/{id}/archive` | `TRANSIT_DOSSIER_ARCHIVE` |
| GET | `/api/v1/transit/dossiers/{id}/summary` | `TRANSIT_DOSSIER_READ` |
| GET | `/api/v1/transit/dossiers/{id}/declarations`, `/bills-of-lading`, `/containers`, `/assignments`, `/fees` | `TRANSIT_DOSSIER_READ` |
| GET | `/api/v1/transit/declarations?number=`, `/declarations/{id}` | `TRANSIT_DOSSIER_READ` |
| GET | `/api/v1/transit/bills-of-lading?number=`, `/bills-of-lading/{id}` | `TRANSIT_DOSSIER_READ` |
| GET | `/api/v1/transit/containers/search?number=`, `/containers/{id}` | `TRANSIT_DOSSIER_READ` |
| POST / PUT / DELETE | déclarations, BL, conteneurs d'un dossier | `TRANSIT_DOSSIER_UPDATE` |
| POST / DELETE | `/api/v1/transit/dossiers/{id}/assignments…` | `TRANSIT_DOSSIER_ASSIGN` |
| GET | `/api/v1/transit/fees/{id}` | `TRANSIT_DOSSIER_READ` |
| POST / PUT / DELETE | `/api/v1/transit/dossiers/{id}/fees`, `/api/v1/transit/fees/{id}` | `TRANSIT_FEE_MANAGE` |
| GET | `/api/v1/transit/{declarations,bills-of-lading,fees}/{id}/attachments`, `/attachments/{id}/content` | `TRANSIT_DOSSIER_READ` |
| POST / DELETE | `/api/v1/transit/{declarations,bills-of-lading}/{id}/attachments…` | `TRANSIT_DOSSIER_UPDATE` |
| POST / DELETE | `/api/v1/transit/fees/{id}/attachments…` | `TRANSIT_FEE_MANAGE` |

Tout autre endpoint exige une authentification ; être authentifié ne suffit jamais pour une opération
métier : chaque endpoint vérifie une permission précise (`@PreAuthorize`).

### Rôles initiaux (à valider métier)

| Rôle | Permissions actuelles |
|---|---|
| `ADMIN` | toutes (verrouillé : ses permissions ne sont pas modifiables) |
| `TRANSIT_MANAGER` | `USER_READ`, `ROLE_READ`, toutes les permissions `CLIENT_*` et `TRANSIT_DOSSIER_*` (dont `ASSIGN`), `TRANSIT_FEE_MANAGE` |
| `TRANSIT_AGENT` | `CLIENT_READ`, `CLIENT_CREATE`, `CLIENT_UPDATE`, `TRANSIT_DOSSIER_READ`, `TRANSIT_DOSSIER_CREATE`, `TRANSIT_DOSSIER_UPDATE`, `TRANSIT_FEE_MANAGE` |
| `ACCOUNTANT` | `CLIENT_READ`, `TRANSIT_DOSSIER_READ`, `TRANSIT_FEE_MANAGE` |
| `WAREHOUSE_KEEPER` | `CLIENT_READ`, `TRANSIT_DOSSIER_READ` |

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

## Dossiers de transit

- **Numéro** `ESC-<année>-<rang>` attribué par le serveur : compteur annuel en base incrémenté
  atomiquement dans la transaction de création. Pas de doublon sous concurrence, pas de trou
  (une création échouée ne consomme pas de numéro), remise à 1 au 1er janvier (fuseau `BUSINESS_TIME_ZONE`).
- **Statut initial** `DRAFT`. Cycle de vie :

  ```text
  DRAFT ─► OPEN ─► IN_PROGRESS ─► COMPLETED ─► CLOSED
                     ▲     │           │
                     │     ▼           └─► IN_PROGRESS   (réouverture : motif + TRANSIT_DOSSIER_CLOSE)
                   BLOCKED (motif)
  DRAFT, OPEN, IN_PROGRESS, BLOCKED ─► CANCELLED         (motif + TRANSIT_DOSSIER_CLOSE)
  ```

  Toute autre transition : `409 INVALID_STATUS_TRANSITION`. La réponse d'un dossier expose
  `allowedTransitions` pour adapter l'interface.
- **Historique** : chaque création et changement de statut ajoute une entrée (ancien / nouveau statut,
  motif, auteur, date), dans la même transaction. Ordre garanti par une colonne d'ordre générée en base.
- **Modification** : `PUT` exige la `version` lue (`409 CONCURRENT_MODIFICATION`) ; impossible sur un
  dossier clôturé, annulé ou archivé (`409 DOSSIER_NOT_EDITABLE`). Un client désactivé ne reçoit pas
  de nouveau dossier (`422 CLIENT_INACTIVE`). L'agent principal doit être actif et habilité
  (`TRANSIT_DOSSIER_UPDATE`). Dates contrôlées (arrivée ≥ départ, livraison effective non future...).
- **Archivage** : uniquement pour un dossier `CLOSED` ou `CANCELLED` ; les dossiers archivés sont exclus
  de la recherche par défaut (`archived=true` pour les consulter) mais inclus dans `/clients/{id}/dossiers`.
- **Recherche** `GET /transit/dossiers` : `dossierNumber` (fragment), `clientId`, `dossierType`,
  `transportMode`, `status` (répétable), `priority`, `assignedUserId`, `createdFrom/To`, `arrivalFrom/To`,
  `deliveryFrom/To` (livraison effective, sinon prévue), `archived`. Dates `AAAA-MM-JJ`, bornes incluses.
  Tri : `dossierNumber`, `createdAt`, `updatedAt`, `departureDate`, `arrivalDate`, `estimatedDeliveryDate`,
  `priorityRank` (priorité métier LOW < NORMAL < HIGH < URGENT).

## Déclarations, BL, conteneurs, affectations, frais

Aucun ajout, modification ou suppression n'est possible sur un dossier clôturé, annulé ou archivé
(`409 DOSSIER_NOT_EDITABLE`). Les modifications exigent la `version` lue.

- **Déclarations en douane** : numéro normalisé (majuscules, sans espace), unique **par bureau de douane**.
  Statut douanier `DRAFT → LODGED → UNDER_INSPECTION → RELEASED`, ou `REJECTED` / `CANCELLED`.
  Seule une déclaration `DRAFT` peut être supprimée ; une déclaration déposée s'annule
  (`409 DECLARATION_NOT_DELETABLE`). Circuit de dédouanement `customsCircuit` attribué par la douane :
  `GREEN` (bon à enlever), `YELLOW` (contrôle documentaire), `RED` (visite physique) ; interdit sur un
  brouillon (`400`, champ `customsCircuit`).
- **BL** : numéro unique **au sein d'un dossier** (un BL master de groupage peut concerner plusieurs dossiers).
  Type `MASTER`, `HOUSE` ou `OTHER` ; pour `OTHER`, la précision `blTypeOther` (100 caractères) est obligatoire.
  Elle est effacée dès que le type redevient `MASTER` ou `HOUSE`. Les BL `OTHER` antérieurs à la migration V5
  restent valides sans précision, jusqu'à leur prochaine modification.
- **Conteneurs** : référentiel unique par numéro ISO 6346 (format et chiffre de contrôle vérifiés),
  distinct de son rattachement au dossier (scellé, marchandise, poids brut, colis). Un conteneur inconnu est
  enregistré (type et taille requis) ; un conteneur connu est réutilisé sans jamais être modifié en silence
  (`409 CONTAINER_MISMATCH`). Un conteneur ne peut être rattaché qu'à **un seul dossier en cours**
  (DRAFT, OPEN, IN_PROGRESS, BLOCKED) : `409 CONTAINER_IN_USE` ; il est libéré quand le dossier est livré.
  Le poids brut ne peut dépasser la masse maximale connue du conteneur.
- **Affectations** : `LEAD` (responsable principal, un seul actif) et `SUPPORT`. Affecter, réaffecter ou
  retirer exige `TRANSIT_DOSSIER_ASSIGN` ; l'agent doit être actif et habilité (`TRANSIT_DOSSIER_UPDATE`).
  Retirer une affectation la clôture (`unassignedAt`) : l'historique est complet (`?includeHistory=true`).
  `assignedUser` du dossier reflète toujours l'affectation `LEAD` active ; le modifier via `PUT` du dossier
  exige aussi `TRANSIT_DOSSIER_ASSIGN` (sauf un agent se désignant lui-même à la création).
- **Frais** : `BAD_INVOICE` (facture BAD), `PORT_TAX` (taxe de port), `HANDLING` (manutention), `BSC`,
  `ESCORT` (escorte), `BRIGADE` ou `OTHER` (précision `feeTypeOther` obligatoire, effacée pour les autres types).
  Montant positif, devise ISO 4217 (`XOF` par défaut), n° de facture ou quittance, bénéficiaire, date de facture.
  Statut `TO_PAY` ou `PAID` ; un frais `PAID` exige `paidDate` (ni future, ni antérieure à la facture).
  Un frais réglé ne se supprime pas (`409 FEE_NOT_DELETABLE`) : il faut d'abord le repasser `TO_PAY`.
  Saisie et règlement : `TRANSIT_FEE_MANAGE` (le comptable peut gérer les frais sans modifier le dossier).
- **Pièces jointes** des déclarations, BL et frais : `POST …/{id}/attachments` en `multipart/form-data`
  (partie `file`). PDF, PNG ou JPEG uniquement, **reconnus à leur contenu** (signature du fichier), 10 Mo au
  plus (`413 PAYLOAD_TOO_LARGE` au-delà), 20 par élément (`409 ATTACHMENT_LIMIT_REACHED`). Nom de fichier
  assaini (sans chemin ni caractère de contrôle), empreinte SHA-256 conservée. Contenu stocké en base
  (table séparée, jamais chargé par les listes) ; téléchargement par `GET /attachments/{id}/content`.
  Une pièce jointe est supprimée avec son élément ; ajout et suppression impossibles sur un dossier terminé.
- **Synthèse** `GET /dossiers/{id}/summary` : agents actifs, déclarations par statut, nombre de BL,
  conteneurs (nombre, poids brut total, colis), frais par devise (`fees` : nombre, total, réglé, reste à payer),
  dernier changement de statut.
- **Recherche des dossiers** : critères supplémentaires `declarationNumber`, `blNumber`, `containerNumber`
  (fragments) ; `assignedUserId` couvre toute affectation active (principal ou appui).

## Tests et qualité

```bash
./mvnw verify                      # tous les tests + rapport de couverture
./mvnw test -Dtest=ClientServiceTest   # une classe
```

Docker doit être démarré : les tests d'intégration lancent un PostgreSQL 16 réel via Testcontainers.
Rapport de couverture JaCoCo : `target/site/jacoco/index.html` (≈ 95 % des lignes, 78 % des branches).

| Catégorie | Exemples | Ce qui est vérifié |
|---|---|---|
| Unitaires (JUnit 5, Mockito, AssertJ) | `TransitDossierServiceTest`, `DossierStatusPolicyTest`, `CustomsDeclarationServiceTest`, `ContainerServiceTest`, `DossierAssignmentServiceTest`, `JwtTokenProviderTest` | règles métier, transitions (matrice complète), erreurs, validations |
| Intégration (`*IntegrationTest`, Testcontainers) | `TransitDossierIntegrationTest`, `TransitDocumentsIntegrationTest`, `AuthIntegrationTest`, `ClientIntegrationTest` | migrations Flyway réelles, mapping JPA, contraintes SQL, transactions, pagination, recherche, concurrence (numérotation, jetons, conteneurs), absence de N+1 |
| Sécurité | `SecurityMatrixIntegrationTest`, `SensitiveDataMaskingTest` | tout endpoint `/api/**` exige une authentification (balayage automatique) ; matrice rôles × opérations sensibles (403) ; aucun secret dans les `toString()` |
| Architecture (ArchUnit) | `ArchitectureTest` | pas de cycle entre modules, pas d'entité ni de dépôt dans les contrôleurs, transactions dans les services, **une permission sur chaque endpoint métier** |
| Documentation | `OpenApiDocumentationIntegrationTest` | chaque opération documentée (résumé, tag, sécurité, erreurs) ; aucun endpoint oublié |
| Migrations | `LeadAssignmentBackfillMigrationTest` | reprise de données de V4 sur une base existante |

Un nouvel endpoint sans `@PreAuthorize`, accessible sans authentification ou non documenté fait échouer le build.

## Documentation de l'API

En profil `dev` : <http://localhost:8080/swagger-ui.html> (spécification JSON : `/v3/api-docs`).
Bouton « Authorize » : coller le jeton obtenu par `POST /api/v1/auth/login`.

Chaque opération documente sa permission requise, ses règles métier et ses réponses d'erreur
(schéma `Problem`, RFC 9457, avec `errorCode`).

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
├── transit/         dossiers, cycle de vie, historique, numérotation
└── <module>/        (à venir) document, finance, stock, warehouse, notification, ...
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
- L'instant courant s'obtient via le bean `Clock` (testabilité), à la microseconde (précision PostgreSQL).
- Toute écriture concurrente sensible est protégée en base (contraintes, index uniques partiels, verrous)
  et pas seulement par le code Java.
- Toute nouvelle permission est ajoutée par une migration Flyway et attribuée au rôle `ADMIN`
  (un test vérifie que chaque constante de `Permissions` existe en base).

## Limites connues et décisions ouvertes

- Avec `@PreAuthorize`, Spring valide le corps de la requête **avant** de vérifier la permission : un
  utilisateur non habilité envoyant un corps invalide reçoit `400` au lieu de `403`. Aucune donnée n'est
  lue ni modifiée ; seule la structure des DTO, déjà publique via OpenAPI, est révélée.
- La limitation des tentatives de connexion est par compte (verrouillage temporaire) ; une limitation
  par adresse IP est à placer au niveau du reverse proxy.
- Les statuts douaniers d'une déclaration n'ont pas de cycle de vie imposé (liste de valeurs uniquement).
- Les hypothèses métier à valider (rôles, permissions, formats NINEA / NIF, unicité des numéros de
  déclaration et de BL, libération des conteneurs) sont rappelées dans les sections correspondantes.
