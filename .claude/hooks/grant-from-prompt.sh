#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
if jq -e '.prompt // "" | test("<agent-message|<cross-session-message|<side-sessions-event|<task-notification|SYSTEM NOTIFICATION")' <<<"$input" >/dev/null; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
grant=$("$(dirname "$0")/grant-file.sh" "$input")

decision=$(jq -r '
  (.prompt // "") as $prompt
  | def says(pattern): $prompt | test(pattern; "i");
  if says("(не|don.?t|do not)\\s+(за)?(ком+ит|commit|пуш|push|мерж|merge|пр\\b|pr\\b)") then "revoke"
  else
    (if says("\\b(pr|пр|pull request|пул+ реквест)\\b") then ["commit", "merge", "push", "pr"] else [] end)
    + (if says("ком+ит|commit") then ["commit"] else [] end)
    + (if says("пуш|push") then ["push"] else [] end)
    + (if says("мерж|merge") then ["merge"] else [] end)
    | unique | join("\n")
  end
' <<<"$input")

# A message that names no git operation keeps the grant until the operation runs (consume-grant.sh).
if [[ $decision == revoke ]]; then
  : >"$grant"
elif [[ -n $decision ]]; then
  printf '%s\n' "$decision" >"$grant"
fi
