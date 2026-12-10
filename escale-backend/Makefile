# =====================================================================================
# ESCALE backend - raccourcis de développement
#   make            liste des commandes
#   make env        crée le fichier .env avec des secrets générés (première fois)
#   make dev        démarre PostgreSQL puis l'API en profil dev
# =====================================================================================

SHELL := /bin/bash
.DEFAULT_GOAL := help

COMPOSE := docker compose
MVN     := ./mvnw -B
# Les variables du shell priment sur .env (règle Spring) : on retire celles qu'un autre projet
# aurait pu exporter, pour que l'API utilise bien la configuration de ce dépôt.
CLEAN_ENV := env -u DB_URL -u DB_USERNAME -u DB_PASSWORD -u JWT_SECRET -u SPRING_PROFILES_ACTIVE

API_URL := http://localhost:$$(grep -E '^SERVER_PORT=' .env 2>/dev/null | cut -d= -f2 | grep . || echo 8080)

.PHONY: help env dev run db db-stop db-reset db-logs psql up down logs test test-unit test-it coverage \
        build docker-build clean check-env check-docker swagger health

help: ## Affiche cette aide
	@echo "ESCALE backend - commandes disponibles :"
	@grep -hE '^[a-zA-Z_-]+:.*## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*## "}; {printf "  \033[36mmake %-13s\033[0m %s\n", $$1, $$2}'

# ---------------------------------------------------------------- configuration

env: ## Crée .env depuis .env.example avec des secrets générés (ne remplace jamais un .env existant)
	@if [ -f .env ]; then \
	    echo ".env existe déjà : rien n'est modifié."; \
	else \
	    db_password=$$(openssl rand -hex 16); \
	    jwt_secret=$$(openssl rand -base64 48 | tr -d '\n'); \
	    admin_password="Escale-$$(openssl rand -hex 6)!"; \
	    sed -e "s|^POSTGRES_PASSWORD=.*|POSTGRES_PASSWORD=$$db_password|" \
	        -e "s|^DB_PASSWORD=.*|DB_PASSWORD=$$db_password|" \
	        -e "s|^JWT_SECRET=.*|JWT_SECRET=$$jwt_secret|" \
	        -e "s|^ESCALE_BOOTSTRAP_ADMIN_PASSWORD=.*|ESCALE_BOOTSTRAP_ADMIN_PASSWORD=$$admin_password|" \
	        .env.example > .env; \
	    chmod 600 .env; \
	    echo ".env créé (permissions 600)."; \
	    echo "Administrateur initial : $$(grep -E '^ESCALE_BOOTSTRAP_ADMIN_EMAIL=' .env | cut -d= -f2) / $$admin_password"; \
	    echo "Notez ce mot de passe : il sert à la première connexion."; \
	fi

check-env:
	@if [ ! -f .env ]; then echo "Fichier .env absent : lancez d'abord 'make env'."; exit 1; fi

check-docker:
	@docker info >/dev/null 2>&1 || { echo "Docker n'est pas démarré."; exit 1; }

# ---------------------------------------------------------------- développement

dev: check-env db run ## Démarre PostgreSQL puis l'API (profil dev, Swagger actif)

run: check-env ## Lance l'API seule (la base doit tourner)
	@echo "API : $(API_URL)  |  Swagger : $(API_URL)/swagger-ui.html"
	$(CLEAN_ENV) $(MVN) spring-boot:run

db: check-env check-docker ## Démarre PostgreSQL et attend qu'il soit prêt
	$(COMPOSE) up -d --wait postgres

db-stop: ## Arrête PostgreSQL (les données sont conservées)
	$(COMPOSE) stop postgres

db-reset: check-docker ## Supprime la base et ses données, puis la recrée vide (confirmation demandée)
	@read -p "Toutes les données locales seront supprimées. Continuer ? [o/N] " answer; \
	[ "$$answer" = "o" ] || [ "$$answer" = "O" ] || { echo "Annulé."; exit 1; }
	$(COMPOSE) down -v
	$(COMPOSE) up -d --wait postgres

db-logs: ## Affiche les logs de PostgreSQL
	$(COMPOSE) logs -f postgres

psql: check-env ## Ouvre une console SQL sur la base locale
	$(COMPOSE) exec postgres sh -c 'psql -U "$$POSTGRES_USER" -d "$$POSTGRES_DB"'

# ---------------------------------------------------------------- tout dans Docker

up: check-env check-docker ## Démarre PostgreSQL et l'API conteneurisée
	$(COMPOSE) --profile app up -d --build --wait
	@echo "API : $(API_URL)"

down: ## Arrête tous les conteneurs (les données sont conservées)
	$(COMPOSE) --profile app down

logs: ## Affiche les logs de l'API conteneurisée
	$(COMPOSE) --profile app logs -f api

# ---------------------------------------------------------------- tests et build

test: check-docker ## Tous les tests (unitaires + intégration PostgreSQL) et rapport de couverture
	$(CLEAN_ENV) $(MVN) verify
	@echo "Couverture : target/site/jacoco/index.html"

test-unit: ## Tests rapides, sans Docker (unitaires et architecture)
	$(CLEAN_ENV) $(MVN) test -Dtest='!*IntegrationTest,!*MigrationTest' -Dsurefire.failIfNoSpecifiedTests=false

test-it: check-docker ## Tests d'intégration uniquement (PostgreSQL via Testcontainers)
	$(CLEAN_ENV) $(MVN) test -Dtest='*IntegrationTest,*MigrationTest' -Dsurefire.failIfNoSpecifiedTests=false

coverage: test ## Alias de 'make test' (rapport : target/site/jacoco/index.html)

build: ## Construit le jar sans lancer les tests
	$(MVN) -DskipTests package

docker-build: check-docker ## Construit l'image Docker de production
	docker build -t escale-backend:local .

clean: ## Supprime les fichiers de build
	$(MVN) -q clean

# ---------------------------------------------------------------- utilitaires

swagger: ## Affiche l'adresse de Swagger UI
	@echo "$(API_URL)/swagger-ui.html"

health: ## Vérifie que l'API répond
	@curl -sf "$(API_URL)/actuator/health" && echo || { echo "L'API ne répond pas sur $(API_URL)."; exit 1; }
