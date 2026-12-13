#!/usr/bin/env bash
set -euo pipefail

input=$(cat)
agent=$(jq -r '.agent_type // ""' <<<"$input")
tool=$(jq -r '.tool_name // ""' <<<"$input")

decide() {
  jq -n --arg decision "$1" --arg reason "$2" \
    '{hookSpecificOutput: {hookEventName: "PreToolUse", permissionDecision: $decision, permissionDecisionReason: $reason}}'
  exit 0
}

require_owner() {
  local what=$1
  shift
  local owner
  for owner in "$@"; do
    if [[ $agent == "$owner" ]]; then
      return 0
    fi
  done
  decide deny "$what is reserved for the $* agent; run it through that agent."
}

source "$(dirname "$0")/command-patterns.sh"

if [[ $tool == Bash ]]; then
  command=$(jq -r '.tool_input.command // ""' <<<"$input")
  if grep -Eq -e "$git_write" -e "$pr_create" <<<"$command"; then
    if [[ $agent == git-ops ]]; then
      decide ask "git-ops wants to run: $command"
    fi
    decide deny "git commit, git push and gh pr create are reserved for the git-ops agent, on the developer's word."
  fi
  if [[ $agent == infra-runbook ]]; then
    decide ask "infra-runbook wants to run: $command"
  fi
  exit 0
fi

case $tool in
  WebFetch | WebSearch)
    require_owner "Web access" docs-researcher
    ;;
  Read)
    if jq -e '.tool_input.file_path // "" | test("\\.(png|jpe?g|gif|webp)$"; "i")' <<<"$input" >/dev/null; then
      require_owner "Opening images" media-reader verifier
    fi
    ;;
  mcp__claude-artifacts__publish_version | mcp__claude-artifacts__edit_version | \
    mcp__claude-artifacts__publish_files | mcp__claude-artifacts__create_from_type | DesignSync)
    require_owner "Editing the design canvas" designer
    ;;
  mcp__*)
    if jq -e '
      def image_action: (.action? // "") | test("^(screenshot|zoom)$");
      (.tool_name | test("(screenshot|zoom)$"; "i"))
      or (.tool_input | image_action)
      or ([.tool_input.actions[]? | image_action or ((.name? // "") | test("(screenshot|zoom)$"; "i")) or (.input | image_action)] | any)
    ' <<<"$input" >/dev/null; then
      require_owner "Screenshots" media-reader verifier
    fi
    ;;
esac
