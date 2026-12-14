#!/usr/bin/env bash
# DOS Overair Binding Browsers. Scan before the next distribution.
# Patch hits in Kate or BBEdit. This script does not edit files and does not update the kernel.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
echo "DOBB  Gravity $(sed -n 's/.*"version": "\([^"]*\)".*/\1/p' "$ROOT/version.json" | head -1)"
echo "tree  $ROOT"
echo "kernel was not read as a version source"
hits=0
scan() {
  local pattern="$1"
  local out
  out="$(grep -R -n -I -E --exclude-dir=dobb --exclude-dir=.git --exclude-dir=__pycache__ --exclude='*.pyc' "$pattern" \
    "$ROOT/GravityDesktop" "$ROOT/GravitySwitcher" "$ROOT/GravityServe" "$ROOT/Gravity-NLS" \
    || true)"
  if [[ -n "$out" ]]; then
    echo "$out"
    hits=1
  fi
}
scan '/home/nls([^a-zA-Z]|$)'
scan '/home/nlsrecords'
scan '7\.3\.6-17-omarchy'
scan 'sudo apt'
if [[ "$hits" -eq 0 ]]; then
  echo "clear"
  echo "Next distribution: open this tree in Kate or BBEdit, patch, then run dobb.sh again."
  exit 0
fi
echo "Patch the lines above in Kate or BBEdit, then run dobb.sh again before distribution."
exit 1
