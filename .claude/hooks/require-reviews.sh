#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
source "$(dirname "$0")/command-patterns.sh"
if ! jq -r '.tool_input.command // ""' <<<"$input" | grep -Eq -e "$pr_create"; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
hooks=$(dirname "$0")
hash=$("$hooks/diff-hash.sh")
stamps=$("$hooks/stamp-dir.sh")

missing=''
for agent in reviewer architect; do
  stamp=$(cat "$stamps/$agent" 2>/dev/null || echo none)
  if [[ $stamp != "$hash" ]]; then
    missing="$missing $agent"
  fi
done

if [[ -n $missing ]]; then
  jq -n --arg missing "$missing" \
    '{hookSpecificOutput: {hookEventName: "PreToolUse", permissionDecision: "deny", permissionDecisionReason: ("gh pr create needs a VERDICT: PASS on the current diff from:" + $missing)}}'
fi
