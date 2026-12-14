#!/usr/bin/env bash
# Userspace check for a new machine. Does not install packages and does not update the kernel.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
fail=0
need() {
  if command -v "$1" >/dev/null; then
    echo "  ok  $1 → $(command -v "$1")"
  else
    echo "  missing  $1"
    fail=1
  fi
}
echo "Gravity v1.2.1 slate check"
echo "program $ROOT"
need java
need javac
need python3
need ffmpeg
for extra in ffprobe mpv deno kate bbedit; do
  if command -v "$extra" >/dev/null; then
    echo "  ok  $extra → $(command -v "$extra")"
  else
    echo "  optional missing  $extra"
  fi
done
[[ -f "$ROOT/Gravity-NLS/apr12/apr12_play.py" ]] && echo "  ok  APR12 player" || { echo "  missing  APR12 player"; fail=1; }
[[ -f "$ROOT/Gravity-NLS/docs/nlsc.html" ]] && echo "  ok  codec page" || { echo "  missing  codec page"; fail=1; }
echo "kernel was not changed"
exit "$fail"
