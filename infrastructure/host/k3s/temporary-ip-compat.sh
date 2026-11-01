#!/usr/bin/env bash
set -euo pipefail

OLD_IP="192.168.1.10"
NEW_IP="192.168.255.130"

if ! ip -4 addr show dev ens33 | grep -Fq "$NEW_IP/24"; then
  echo "ERROR: VM2 does not have expected private IP"
  exit 1
fi

echo "===== BEFORE: K3S RESTART CAUSE ====="
journalctl -u k3s --since "-5 min" --no-pager |
  grep -Ei "fatal|panic|Main process exited|Failed with result|timed out" |
  tail -n 25 || true

echo "===== TEMPORARY LOOPBACK COMPATIBILITY ====="
if ! ip -4 addr show dev lo | grep -Fq "$OLD_IP/32"; then
  ip address add "$OLD_IP/32" dev lo
fi

ip -4 route get "$OLD_IP"

echo "===== WAIT FOR CONTROL PLANE ====="
sleep 20

systemctl show k3s \
  -p ActiveState -p SubState -p MainPID -p NRestarts

echo "===== AUTHENTICATED READINESS ====="
k3s kubectl --request-timeout=10s \
  get --raw='/readyz?verbose' 2>&1 | tail -n 40 || true

echo "===== NODE ADDRESS ====="
k3s kubectl --request-timeout=10s \
  get nodes -o wide 2>&1 || true

echo "===== API ENDPOINTS ====="
k3s kubectl --request-timeout=10s \
  -n default get endpointslices \
  -l kubernetes.io/service-name=kubernetes \
  -o wide 2>&1 || true
