#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
for tool in java javac docker git openssl; do
  command -v "$tool" >/dev/null || { echo "필수 도구를 설치하세요: $tool" >&2; exit 1; }
done
java_bin=java
if [[ -n "${JAVA_HOME:-}" ]]; then java_bin="$JAVA_HOME/bin/java"; fi
version=$("$java_bin" -XshowSettings:properties -version 2>&1 | awk '/java.specification.version =/ { print $3 }')
[[ "$version" == 21 ]] || { echo "JDK 21을 선택하세요." >&2; exit 1; }
docker compose version >/dev/null
docker info >/dev/null
if [[ ! -e .env ]]; then
  (umask 077; set -C; secret=$(openssl rand -hex 24); sed "s/^POSTGRES_PASSWORD=$/POSTGRES_PASSWORD=$secret/" .env.example > .env)
fi
docker compose up -d --wait
