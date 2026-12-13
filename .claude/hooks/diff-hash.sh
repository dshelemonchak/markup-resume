#!/usr/bin/env bash
set -euo pipefail

base=$("$(dirname "$0")/merge-base.sh")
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
