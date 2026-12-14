#!/usr/bin/env bash
set -euo pipefail
APP_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$APP_DIR"
export DISPLAY="${DISPLAY:-:0.0}"
export XAUTHORITY="${XAUTHORITY:-$HOME/.Xauthority}"
# Hyprland/Xwayland drops Swing resize events unless the frame is non-reparenting.
export _JAVA_AWT_WM_NONREPARENTING=1
mkdir -p "${HOME}/.config/gravity-desktop" "${HOME}/.local/share/nls-video"
javac GravitySwitcher.java
exec java GravitySwitcher "$@"
