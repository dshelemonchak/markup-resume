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

if jq -e '.tool_input | [.command, .file_path, .notebook_path] | map(. // "") | any(contains("claude-stamps"))' \
  <<<"$input" >/dev/null; then
  decide deny "Review stamps and commit grants are written only by the hooks."
fi

if [[ $tool == Bash ]]; then
  command=$(jq -r '.tool_input.command // ""' <<<"$input")
  wanted=''
  for operation in commit merge push; do
    if grep -Eq -e "$(git_subcommand "$operation")" <<<"$command"; then
      wanted="$wanted $operation"
    fi
  done
  if grep -Eq -e "$pr_create" <<<"$command"; then
    wanted="$wanted pr"
  fi
  if [[ -n $wanted ]]; then
    if [[ $agent != git-ops ]]; then
      decide deny "git commit, merge, push and gh pr create are reserved for the git-ops agent."
    fi
    cd "${CLAUDE_PROJECT_DIR:-$(jq -r '.cwd' <<<"$input")}"
    granted=$(cat "$("$(dirname "$0")/grant-file.sh" "$input")" 2>/dev/null || true)
    for operation in $wanted; do
      if ! grep -qx "$operation" <<<"$granted"; then
        decide deny "The developer's last message did not ask for $operation."
      fi
    done
    decide allow "The developer's last message asked for:$wanted"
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
