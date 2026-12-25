#!/usr/bin/env bash
#
# Stops the cluster that has been started by scripts/e2e-up.sh.

set -euo pipefail

script_dir="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=scripts/lib.sh
source "${script_dir}/lib.sh"

cd "${script_dir}/../compose"

export COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.yml:docker-compose.e2e.yml}"
export DOCKER_COMPOSE_CMD="${DOCKER_COMPOSE_CMD:-$(compose_cmd)}"

${DOCKER_COMPOSE_CMD} down --remove-orphans
