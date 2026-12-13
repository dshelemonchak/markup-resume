#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
if jq -e '.prompt // "" | test("<agent-message|<task-notification|SYSTEM NOTIFICATION")' <<<"$input" >/dev/null; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
stamps=$("$(dirname "$0")/stamp-dir.sh")

jq -r '
  (.prompt // "") as $prompt
  | def says(pattern): $prompt | test(pattern; "i");
  if says("(не|don.?t|do not)\\s+(за)?(ком+ит|commit|пуш|push|мерж|merge|пр\\b|pr\\b)") then empty
  else
    (if says("\\b(pr|пр|pull request|пул+ реквест)\\b") then ["commit", "merge", "push", "pr"] else [] end)
    + (if says("ком+ит|commit") then ["commit"] else [] end)
    + (if says("пуш|push") then ["push"] else [] end)
    + (if says("мерж|merge") then ["merge"] else [] end)
    | unique | .[]
  end
' <<<"$input" >"$stamps/grant"
