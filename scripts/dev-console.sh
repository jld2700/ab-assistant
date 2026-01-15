#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKEND_PORT="${BACKEND_PORT:-8080}"
FRONTEND_PORT="${FRONTEND_PORT:-5173}"

require_cmd() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Missing command: $1" >&2
    exit 1
  fi
}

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

echo "[dev] root: $ROOT_DIR"

require_cmd bash
require_cmd java
require_cmd npm

BACKEND_PID=""
FRONTEND_PID=""

cleanup() {
  echo ""
  echo "[dev] stopping..."
  if [[ -n "${FRONTEND_PID}" ]]; then
    kill "${FRONTEND_PID}" >/dev/null 2>&1 || true
  fi
  if [[ -n "${BACKEND_PID}" ]]; then
    kill "${BACKEND_PID}" >/dev/null 2>&1 || true
  fi
}
trap cleanup EXIT INT TERM

if is_port_open "${BACKEND_PORT}"; then
  echo "[dev] backend already running on :${BACKEND_PORT}"
else
  echo "[dev] starting backend on :${BACKEND_PORT} (Spring Boot)"
  (cd "${ROOT_DIR}" && ./mvnw -q spring-boot:run) &
  BACKEND_PID="$!"
fi

echo "[dev] ensuring frontend deps"
if [[ ! -d "${ROOT_DIR}/frontend/node_modules" ]]; then
  (cd "${ROOT_DIR}/frontend" && npm install)
fi

FRONTEND_PORT="$(pick_free_port "${FRONTEND_PORT}")"
echo "[dev] starting frontend on :${FRONTEND_PORT} (Vite)"
(cd "${ROOT_DIR}/frontend" && npm run dev -- --port "${FRONTEND_PORT}") &
FRONTEND_PID="$!"

echo ""
echo "[dev] UI:       http://localhost:${FRONTEND_PORT}/sessions"
echo "[dev] Backend:  http://localhost:${BACKEND_PORT}"
echo "[dev] Debug UI: http://localhost:${BACKEND_PORT}/debug/sessions"
echo ""
echo "[dev] Press Ctrl+C to stop."

wait
