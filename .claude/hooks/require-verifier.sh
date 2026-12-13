#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
if [[ $(jq -r '.stop_hook_active // false' <<<"$input") == true ]]; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
hooks=$(dirname "$0")
if ! "$hooks/touches-code.sh"; then
  exit 0
fi

hash=$("$hooks/diff-hash.sh")
stamp=$(cat "$("$hooks/stamp-dir.sh")/verifier" 2>/dev/null || echo none)
if [[ $stamp != "$hash" ]]; then
  jq -n '{decision: "block", reason: "The diff changed since verifier last passed. Run the verifier agent on the current diff before ending the turn."}'
fi
