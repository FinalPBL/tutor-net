#!/usr/bin/env bash
set -euo pipefail
# Reviewed Linux x64 archive; do not execute the moving upstream installer.
version=1.76.0
sha256=439d359f0634a8e3155f5fbafeaab8c0af62475df82c5abdf595a2605e320959
destination="${1:?Usage: install-postman.sh DESTINATION}"
[[ "$(uname -s)" == Linux && "$(uname -m)" == x86_64 ]]
mkdir -p "$destination"
destination="$(cd "$destination" && pwd)"
archive="$(mktemp)"
trap 'rm -f "$archive"' EXIT
curl --fail --silent --show-error --location --connect-timeout 15 --max-time 180 --retry 3 \
  "https://dl-cli.pstmn.io/download/version/$version/linux64" -o "$archive"
printf '%s  %s\n' "$sha256" "$archive" | sha256sum --check --status
tar -xzf "$archive" -C "$destination"
mv "$destination/postman-cli" "$destination/postman"
chmod +x "$destination/postman"
[[ "$("$destination/postman" --version)" == "$version" ]]
if [[ -n "${GITHUB_PATH:-}" ]]; then printf '%s\n' "$destination" >> "$GITHUB_PATH"; fi
printf 'Postman %s installed in %s\n' "$version" "$destination"
