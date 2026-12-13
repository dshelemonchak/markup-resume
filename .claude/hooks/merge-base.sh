#!/usr/bin/env bash
set -euo pipefail

git merge-base origin/main HEAD 2>/dev/null || git rev-parse HEAD
