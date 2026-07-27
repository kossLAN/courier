#!/usr/bin/env bash

set -euo pipefail

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
compose=(docker compose --profile tools -f "$script_dir/docker-compose.yml")
server_url="http://127.0.0.1:18080"

wait_for_session() {
    local username="$1"
    local password="$2"
    local attempt
    for attempt in {1..60}; do
        if curl \
            --fail \
            --silent \
            --output /dev/null \
            --user "$username:$password" \
            "$server_url/.well-known/jmap"; then
            return
        fi
        sleep 1
    done
    echo "Stalwart did not expose a JMAP session at $server_url" >&2
    exit 1
}

STALWART_RECOVERY_MODE=1 "${compose[@]}" up -d --force-recreate stalwart
wait_for_session admin integration-admin-password
"${compose[@]}" run --rm stalwart-cli apply --file /work/bootstrap.ndjson

STALWART_RECOVERY_MODE=0 "${compose[@]}" up -d --force-recreate stalwart
wait_for_session organizer@android-mail.test integration-password

echo "Seeded Stalwart is ready at $server_url"
