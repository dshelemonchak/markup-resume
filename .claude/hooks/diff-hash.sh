#!/usr/bin/env bash
set -euo pipefail

base=$("$(dirname "$0")/merge-base.sh")

# --committed hashes only what a PR carries, so another session's uncommitted files in the shared checkout don't matter.
if [[ ${1:-} == --committed ]]; then
  if git diff --quiet "$base" HEAD; then
    exit 0
  fi
  git diff "$base" HEAD --binary | git hash-object --stdin
  exit 0
fi

untracked=$(git -c core.quotePath=false ls-files --others --exclude-standard)

if git diff --quiet "$base" && [[ -z $untracked ]]; then
  exit 0
fi

{
  git diff "$base" --binary
  printf '%s\n' "$untracked"
  if [[ -n $untracked ]]; then
    printf '%s\n' "$untracked" | git hash-object --stdin-paths
  fi
} | git hash-object --stdin
