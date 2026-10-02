#!/usr/bin/env bash

# Resolve the directory containing this script.
# BASH_SOURCE[0] works correctly even when this file is sourced.
OPS_DIR="$(
  cd -- "$(dirname -- "${BASH_SOURCE[0]}")" >/dev/null 2>&1
  pwd
)"

ENV_FILE="${OPS_DIR}/.env"

if [[ ! -f "$ENV_FILE" ]]; then
    echo "ERROR: $ENV_FILE not found."
    echo "Create it with:"
    echo "  cp ${OPS_DIR}/.env.example ${OPS_DIR}/.env"
    return 1 2>/dev/null || exit 1
fi

set -a
# shellcheck disable=SC1090
source "$ENV_FILE"
set +a

echo "TutorNet Ops environment loaded from: $ENV_FILE"
