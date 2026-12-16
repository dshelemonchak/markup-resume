#!/usr/bin/env bash
set -euo pipefail

base=$("$(dirname "$0")/merge-base.sh")
{
  git diff --name-only "$base"
  git ls-files --others --exclude-standard
} | grep -E '^(packages|server)/' | grep -Ev '\.md$' >/dev/null
