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
  jq -cn --arg agent "$1" --arg tool "$2" --argjson input "$3" --arg session "${SESSION:-s1}" \
    '{session_id: $session, agent_type: $agent, tool_name: $tool, tool_input: $input}'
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
  "$hooks/grant-from-prompt.sh" <<<"$(jq -cn --arg prompt "$1" --arg session "${SESSION:-s1}" \
    '{session_id: $session, prompt: $prompt}')"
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
says $'<side-sessions-event>\nfix-x: nothing committed, do not commit yet\n</side-sessions-event>'
expect 'a side-session event keeps the grant' allow tool-owner.sh "$(bash_call git-ops 'git commit -m x')"
SESSION=s2 says 'не коммить пока'
expect "another session's \"не коммить\" keeps this session's grant" allow tool-owner.sh \
  "$(bash_call git-ops 'git commit -m x')"
SESSION=s2 "$hooks/consume-grant.sh" <<<"$(SESSION=s2 bash_call git-ops 'git commit -m y')"
expect "another session's commit keeps this session's grant" allow tool-owner.sh \
  "$(bash_call git-ops 'git commit -m x')"
expect "another session's git-ops has no grant" deny tool-owner.sh "$(SESSION=s2 bash_call git-ops 'git commit -m x')"
says 'Комить и сделай ПР'
expect 'git-ops merge after "ПР" is allowed' allow tool-owner.sh "$(bash_call git-ops 'git fetch && git merge origin/main')"
expect 'git-ops push after "ПР" is allowed' allow tool-owner.sh "$(bash_call git-ops 'git push -u origin x')"
expect 'git-ops gh pr create after "ПР" is allowed' allow tool-owner.sh "$(bash_call git-ops 'gh pr create --base main')"
says 'не коммить пока, сделай ПР позже'
expect 'git-ops commit after a "не коммить" is denied' deny tool-owner.sh "$(bash_call git-ops 'git commit -m x')"
says 'посмотри код'
expect 'a message without git words keeps a revoked grant empty' deny tool-owner.sh \
  "$(bash_call git-ops 'gh pr create --base main')"
says 'сделай ПР'
says 'там ещё один чат правит AGENTS.md'
expect 'a message without git words keeps the PR grant' allow tool-owner.sh \
  "$(bash_call git-ops 'gh pr create --base main')"
consume() {
  "$hooks/consume-grant.sh" <<<"$(bash_call git-ops "$1")"
}
consume 'git push -u origin x'
expect 'a push inside a PR grant keeps it' allow tool-owner.sh "$(bash_call git-ops 'gh pr create --base main')"
consume 'gh pr create --base main'
expect 'gh pr create uses the grant up' deny tool-owner.sh "$(bash_call git-ops 'git push')"
says 'закоммить'
consume 'git commit -m x'
expect 'a commit uses a commit grant up' deny tool-owner.sh "$(bash_call git-ops 'git commit -m y')"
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

commit=$(bash_call git-ops 'git commit -m x')
pr='{"tool_name":"Bash","tool_input":{"command":"gh pr create"}}'

expect 'commit passes on an empty diff' none require-verifier.sh "$commit"
echo change >"$repo/AGENTS.md"
expect 'commit passes a diff outside packages and server' none require-verifier.sh "$commit"
expect 'PR without code changes needs no review' none require-reviews.sh "$pr"
mkdir "$repo/packages"
echo change >"$repo/packages/new.txt"
expect 'commit is denied on an unverified diff' deny require-verifier.sh "$commit"
stamp verifier $'Checked.\nVERDICT: FAIL'
expect 'verifier FAIL writes no stamp' deny require-verifier.sh "$commit"
stamp verifier $'End with VERDICT: PASS when fine.\nVERDICT: FAIL'
expect 'a quoted PASS above a FAIL writes no stamp' deny require-verifier.sh "$commit"
transcript=$(mktemp)
jq -cn '{type: "assistant", message: {content: [{type: "tool_use", name: "SubagentHandback", input: {message: "Checked.\nVERDICT: PASS"}}]}}' >"$transcript"
"$hooks/stamp-verdict.sh" <<<"$(jq -cn --arg t "$transcript" '{agent_type: "verifier", last_assistant_message: "", agent_transcript_path: $t}')"
expect 'a PASS handed back through SubagentHandback stamps' none require-verifier.sh "$commit"
expect 'git status is never gated' none require-verifier.sh "$(bash_call '' 'git status')"
stamp verifier $'All good.\n\n`VERDICT: PASS`\n'
expect 'verifier PASS lets the commit through' none require-verifier.sh "$commit"
stamp security-reviewer $'VERDICT: PASS'
expect 'other agents write no stamp' none require-verifier.sh "$commit"
echo more >>"$repo/packages/new.txt"
expect 'a later change needs the verifier again' deny require-verifier.sh "$commit"
git -C "$repo" add AGENTS.md packages/new.txt
git -C "$repo" -c user.name=t -c user.email=t@t commit -q -m work
stamp verifier 'VERDICT: PASS'
expect 'committing keeps the diff stamp valid' none require-verifier.sh "$commit"

expect 'a loop without gh pr create skips the PR check' none require-reviews.sh \
  "$(bash_call '' 'for f in a b; do git status; done')"
expect 'PR is denied without a reviewer stamp' deny require-reviews.sh "$pr"
stamp architect 'VERDICT: PASS'
expect 'an architect PASS does not open the PR' deny require-reviews.sh "$pr"
stamp reviewer 'VERDICT: PASS'
expect 'PR passes with the reviewer stamp' none require-reviews.sh "$pr"
echo edit >"$repo/packages/other.txt"
expect 'uncommitted files keep the reviewer stamp' none require-reviews.sh "$pr"
git -C "$repo" add packages/other.txt
git -C "$repo" -c user.name=t -c user.email=t@t commit -q -m more
expect 'PR is denied after a new commit' deny require-reviews.sh "$pr"

if [[ $failures -gt 0 ]]; then
  echo "$failures failed"
  exit 1
fi
echo 'all passed'
