#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FRONTEND_PORT="${FRONTEND_PORT:-5173}"

is_port_open() {
  local port="$1"
  if command -v lsof >/dev/null 2>&1; then
    lsof -nP -iTCP:"$port" -sTCP:LISTEN >/dev/null 2>&1
    return $?
  fi
  if command -v nc >/dev/null 2>&1; then
    nc -z localhost "$port" >/dev/null 2>&1
    return $?
  fi
  return 1
}

pick_free_port() {
  local start="$1"
  local max_tries="${2:-20}"
  local p="$start"
  local i=0
  while [[ $i -lt $max_tries ]]; do
    if ! is_port_open "$p"; then
      echo "$p"
      return 0
    fi
    p=$((p + 1))
    i=$((i + 1))
  done
  echo "$start"
  return 0
}

if ! command -v npm >/dev/null 2>&1; then
  echo "Missing command: npm" >&2
  exit 1
fi

if [[ ! -d "${ROOT_DIR}/frontend/node_modules" ]]; then
  (cd "${ROOT_DIR}/frontend" && npm install)
fi

cd "${ROOT_DIR}/frontend"
FRONTEND_PORT="$(pick_free_port "${FRONTEND_PORT}")"
exec npm run dev -- --port "${FRONTEND_PORT}"
