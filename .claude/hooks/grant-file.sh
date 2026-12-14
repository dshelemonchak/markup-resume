#!/usr/bin/env bash
set -euo pipefail

session=$(jq -r '.session_id // "" | gsub("[^A-Za-z0-9-]"; "")' <<<"$1")
printf '%s/grant-%s\n' "$("$(dirname "$0")/stamp-dir.sh")" "${session:-none}"
