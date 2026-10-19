#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
set -a
source .local/runtime.env
set +a
exec java -jar target/identity-service-0.1.0-SNAPSHOT.jar
