#!/usr/bin/env bash
#
# Starts the cluster of compose/docker-compose.yml for an e2e run and waits
# until every broker is registered.
#
# The name servers are published on the host (see compose/docker-compose.e2e.yml),
# the brokers keep the address they detect inside the compose network.

set -euo pipefail

script_dir="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=scripts/lib.sh
source "${script_dir}/lib.sh"

cd "${script_dir}/../compose"

export COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.yml:docker-compose.e2e.yml}"
export DOCKER_COMPOSE_CMD="${DOCKER_COMPOSE_CMD:-$(compose_cmd)}"

BROKER_COUNT="${E2E_BROKER_COUNT:-3}"
READY_TIMEOUT="${E2E_READY_TIMEOUT:-300}"
NAMESRV="${E2E_NAMESRV_CONTAINER:-mqnamesrv1}"
PULL_RETRIES="${E2E_PULL_RETRIES:-3}"
PULL_RETRY_DELAY="${E2E_PULL_RETRY_DELAY:-15}"

# the compose command is a command line, it can carry more than one word
compose=()
read -r -a compose <<< "${DOCKER_COMPOSE_CMD}" || true

# the registry is not always available, a failed pull has to be retried
echo "pulling the images of the cluster ..."
attempt=1
while ! "${compose[@]}" pull --quiet; do
    if [ "${attempt}" -ge "${PULL_RETRIES}" ]; then
        echo "the images could not be pulled after ${PULL_RETRIES} attempts" >&2
        exit 1
    fi
    attempt=$((attempt + 1))
    echo "the pull failed, attempt ${attempt} of ${PULL_RETRIES} in ${PULL_RETRY_DELAY}s ..."
    sleep "${PULL_RETRY_DELAY}"
done

./launch.sh -d

cluster_list() {
    docker exec "$NAMESRV" mqadmin clusterList -n "${NAMESRV}:9876" 2>/dev/null || true
}

echo "waiting for the ${BROKER_COUNT} brokers to register ..."
deadline=$(( $(date +%s) + READY_TIMEOUT ))
while [ "$(date +%s)" -lt "${deadline}" ]; do
    registered=$(cluster_list | grep -c "^DefaultCluster" || true)
    if [ "${registered}" -eq "${BROKER_COUNT}" ]; then
        echo "the cluster is ready"
        cluster_list
        exit 0
    fi
    sleep 3
done

echo "the cluster did not become ready within ${READY_TIMEOUT}s" >&2
cluster_list >&2
exit 1
