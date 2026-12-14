#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
source "$(dirname "$0")/command-patterns.sh"
command=$(jq -r '.tool_input.command // ""' <<<"$input")
if ! grep -Eq -e "$(git_subcommand commit)" <<<"$command"; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
hooks=$(dirname "$0")
if ! "$hooks/touches-code.sh"; then
  exit 0
fi

stamp=$(cat "$("$hooks/stamp-dir.sh")/verifier" 2>/dev/null || echo none)
if [[ $stamp != "$("$hooks/diff-hash.sh")" ]]; then
  jq -n '{hookSpecificOutput: {hookEventName: "PreToolUse", permissionDecision: "deny", permissionDecisionReason: "git commit needs a verifier VERDICT: PASS on the current diff."}}'
fi
