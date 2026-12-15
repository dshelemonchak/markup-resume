#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
source "$(dirname "$0")/command-patterns.sh"
command=$(jq -r '.tool_input.command // ""' <<<"$input")

cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
grant=$("$(dirname "$0")/grant-file.sh" "$input")
if [[ ! -s $grant ]]; then
  exit 0
fi

if grep -Eq -e "$pr_create" <<<"$command"; then
  : >"$grant"
  exit 0
fi
if grep -qx pr "$grant"; then
  exit 0
fi

for operation in commit merge push; do
  if grep -Eq -e "$(git_subcommand "$operation")" <<<"$command"; then
    grep -vx "$operation" "$grant" >"$grant.next" || true
    mv "$grant.next" "$grant"
  fi
done
