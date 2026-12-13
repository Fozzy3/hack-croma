# Atajos de desarrollo local. `make` sin argumentos lista lo que hay.
API := http://localhost:8080
# Sin Maven instalado se usa el de Docker (requiere red de host: Linux).
MVN := $(or $(shell command -v mvn),docker run --rm --init --network host $(if $(DATABASE_URL),-e DATABASE_URL) -u $(shell id -u):$(shell id -g) -v $(CURDIR):/repo -v $(HOME)/.m2:/m2 -w /repo/apps/api maven:3.9-eclipse-temurin-25-alpine mvn -Dmaven.repo.local=/m2/repository -Duser.home=/tmp)

.DEFAULT_GOAL := help
.PHONY: help hooks dev web db install test carga demo verify break ai geo reset docs-serve docs-build docs-stop

help:  ## muestra esta ayuda
	@awk 'BEGIN{FS=":.*## "} /^[a-z][a-z-]*:.*## /{printf "  make %-8s %s\n", $$1, $$2}' $(MAKEFILE_LIST)

hooks:  ## gitleaks antes de cada commit (una vez por clon; necesita Docker)
	git config core.hooksPath .githooks

dev: db  ## base + API en http://localhost:8080 (el front va aparte: make web)
	cd apps/api && $(MVN) -q spring-boot:run

web: install  ## front Angular en http://localhost:4200, con recarga en caliente
	cd apps/web && npm start

db:  ## Postgres y ClickHouse, y espera a que respondan
	docker compose up -d --wait

install:  ## dependencias del front (solo la primera vez)
	@test -d apps/web/node_modules || (cd apps/web && npm install)

test: db  ## tests del back (los de dominio no necesitan base; los de módulo sí)
	@docker compose exec -T db psql -qU hack -d hack -tc "SELECT 1 FROM pg_database WHERE datname='hack_test'" | grep -q 1 || docker compose exec -T db createdb -U hack hack_test
	cd apps/api && $(MVN) -q test

carga:  ## 500 asignaciones simultáneas al mismo rubro (API arriba con LIMITE_ESCRITURAS=100000; no en la base de la demo)
	docker run --rm --network host -e API=$(API) -v $(CURDIR)/scripts:/s:ro grafana/k6:2.4.0 run --quiet /s/carga.js

demo:  ## carga los datos ficticios de la demo (con la API arriba y la base vacía)
	@./scripts/demo.sh

verify:  ## estado de la cadena
	@curl -s $(API)/ledger/verify; echo

break:  ## adultera el primer bloque por fuera de la API: la cadena debe romperse
	@docker compose exec -T db psql -qU hack -d hack -c "UPDATE ledger_entries SET content='adulterado' WHERE id=(SELECT min(id) FROM ledger_entries)" > /dev/null
	@$(MAKE) --no-print-directory verify

ai:  ## estado del módulo de IA (modelo, key, documentos indexados)
	@curl -s $(API)/ai/status; echo

geo:  ## features cargadas en el geovisor, por categoría
	@curl -s $(API)/geo/stats; echo

reset:  ## tira la base y el volumen: se arranca de cero
	docker compose down -v

DOCS_IMAGE ?= squidfunk/mkdocs-material:9
DOCS_PORT ?= 8000
DOCS_RUN = docker run --rm -e NO_MKDOCS_2_WARNING=1 -u $(shell id -u):$(shell id -g) -v $(CURDIR):/docs -w /docs

docs-serve: docs-stop  ## documentación en http://127.0.0.1:8000, se recarga al guardar
	$(DOCS_RUN) -d --name kupo-docs -p 127.0.0.1:$(DOCS_PORT):8000 $(DOCS_IMAGE) serve --dev-addr=0.0.0.0:8000 --livereload
	@echo "Documentación en http://127.0.0.1:$(DOCS_PORT)"

docs-build:  ## compila la documentación en site/ (falla con cualquier enlace roto)
	$(DOCS_RUN) $(DOCS_IMAGE) build --strict

docs-stop:  ## apaga docs-serve
	-@docker rm -f kupo-docs >/dev/null 2>&1 || true
