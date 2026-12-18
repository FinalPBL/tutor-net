#!/usr/bin/env bash
set -Eeuo pipefail

readonly LOCAL_API='https://127.0.0.1:16443'
readonly ECR_REGISTRY='316658061951.dkr.ecr.ap-southeast-2.amazonaws.com'
readonly EVIDENCE_DIR="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/staging-deploy-evidence"
readonly KUBECONFIG_PATH="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/staging-kubeconfig"

DEPLOYMENT=''
CONTAINER=''
APPROVED_DIGEST=''
IMAGE_REF=''
SSM_PID=''

fail() {
  printf 'ERROR: %s\n' "$1" >&2
  exit 1
}

configure_service() {
  NAMESPACE='tutornet-staging'
  case "${STAGING_SERVICE:-}" in
    scheduling-service)
      DEPLOYMENT='scheduling-service'
      CONTAINER='scheduling-service'
      ECR_REPOSITORY='tutornet/aws-demo/scheduling'
      APPROVED_DIGEST="${STAGING_APPROVED_SCHEDULING_DIGEST:-}"
      ;;
    subscription-service)
      DEPLOYMENT='subscription-service'
      CONTAINER='subscription-service'
      ECR_REPOSITORY='tutornet/aws-demo/subscription'
      APPROVED_DIGEST="${STAGING_APPROVED_SUBSCRIPTION_DIGEST:-}"
      ;;
    social-graph-service)
      DEPLOYMENT='social-graph-service'
      CONTAINER='social-graph-service'
      ECR_REPOSITORY='tutornet/aws-demo/social-graph'
      APPROVED_DIGEST="${STAGING_APPROVED_SOCIAL_GRAPH_DIGEST:-}"
      ;;
    identity-service)
      DEPLOYMENT='identity-service'
      CONTAINER='identity-service'
      ECR_REPOSITORY='tutornet/aws-demo/identity'
      APPROVED_DIGEST="${STAGING_APPROVED_IDENTITY_DIGEST:-}"
      ;;
    feed-service)
      DEPLOYMENT='feed-service'
      CONTAINER='feed-service'
      ECR_REPOSITORY='tutornet/aws-demo/feed'
      APPROVED_DIGEST="${STAGING_APPROVED_FEED_DIGEST:-}"
      ;;
    social-content-service)
      DEPLOYMENT='social-content-service'
      CONTAINER='social-content-service'
      ECR_REPOSITORY='tutornet/aws-demo/social-content'
      APPROVED_DIGEST="${STAGING_APPROVED_SOCIAL_CONTENT_DIGEST:-}"
      ;;
    profile-service)
      DEPLOYMENT='profile-service'
      CONTAINER='profile-service'
      ECR_REPOSITORY='tutornet/aws-demo/profile'
      APPROVED_DIGEST="${STAGING_APPROVED_PROFILE_DIGEST:-}"
      ;;
    skill-service)
      DEPLOYMENT='skill-service'
      CONTAINER='skill-service'
      ECR_REPOSITORY='tutornet/aws-demo/skill'
      APPROVED_DIGEST="${STAGING_APPROVED_SKILL_DIGEST:-}"
      ;;
    api-gateway)
      NAMESPACE='tutornet-gateway'
      DEPLOYMENT='api-gateway'
      CONTAINER='gateway'
      ECR_REPOSITORY='tutornet/aws-demo/api-gateway'
      APPROVED_DIGEST="${STAGING_APPROVED_API_GATEWAY_DIGEST:-}"
      ;;
    web)
      NAMESPACE='tutornet-gateway'
      DEPLOYMENT='web'
      CONTAINER='web'
      ECR_REPOSITORY='tutornet/aws-demo/web'
      APPROVED_DIGEST="${STAGING_APPROVED_WEB_DIGEST:-}"
      ;;
    *) fail 'service is outside the fixed staging allowlist' ;;
  esac

  IMAGE_REF="${ECR_REGISTRY}/${ECR_REPOSITORY}@${STAGING_IMAGE_DIGEST:-}"
}

validate_inputs() {
  [[ "${GITHUB_REF:-}" == 'refs/heads/dev' ]] || fail 'deployment dispatches are accepted only from dev'
  [[ "${STAGING_DEPLOYMENT_ENABLED:-}" == 'enable-staging-deploy' ]] || fail 'staging Environment deployment gate is not enabled'
  [[ "${STAGING_AWS_ROLE_ARN:-}" =~ ^arn:aws:iam::[0-9]{12}:role/[A-Za-z0-9+=,.@_/-]+$ ]] || fail 'STAGING_AWS_ROLE_ARN is missing or malformed'
  [[ "${STAGING_AWS_REGION:-}" =~ ^[a-z]{2}(-gov)?-[a-z]+-[0-9]+$ ]] || fail 'STAGING_AWS_REGION is missing or malformed'
  [[ "${STAGING_AWS_ACCOUNT_ID:-}" =~ ^[0-9]{12}$ ]] || fail 'STAGING_AWS_ACCOUNT_ID must be a 12-digit account ID'
  [[ "$STAGING_AWS_ACCOUNT_ID" == '316658061951' ]] || fail 'STAGING_AWS_ACCOUNT_ID does not match the reviewed staging ECR registry'
  [[ "$STAGING_AWS_REGION" == 'ap-southeast-2' ]] || fail 'STAGING_AWS_REGION does not match the reviewed staging ECR registry'
  [[ "${STAGING_AWS_ROLE_ARN}" == "arn:aws:iam::${STAGING_AWS_ACCOUNT_ID}:role/"* ]] || fail 'AWS role account does not match the allowed account ID'
  [[ "${STAGING_SSM_TARGET:-}" =~ ^i-[0-9a-f]{8,17}$ ]] || fail 'STAGING_SSM_TARGET must be an EC2 instance ID'
  [[ "${STAGING_IMAGE_DIGEST:-}" =~ ^sha256:[0-9a-f]{64}$ ]] || fail 'image_digest must be a sha256 digest'
  [[ "${APPROVED_DIGEST:-}" =~ ^sha256:[0-9a-f]{64}$ ]] || fail 'selected service has no valid approved digest in the staging Environment'
  [[ "${STAGING_IMAGE_DIGEST}" == "${APPROVED_DIGEST}" ]] || fail 'requested digest does not match the selected service approved digest'
  [[ -n "${STAGING_KUBECONFIG_B64:-}" ]] || fail 'STAGING_KUBECONFIG_B64 secret is required'
}

prepare_kubeconfig() {
  mkdir -p "$EVIDENCE_DIR"
  chmod 0700 "$EVIDENCE_DIR"
  umask 077
  printf '%s' "$STAGING_KUBECONFIG_B64" | base64 --decode > "$KUBECONFIG_PATH" || fail 'STAGING_KUBECONFIG_B64 is not valid base64'
  export KUBECONFIG="$KUBECONFIG_PATH"

  local server
  server="$(kubectl config view --minify -o jsonpath='{.clusters[0].cluster.server}')"
  [[ "$server" == "$LOCAL_API" ]] || fail 'kubeconfig must target only the SSM-forwarded loopback API endpoint'
}

write_metadata() {
  {
    printf 'source_sha=%s\n' "${GITHUB_SHA:-unknown}"
    printf 'run_id=%s\n' "${GITHUB_RUN_ID:-unknown}"
    printf 'service=%s\n' "$STAGING_SERVICE"
    printf 'namespace=%s\n' "$NAMESPACE"
    printf 'deployment=%s\n' "$DEPLOYMENT"
    printf 'image=%s\n' "$IMAGE_REF"
    printf 'started_utc=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  } > "$EVIDENCE_DIR/deployment.txt"
}

finish_deployment() {
  local status=$?
  trap - EXIT

  if [[ -n "$SSM_PID" ]]; then
    kill "$SSM_PID" 2>/dev/null || true
    wait "$SSM_PID" 2>/dev/null || true
  fi
  rm -f "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/staging-ssm.pid"
  rm -f "$KUBECONFIG_PATH"
  exit "$status"
}

preflight() {
  configure_service
  validate_inputs
  command -v python3 >/dev/null || fail 'Python 3 is not installed'
  command -v kubectl >/dev/null || fail 'kubectl is not installed'
  command -v aws >/dev/null || fail 'AWS CLI is not installed'
  command -v session-manager-plugin >/dev/null || fail 'Session Manager plugin is not installed'
  command -v docker >/dev/null || fail 'Docker is not installed'
  prepare_kubeconfig
  rm -f "$KUBECONFIG_PATH"
  unset KUBECONFIG
  write_metadata
  printf 'image_ref=%s\n' "$IMAGE_REF" >> "$GITHUB_OUTPUT"
}

deploy() {
  configure_service
  validate_inputs
  prepare_kubeconfig
  write_metadata
  trap finish_deployment EXIT

  local ssm_log="$EVIDENCE_DIR/ssm-session.log"
  aws ssm start-session \
    --region "$STAGING_AWS_REGION" \
    --target "$STAGING_SSM_TARGET" \
    --document-name AWS-StartPortForwardingSession \
    --parameters '{"portNumber":["6443"],"localPortNumber":["16443"]}' \
    > "$ssm_log" 2>&1 < /dev/null &
  SSM_PID=$!
  printf '%s\n' "$SSM_PID" > "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/staging-ssm.pid"
  printf 'ssm_target=%s\nlocal_api=%s\n' "$STAGING_SSM_TARGET" "$LOCAL_API" >> "$EVIDENCE_DIR/deployment.txt"

  local attempt tunnel_open=0
  for attempt in $(seq 1 60); do
    kill -0 "$SSM_PID" 2>/dev/null || fail 'SSM port-forward process exited before opening the tunnel'
    if timeout 1s bash -c '</dev/tcp/127.0.0.1/16443' 2>/dev/null; then
      tunnel_open=1
      break
    fi
    sleep 1
  done
  (( tunnel_open == 1 )) || fail 'SSM tunnel did not open within 60 seconds'

  kubectl --request-timeout=15s auth can-i get "deployment/$DEPLOYMENT" -n "$NAMESPACE" | grep -qx yes || fail 'Kubernetes identity lacks get permission on the selected staging Deployment'
  kubectl --request-timeout=15s auth can-i patch "deployment/$DEPLOYMENT" -n "$NAMESPACE" | grep -qx yes || fail 'Kubernetes identity lacks patch permission on the selected staging Deployment'

  PYTHONPATH="$(dirname "${BASH_SOURCE[0]}")" python3 -B - \
    "$NAMESPACE" "$DEPLOYMENT" "$CONTAINER" "$IMAGE_REF" "$EVIDENCE_DIR/deployment.txt" <<'PY'
import sys
from guarded_rollout import deploy

namespace, deployment, container, image, receipt = sys.argv[1:]
with open(receipt, "a", encoding="utf-8") as evidence:
    sys.exit(deploy(namespace, deployment, container, image, evidence))
PY
}

case "${1:-}" in
  preflight) preflight ;;
  deploy) deploy ;;
  *) fail 'usage: deploy-staging.sh {preflight|deploy}' ;;
esac
