#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
source "$(dirname "$0")/command-patterns.sh"
command=$(jq -r '.tool_input.command // ""' <<<"$input")
if ! grep -Eq -e "$pr_create" <<<"$command"; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
hooks=$(dirname "$0")
if ! "$hooks/touches-code.sh"; then
  exit 0
fi

stamp=$(cat "$("$hooks/stamp-dir.sh")/reviewer" 2>/dev/null || echo none)
if [[ $stamp != "$("$hooks/diff-hash.sh" --committed)" ]]; then
  jq -n '{hookSpecificOutput: {hookEventName: "PreToolUse", permissionDecision: "deny", permissionDecisionReason: "gh pr create needs a reviewer VERDICT: PASS on the current diff."}}'
fi
