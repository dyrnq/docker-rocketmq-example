#!/usr/bin/env bash
#
# Helpers shared by the e2e scripts.

# The compose command to use. "docker compose" (the plugin of compose v2) is
# preferred, the legacy "docker-compose" binary is only used as a fallback.
# DOCKER_COMPOSE_CMD overrides the detection.
compose_cmd() {
    if [ -n "${DOCKER_COMPOSE_CMD:-}" ]; then
        printf '%s' "${DOCKER_COMPOSE_CMD}"
    elif docker compose version >/dev/null 2>&1; then
        printf '%s' "docker compose"
    elif command -v docker-compose >/dev/null 2>&1; then
        printf '%s' "docker-compose"
    else
        echo "docker compose is not installed" >&2
        return 1
    fi
}
