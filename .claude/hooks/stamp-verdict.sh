#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
agent=$(jq -r '.agent_type // ""' <<<"$input")
verdict=$(jq -r '
  .last_assistant_message // ""
  | [splits("\n") | gsub("[`*]"; "") | gsub("^\\s+|\\s+$"; "") | select(length > 0)]
  | last // ""
' <<<"$input")

case $agent in
  verifier | reviewer | architect) ;;
  *) exit 0 ;;
esac

cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
hooks=$(dirname "$0")
stamps=$("$hooks/stamp-dir.sh")

if [[ $verdict == 'VERDICT: PASS' ]]; then
  "$hooks/diff-hash.sh" >"$stamps/$agent"
else
  rm -f "$stamps/$agent"
fi
