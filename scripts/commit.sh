#!/usr/bin/env bash
# Stages everything, refuses to commit when a secret is found, then commits and pushes.
set -euo pipefail
cd "$(dirname "$0")/.."
git add -A
root="$(pwd -W 2>/dev/null || pwd)"
MSYS_NO_PATHCONV=1 docker run --rm -v "$root:/repo" ghcr.io/gitleaks/gitleaks:v8.30.1 git /repo --staged --no-banner --redact
git commit -q -m "$1" -m "Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>"
git push -q
git log --oneline -1
