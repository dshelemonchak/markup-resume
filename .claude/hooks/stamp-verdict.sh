#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
agent=$(jq -r '.agent_type // ""' <<<"$input")

case $agent in
  verifier | reviewer) ;;
  *) exit 0 ;;
esac

last_line() {
  jq -Rrs '[splits("\n") | gsub("[`*]"; "") | gsub("^\\s+|\\s+$"; "") | select(length > 0)] | last // ""'
}

verdict=$(jq -r '.last_assistant_message // ""' <<<"$input" | last_line)
transcript=$(jq -r '.agent_transcript_path // ""' <<<"$input")
if [[ $verdict != VERDICT:* && -f $transcript ]]; then
  # A subagent that hands back through a tool call carries its report in that call's input, not in text.
  verdict=$(jq -rs '
    [.[] | select(.type == "assistant")] | last // {} | .message.content // []
    | map(.text // .input.message // "") | join("\n")
  ' "$transcript" | last_line)
fi

cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
hooks=$(dirname "$0")
stamps=$("$hooks/stamp-dir.sh")

if [[ $verdict == 'VERDICT: PASS' ]]; then
  if [[ $agent == reviewer ]]; then
    "$hooks/diff-hash.sh" --committed >"$stamps/$agent"
  else
    "$hooks/diff-hash.sh" >"$stamps/$agent"
  fi
else
  rm -f "$stamps/$agent"
fi
