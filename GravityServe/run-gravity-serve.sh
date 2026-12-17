#!/usr/bin/env bash
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$DIR"
# Prefer the distro python when it can import yt_dlp. Otherwise use python3 on PATH.
# This script does not install packages and does not update the kernel.
# Distro python first — secretstorage for cookies; user yt-dlp on PATH for CLI.
export PATH="/usr/bin:/usr/local/bin:${HOME}/.local/bin:${HOME}/.deno/bin:${PATH:-}"
# Optional: source ~/.config/gravity-desktop/env (YTDLP_PATH, cookies, VPN)
[[ -f "${HOME}/.config/gravity-desktop/env" ]] && source "${HOME}/.config/gravity-desktop/env"
# Arch yt-dlp is a zipapp at /usr/bin/yt-dlp. import yt_dlp works when that file is on PYTHONPATH.
for cand in "${HOME}/.local/bin/yt-dlp" /usr/local/bin/yt-dlp /usr/bin/yt-dlp; do
  if [[ -f "$cand" ]]; then
    export PYTHONPATH="${cand}${PYTHONPATH:+:${PYTHONPATH}}"
    break
  fi
done
if [[ -x "${DIR}/yt-dlp-run" ]]; then
  export YTDLP_PATH="${DIR}/yt-dlp-run"
elif [[ -n "${YTDLP_PATH:-}" && -e "${YTDLP_PATH}" ]]; then
  :
elif [[ -x "${HOME}/.local/bin/yt-dlp" ]]; then
  export YTDLP_PATH="${HOME}/.local/bin/yt-dlp"
else
  export YTDLP_PATH="${YTDLP_PATH:-yt-dlp}"
fi
# Worker stays on so queued jobs convert while Serve is live.
export GRAVITY_WORKER_ENABLED="${GRAVITY_WORKER_ENABLED:-1}"
PY=""
if [[ -x /usr/bin/python3 ]] && /usr/bin/python3 -c "import yt_dlp" 2>/dev/null; then
  PY=/usr/bin/python3
elif command -v python3 >/dev/null && python3 -c "import yt_dlp" 2>/dev/null; then
  PY="$(command -v python3)"
else
  echo "python3 with yt_dlp was not found. Install yt-dlp for this user. DOBB 2.0 does not update the kernel." >&2
  exit 1
fi
if ! /usr/bin/python3 -c "import secretstorage" 2>/dev/null; then
  echo "WARN: distro python missing secretstorage (cookies-from-browser). Install with the machine package tool." >&2
fi
echo "YTDLP_PATH=${YTDLP_PATH}"
PORT="${GRAVITY_SERVE_PORT:-8766}"
GRAVITY_PORT="${GRAVITY_SERVER_PORT:-4242}"
# In-process AVD/POS cron (mint_watch / pos_reconcile / avd_scan). Set 0 to disable.
export GRAVITY_CRON_ENABLED="${GRAVITY_CRON_ENABLED:-1}"
export GRAVITY_CRON_POLL_SEC="${GRAVITY_CRON_POLL_SEC:-45}"
echo "Gravity Serve → http://127.0.0.1:${PORT}/"
echo "Ensure gravity-server is running: nls-video gravity-server --port ${GRAVITY_PORT}"
echo "Cron runner: GRAVITY_CRON_ENABLED=${GRAVITY_CRON_ENABLED} poll=${GRAVITY_CRON_POLL_SEC}s"
exec "${PY}" "${DIR}/nls_video_pipe.py" gravity-serve --port "${PORT}" --gravity-port "${GRAVITY_PORT}" "$@"