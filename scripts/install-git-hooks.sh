#!/usr/bin/env bash
# Use the repository-owned hooks for this checkout only.
set -euo pipefail

git config core.hooksPath .githooks
echo "Enabled repository Git hooks from .githooks/."
