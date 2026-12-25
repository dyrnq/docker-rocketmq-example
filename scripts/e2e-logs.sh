#!/usr/bin/env bash
#
# Collects the logs of the e2e cluster, they are uploaded as an artifact of the
# workflow.
#
# Usage: scripts/e2e-logs.sh [target directory]

set -euo pipefail

script_dir="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=scripts/lib.sh
source "${script_dir}/lib.sh"

target="${1:-e2e-logs}"
root="$(cd "${script_dir}/.." && pwd)"

mkdir -p "${target}"

cd "${root}/compose"
export COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.yml:docker-compose.e2e.yml}"
export DOCKER_COMPOSE_CMD="${DOCKER_COMPOSE_CMD:-$(compose_cmd)}"

# the output of the containers
${DOCKER_COMPOSE_CMD} logs --no-color --timestamps > "${target}/compose.log" 2>&1 || true

# the log files the rocketmq processes write themselves
for log in persistent/*/logs/rocketmqlogs/*.log; do
    [ -f "${log}" ] || continue
    name=$(echo "${log}" | sed 's#persistent/##; s#/logs/rocketmqlogs/#-#; s#\.log$##')
    cp "${log}" "${target}/${name}.log" 2>/dev/null || true
done

# the reports of the test run
if [ -d "${root}/e2e/target/surefire-reports" ]; then
    mkdir -p "${target}/surefire-reports"
    cp "${root}/e2e/target/surefire-reports/"* "${target}/surefire-reports/" 2>/dev/null || true
fi

echo "the logs of the e2e run are in ${target}"
