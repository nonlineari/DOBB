#!/usr/bin/env bash
# Copy DOBB 2.0 into a home directory. Does not update the kernel and does not install packages.
set -euo pipefail
SRC="$(cd "$(dirname "$0")" && pwd)"
DEST="${1:-${HOME}/Gravity-v2.0}"
case "$DEST" in
  /|/boot|/boot/*|/usr|/usr/*|/lib|/lib/*|/lib64|/lib64/*)
    echo "Refusing $DEST. Install under the home directory." >&2
    exit 1
    ;;
esac
if [[ "$(cd "$DEST" 2>/dev/null && pwd || true)" == "$(cd "$SRC" && pwd)" ]]; then
  echo "Already at $SRC"
  exit 0
fi
mkdir -p "$DEST"
tar -C "$SRC" --exclude .git -cf - \
  GravityDesktop GravitySwitcher GravityServe Gravity-NLS \
  README.md MECHANICS.md LABEL version.json dobb install.sh check-slate.sh \
  GETTING-LIVE.md ONLINE-SYSTEM.md READING.md LICENSE \
  | tar -C "$DEST" -xf -
chmod +x "$DEST/install.sh" "$DEST/check-slate.sh" "$DEST/dobb/dobb.sh" \
  "$DEST/GravityDesktop/run.sh" "$DEST/GravitySwitcher/run.sh" \
  "$DEST/GravityServe/run-gravity-serve.sh" "$DEST/GravityServe/restart-gravity-serve.sh" \
  "$DEST/Gravity-NLS/apr12/apr12_play.py"
if [[ -f "$DEST/dobb/omarchy/gravity-switcher.desktop" ]]; then
  mkdir -p "${HOME}/.local/share/applications"
  cp "$DEST/dobb/omarchy/gravity-switcher.desktop" "${HOME}/.local/share/applications/gravity-switcher.desktop"
fi
echo "DOBB 2.0 installed at $DEST"
echo "Desktop   $DEST/GravityDesktop/run.sh"
echo "Switcher  $DEST/GravitySwitcher/run.sh"
echo "Serve     $DEST/GravityServe/run-gravity-serve.sh"
echo "Live ops  $DEST/GETTING-LIVE.md"
echo "Kernel was not changed."
