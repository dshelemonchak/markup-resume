#!/usr/bin/env bash
set -euo pipefail

hooks=$(cd "$(dirname "$0")" && pwd)
failures=0

decision_of() {
  local output
  output=$("$hooks/$1" <<<"$2")
  if [[ -z $output ]]; then
    echo none
  else
    jq -r '.hookSpecificOutput.permissionDecision // .decision' <<<"$output"
  fi
}

expect() {
  local name=$1 wanted=$2 script=$3 input=$4 got
  got=$(decision_of "$script" "$input")
  if [[ $got == "$wanted" ]]; then
    echo "ok   $name"
  else
    echo "FAIL $name: wanted $wanted, got $got"
    failures=$((failures + 1))
  fi
}

tool() {
  jq -cn --arg agent "$1" --arg tool "$2" --argjson input "$3" '{agent_type: $agent, tool_name: $tool, tool_input: $input}'
}

bash_call() {
  tool "$1" Bash "$(jq -cn --arg command "$2" '{command: $command}')"
}

repo=$(mktemp -d)
trap 'rm -rf "$repo"' EXIT
export CLAUDE_PROJECT_DIR=$repo
git -C "$repo" init -q
git -C "$repo" -c user.name=t -c user.email=t@t commit -q --allow-empty -m base
git -C "$repo" update-ref refs/remotes/origin/main HEAD

says() {
  "$hooks/grant-from-prompt.sh" <<<"$(jq -cn --arg prompt "$1" '{prompt: $prompt}')"
}

says 'покажи diff'
expect 'main session commit is denied' deny tool-owner.sh "$(bash_call '' 'git commit -m x')"
expect 'git-ops commit without the word is denied' deny tool-owner.sh "$(bash_call git-ops 'git commit -m x')"
says 'Закоммить'
expect 'git-ops commit after "закоммить" is allowed' allow tool-owner.sh "$(bash_call git-ops 'git commit -m x')"
expect 'git-ops push after "закоммить" is denied' deny tool-owner.sh "$(bash_call git-ops 'git push')"
expect 'main session commit after "закоммить" is still denied' deny tool-owner.sh "$(bash_call '' 'git commit -m x')"
says $'Another Claude session sent a message:\n<agent-message from="x">nothing</agent-message>'
expect 'an agent message keeps the grant' allow tool-owner.sh "$(bash_call git-ops 'git commit -m x')"
says 'Комить и сделай ПР'
expect 'git-ops merge after "ПР" is allowed' allow tool-owner.sh "$(bash_call git-ops 'git fetch && git merge origin/main')"
expect 'git-ops push after "ПР" is allowed' allow tool-owner.sh "$(bash_call git-ops 'git push -u origin x')"
expect 'git-ops gh pr create after "ПР" is allowed' allow tool-owner.sh "$(bash_call git-ops 'gh pr create --base main')"
says 'не коммить пока, сделай ПР позже'
expect 'git-ops commit after a "не коммить" is denied' deny tool-owner.sh "$(bash_call git-ops 'git commit -m x')"
says 'посмотри код'
expect 'the next message drops the grant' deny tool-owner.sh "$(bash_call git-ops 'gh pr create --base main')"
expect 'writing a stamp from Bash is denied' deny tool-owner.sh \
  "$(bash_call git-ops 'echo x > .git/claude-stamps/reviewer')"
expect 'writing a stamp with Write is denied' deny tool-owner.sh \
  "$(tool '' Write '{"file_path":"/r/.git/claude-stamps/grant","content":"pr"}')"
expect 'chained git -C push is denied' deny tool-owner.sh "$(bash_call '' 'cd a && git -C b push origin x')"
expect 'env-prefixed commit is denied' deny tool-owner.sh "$(bash_call reviewer 'GIT_EDITOR=true git commit')"
expect 'git log mentioning commit passes' none tool-owner.sh "$(bash_call '' 'git log --grep commit --oneline')"
expect 'git status passes' none tool-owner.sh "$(bash_call '' 'git status --short')"
expect 'main session gh pr create is denied' deny tool-owner.sh "$(bash_call '' 'gh pr create --base main')"
expect 'gh pr view passes' none tool-owner.sh "$(bash_call '' 'gh pr view 12')"
expect 'infra-runbook Bash asks' ask tool-owner.sh "$(bash_call infra-runbook 'terraform plan')"
expect 'WebFetch outside docs-researcher is denied' deny tool-owner.sh "$(tool '' WebFetch '{"url":"https://x"}')"
expect 'docs-researcher WebSearch passes' none tool-owner.sh "$(tool docs-researcher WebSearch '{"query":"x"}')"
expect 'main session reading a PNG is denied' deny tool-owner.sh "$(tool '' Read '{"file_path":"/a/shot.PNG"}')"
expect 'media-reader reading a JPEG passes' none tool-owner.sh "$(tool media-reader Read '{"file_path":"/a/b.jpeg"}')"
expect 'reading code passes' none tool-owner.sh "$(tool '' Read '{"file_path":"/a/b.ts"}')"
expect 'browser screenshot outside verifier is denied' deny tool-owner.sh \
  "$(tool web-implementer mcp__Claude_Browser__computer '{"action":"screenshot"}')"
expect 'verifier browser zoom passes' none tool-owner.sh "$(tool verifier mcp__Claude_Browser__computer '{"action":"zoom"}')"
expect 'browser click passes' none tool-owner.sh "$(tool '' mcp__Claude_Browser__computer '{"action":"left_click"}')"
expect 'batched screenshot is denied' deny tool-owner.sh \
  "$(tool '' mcp__claude-in-chrome__browser_batch '{"actions":[{"name":"navigate","input":{}},{"name":"computer","input":{"action":"screenshot"}}]}')"
expect 'computer-use screenshot tool is denied' deny tool-owner.sh "$(tool '' mcp__computer-use__app_screenshot '{}')"
expect 'simulator screenshot is denied' deny tool-owner.sh \
  "$(tool '' mcp__Claude_Code_iOS_Simulator__control '{"action":"screenshot"}')"
expect 'canvas publish outside designer is denied' deny tool-owner.sh \
  "$(tool '' mcp__claude-artifacts__publish_version '{}')"
expect 'designer canvas edit passes' none tool-owner.sh "$(tool designer mcp__claude-artifacts__edit_version '{}')"
expect 'DesignSync outside designer is denied' deny tool-owner.sh "$(tool '' DesignSync '{}')"

subagent_stop() {
  jq -cn --arg agent "$1" --arg message "$2" '{agent_type: $agent, last_assistant_message: $message}'
}

stamp() {
  "$hooks/stamp-verdict.sh" <<<"$(subagent_stop "$1" "$2")"
}

stop='{"stop_hook_active":false}'
pr='{"tool_name":"Bash","tool_input":{"command":"gh pr create"}}'

expect 'Stop passes on an empty diff' none require-verifier.sh "$stop"
echo change >"$repo/AGENTS.md"
expect 'Stop passes a diff outside packages and server' none require-verifier.sh "$stop"
expect 'PR without code changes needs no review' none require-reviews.sh "$pr"
mkdir "$repo/packages"
echo change >"$repo/packages/new.txt"
expect 'Stop blocks an unverified diff' block require-verifier.sh "$stop"
expect 'Stop lets go when stop_hook_active' none require-verifier.sh '{"stop_hook_active":true}'
stamp verifier $'Checked.\nVERDICT: FAIL'
expect 'verifier FAIL writes no stamp' block require-verifier.sh "$stop"
stamp verifier $'End with VERDICT: PASS when fine.\nVERDICT: FAIL'
expect 'a quoted PASS above a FAIL writes no stamp' block require-verifier.sh "$stop"
stamp verifier $'All good.\n\n`VERDICT: PASS`\n'
expect 'verifier PASS lets Stop through' none require-verifier.sh "$stop"
stamp security-reviewer $'VERDICT: PASS'
expect 'other agents write no stamp' none require-verifier.sh "$stop"
echo more >>"$repo/packages/new.txt"
expect 'a later change needs the verifier again' block require-verifier.sh "$stop"
git -C "$repo" add AGENTS.md packages/new.txt
git -C "$repo" -c user.name=t -c user.email=t@t commit -q -m work
stamp verifier 'VERDICT: PASS'
expect 'committing keeps the diff stamp valid' none require-verifier.sh "$stop"

expect 'a loop without gh pr create skips the PR check' none require-reviews.sh \
  "$(bash_call '' 'for f in a b; do git status; done')"
expect 'PR is denied without a reviewer stamp' deny require-reviews.sh "$pr"
stamp architect 'VERDICT: PASS'
expect 'an architect PASS does not open the PR' deny require-reviews.sh "$pr"
stamp reviewer 'VERDICT: PASS'
expect 'PR passes with the reviewer stamp' none require-reviews.sh "$pr"
echo edit >"$repo/other.txt"
expect 'PR is denied after the diff changes' deny require-reviews.sh "$pr"

if [[ $failures -gt 0 ]]; then
  echo "$failures failed"
  exit 1
fi
echo 'all passed'
