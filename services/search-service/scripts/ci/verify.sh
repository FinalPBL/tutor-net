#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."

# This gate owns its isolated source simulation and real container stores.
if [[ -n "${SEARCH_SIMULATION_URL:-}" ]]; then
  echo 'Unset SEARCH_SIMULATION_URL: this gate owns its local simulation.' >&2
  exit 1
fi
docker info > /dev/null
postman --version
python3 -m unittest discover -s scripts/ci -p 'test_*.py' -v
postman collection lint postman/collections -f error
postman environment lint postman/environments/local-example.environment.yaml -f error
postman spec lint docs/search/openapi.yaml --issueType=syntax -f error --no-report-events
bash ./mvnw -U -B -ntp clean verify
python3 scripts/ci/check-reports.py target
