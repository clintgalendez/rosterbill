.DEFAULT_GOAL := help
.PHONY: help up seed down reset logs e2e kind test format

help: ## List the commands
	@grep -E '^[a-z0-9-]+:.*##' $(MAKEFILE_LIST) | awk -F ':.*## ' '{printf "%-8s %s\n", $$1, $$2}'

.env:
	cp .env.example .env

up: .env ## Build and start everything, then load the demo data
	docker compose up --build --detach --wait
	docker compose run --rm seed

seed: .env ## Load the demo data again (changes nothing if it is there)
	docker compose run --rm seed

down: .env ## Stop everything and keep the data
	docker compose down

reset: .env ## Stop everything and delete the data
	docker compose down --volumes

logs: .env ## Follow the logs of both services
	docker compose logs --follow timesheet billing

e2e: ## Follow a shift through the running stack and check every step
	./scripts/e2e.sh

kind: ## Deploy to a local Kubernetes cluster and run the same checks there
	./scripts/kind.sh

test: ## Run all tests (needs JDK 25 and Docker)
	./gradlew build

format: ## Format the code
	./gradlew spotlessApply
