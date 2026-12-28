#!/usr/bin/env bash
# Deploys everything to a local kind cluster and runs the end-to-end checks against it.
# Needs Docker, kind and kubectl. Remove the cluster with: kind delete cluster --name rosterbill
set -euo pipefail
cd "$(dirname "$0")/.."

kubectl() { command kubectl --context kind-rosterbill --namespace rosterbill "$@"; }

kind get clusters | grep -qx rosterbill || kind create cluster --name rosterbill --wait 90s

[[ -f .env ]] || cp .env.example .env
docker compose build timesheet billing
kind load docker-image --name rosterbill \
  rosterbill/timesheet-service:local rosterbill/billing-service:local

# In a real environment the database and Kafka exist before the services are deployed.
kubectl apply -k deploy/k8s/local/dependencies
kubectl rollout status deployment postgres kafka redis --timeout=180s
deployed=$(kubectl get deployment timesheet-service --ignore-not-found --output name)
kubectl apply -k deploy/k8s/local
if [[ -n $deployed ]]; then
  # The image tag never changes, so ask for a restart to pick up a new build.
  kubectl rollout restart deployment timesheet-service billing-service
fi
kubectl rollout status deployment timesheet-service billing-service --timeout=240s

for database in timesheet billing; do
  kubectl exec -i deployment/postgres -- psql -U postgres -d "$database" -q -v ON_ERROR_STOP=1 \
    <"deploy/demo/$database.sql"
done

kubectl port-forward service/timesheet-service 18081:80 >/dev/null &
kubectl port-forward service/billing-service 18082:80 >/dev/null &
trap 'kill $(jobs -p)' EXIT
for port in 18081 18082; do
  curl -fsS --retry 20 --retry-delay 1 --retry-connrefused -o /dev/null \
    "http://localhost:$port/actuator/health/readiness"
done

TIMESHEET_URL=http://localhost:18081 BILLING_URL=http://localhost:18082 ./scripts/e2e.sh
