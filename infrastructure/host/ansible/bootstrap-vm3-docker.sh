#!/usr/bin/env bash
set -euo pipefail

. /etc/os-release
if [ "$ID" != "ubuntu" ]; then
  echo "ERROR: Ubuntu is required"
  exit 1
fi

if command -v docker >/dev/null 2>&1; then
  echo "Docker already exists; inspect before modifying"
  docker --version
  docker compose version
  exit 0
fi

echo "Installing Docker from official Ubuntu repository"

apt-get update
apt-get install -y ca-certificates curl

install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg \
  -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc

cat > /etc/apt/sources.list.d/docker.sources <<EOF
Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: ${UBUNTU_CODENAME:-$VERSION_CODENAME}
Components: stable
Architectures: $(dpkg --print-architecture)
Signed-By: /etc/apt/keyrings/docker.asc
EOF

apt-get update
apt-get install -y \
  docker-ce docker-ce-cli containerd.io \
  docker-buildx-plugin docker-compose-plugin

systemctl enable --now docker

docker --version
docker compose version
systemctl is-active docker