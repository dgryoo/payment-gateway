#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  git diff --check
  git diff --cached --check
  if [[ -n "${DIFF_BASE:-}" ]]; then git diff --check "$DIFF_BASE" HEAD; fi
else
  echo "Git 작업 트리가 없어 Git diff 검사를 생략합니다." >&2
fi
exec ./gradlew build --continue
