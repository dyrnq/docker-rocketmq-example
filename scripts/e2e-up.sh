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
