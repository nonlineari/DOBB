#!/usr/bin/env bash
# Report the language servers Kate 26.08 can start for this tree.
# Kate does not install packages. This script does not either.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
echo "Kate LSP servers for $ROOT"
echo "Kate $(kate --version 2>/dev/null | awk '{print $2; exit}')"
echo

need_bin() {
  local bin="$1" pkg="$2" why="$3"
  if command -v "$bin" >/dev/null; then
    echo "  ready    $bin → $(command -v "$bin")    $why"
  else
    echo "  missing  $bin    $why"
    echo "           package: $pkg"
  fi
}

need_bin clangd "clang (installed with Kate's C support)" "Gravity-NLS C"
need_bin pylsp "extra/python-lsp-server" "GravityServe Python"
need_bin jdtls "not in the Arch repositories" "GravityDesktop and GravitySwitcher Java"
need_bin bash-language-server "extra/bash-language-server" "shell scripts, optional"

echo
echo "Kate starts a server only when that binary is on PATH."
echo "The one supervised install from the repositories is:"
echo "  sudo pacman -S python-lsp-server"
echo "jdtls is not packaged here. Until a jdtls binary is on PATH, Java stays with the person supervising this session."
echo "Point Kate at: $ROOT/dobb/kate/settings.json"
echo "Settings → Configure Kate → LSP Client → User Server Settings"
