#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
set -a
source .local/runtime.env
set +a
export SPRING_PROFILES_ACTIVE="${SPRING_PROFILES_ACTIVE:+${SPRING_PROFILES_ACTIVE},}local-docs"
exec java -jar target/identity-service-0.1.0-SNAPSHOT.jar
