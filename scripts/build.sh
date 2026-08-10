#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

if ! command -v mvn >/dev/null 2>&1; then
  echo "[ERROR] mvn not found. Install Maven or use ./mvnw." >&2
  exit 1
fi

echo "Building netty-socks5-proxy-1.0.0..."
mvn -q -DskipTests package
echo "OK: target/netty-socks5-proxy-1.0.0.jar"
