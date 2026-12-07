#!/usr/bin/env bash
# Fails unless gradle-wrapper.properties pins distributionSha256Sum and it matches the checksum
# gradle.org publishes for distributionUrl (#67). The wrapper checks the pin only when it downloads
# a distribution, and CI restores distributions from its cache, so a wrong pin would otherwise
# pass unnoticed until a cold build.
#
# Usage: scripts/check-wrapper-checksum.sh   (from the repository root; needs curl and network)
set -euo pipefail

props="gradle/wrapper/gradle-wrapper.properties"
value() { sed -n "s/^$1=//p" "$props" | sed 's/\\:/:/g'; }

url="$(value distributionUrl)"
pinned="$(value distributionSha256Sum)"
[[ -n "$url" ]] || { echo "FAIL: no distributionUrl in $props" >&2; exit 1; }
[[ -n "$pinned" ]] || { echo "FAIL: $props has no distributionSha256Sum" >&2; exit 1; }

published="$(curl -fsSL "$url.sha256" | tr -d '[:space:]')"
[[ "$published" =~ ^[0-9a-f]{64}$ ]] || { echo "FAIL: no checksum at $url.sha256 (got '$published')" >&2; exit 1; }

if [[ "$pinned" != "$published" ]]; then
  echo "FAIL: $props pins $pinned, but gradle.org publishes $published for $url" >&2
  exit 1
fi
echo "OK: $url matches the pinned SHA-256 $pinned"
