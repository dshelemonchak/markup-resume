#!/usr/bin/env bash
set -euo pipefail

dir="$(git rev-parse --absolute-git-dir)/claude-stamps"
mkdir -p "$dir"
printf '%s\n' "$dir"
