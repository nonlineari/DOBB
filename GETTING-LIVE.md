# Getting Gravity live (new machine)

Userspace only. This program does not update the kernel and does not install packages.
Follow these operations in order. Paths below assume the default install at `~/Gravity-v2.0`.

## 0. What “live” means

| Layer | Port / path | Live when |
|---|---|---|
| Gravity Serve (HTTP) | `http://127.0.0.1:8766/` | `GET /api/running` → `running: true` |
| Gravity protocol | `127.0.0.1:4242` | prologue `GRAVITY\x00\x01`, clients admitted |
| Communication gate | SCIS + NCOMM | `communication: true`, `communication_needs: "ok"` |
| GravityDesktop | Swing window | log event `gravity_handshake_ok` |

Serve can listen on HTTP while still reporting **offline** for protocol until SCIS is **running** and NCOMM’s `ncomm.sh` **exists**.

## 1. Prerequisites (slate)

Put these on `PATH` with your machine’s package tool (this repo does not run it):

- `java` and `javac` (JDK, e.g. OpenJDK 21)
- `python3` that can `import yt_dlp`
- `ffmpeg` (and ideally `ffprobe`)

Optional: `kate`, `clangd`, `pylsp` for editing; `mpv`, `deno` for media/JS.

```bash
git clone https://github.com/nonlineari/DOBB.git
cd DOBB
./check-slate.sh   # after install, or from the install destination
```

## 2. Install the DOBB tree

```bash
./install.sh
# → ~/Gravity-v2.0
# or: ./install.sh "$HOME/Gravity-v2.0"
```

`install.sh` copies Desktop, Switcher, Serve, Gravity-NLS, `dobb/`, and the top-level notes. It refuses `/`, `/boot`, and `/usr`.

Confirm the Python sigma-9 greeting is present (Serve imports it):

```bash
test -f ~/Gravity-v2.0/GravityDesktop/sigma9.py && echo sigma9_ok
# Serve also searches sibling GravityDesktop / GRAVITY_DESKTOP_HOME
```

## 3. Agree (reassign / API POSTs)

Every Serve `POST` except `/api/presence` needs this file:

```bash
mkdir -p ~/.config/gravity-desktop
printf 'agree gravity-desktop\n' > ~/.config/gravity-desktop/agreement
chmod 600 ~/.config/gravity-desktop/agreement
```

Line must parse as: `agree` then `gravity-desktop` (case-insensitive).

## 4. Point yt-dlp (optional but recommended)

```bash
# append or edit ~/.config/gravity-desktop/env
printf 'YTDLP_PATH=%s\n' "$(command -v yt-dlp || echo /usr/bin/yt-dlp)" >> ~/.config/gravity-desktop/env
```

`run-gravity-serve.sh` sources that env file and, when `yt-dlp` is a zipapp, puts that file on `PYTHONPATH` so `import yt_dlp` succeeds. Direct downloads land in `~/Downloads`.

### Omarchy launcher

```bash
mkdir -p ~/.local/share/applications
cp ~/Gravity-v2.0/dobb/omarchy/gravity-switcher.desktop ~/.local/share/applications/
```

The launcher entry runs `~/Gravity-v2.0/GravitySwitcher/run.sh`.

### Interlaterus

```bash
git clone https://github.com/nonlineari/interlaterus-omarchy.git ~/Projects/interlaterus-omarchy
ln -sfn ~/Projects/interlaterus-omarchy ~/Gravity-v2.0/interlaterus-omarchy
ln -sfn ~/Projects/interlaterus-omarchy/interlaterus_desktop.py ~/Gravity-v2.0/GravityDesktop/interlaterus_desktop.py
ln -sfn ~/Projects/interlaterus-omarchy/interlaterus_desktop.py ~/Gravity-v2.0/GravityServe/interlaterus_desktop.py
```

## 5. Companion trees: NCOMM and SCIS

Gravity looks for both in this order (env overrides first):

| Role | Env | Then |
|---|---|---|
| NCOMM | `NCOMM_COMM` | `../NCOMM/ncomm.sh` beside the install, `~/Gravity-v2.0/NCOMM/ncomm.sh`, `~/Projects/NCOMM/ncomm.sh` |
| SCIS | `SCIS_PROTOCOL` | `../SCIS/noiseprotocol`, `~/Gravity-v2.0/SCIS/noiseprotocol`, `~/Projects/SCIS/noiseprotocol` |

### 5a. NCOMM (public)

```bash
mkdir -p ~/Projects
git clone https://github.com/nonlineari/NCOMM.git ~/Projects/NCOMM
chmod +x ~/Projects/NCOMM/ncomm.sh
# optional sibling link for a Gravity-v2.0-local layout:
ln -sfn ~/Projects/NCOMM ~/Gravity-v2.0/NCOMM

# Apply the DOBB Noise check (idempotent if already applied):
patch -p1 -d ~/Projects/NCOMM < ~/Gravity-v2.0/dobb/patches/0001-ncomm-noiseprotocol.patch
```

NCOMM only needs the **file** `ncomm.sh` present for the gate. You do not have to run it.

### 5b. SCIS (separate tree)

SCIS is **not** shipped inside DOBB. Place a SCIS checkout so `noiseprotocol` is an executable at one of the paths above, then:

```bash
patch -p1 -d ~/Projects/SCIS < ~/Gravity-v2.0/dobb/patches/0002-scis-noiseprotocol.patch
# build with the SCIS project’s toolchain (cabal build on the machine that holds SCIS)
# start the engine and leave it running:
~/Projects/SCIS/noiseprotocol &
# or: export SCIS_PROTOCOL=/absolute/path/to/noiseprotocol
```

`ps` must show a process whose args contain that `noiseprotocol` path (not only a renamed `sleep`). Until SCIS is running, Serve reports:

`communication_needs: "Noise protocol evolves — run SCIS"`

Details: `dobb/patches/README.md`.

## 6. Start order

```bash
# 1) SCIS noiseprotocol already running (step 5b)

# 2) Gravity Serve (embeds gravity-server on :4242 unless GRAVITY_SERVER_EMBEDDED=0)
~/Gravity-v2.0/GravityServe/run-gravity-serve.sh

# 3) Desktop client (needs DISPLAY)
~/Gravity-v2.0/GravityDesktop/run.sh
```

Optional Switcher:

```bash
~/Gravity-v2.0/GravitySwitcher/run.sh
```

## 7. Verify

```bash
ss -ltn | grep -E '8766|4242'
curl -sS http://127.0.0.1:8766/api/running
# expect: "running": true, "communication": true, "communication_needs": "ok", "gravity_connected": true

curl -sS http://127.0.0.1:8766/api/gravity
# expect: "connected": true, "error": null

# prologue (server sends GRAVITY + 0x00 + 0x01)
python3 - <<'PY'
import socket
s = socket.create_connection(("127.0.0.1", 4242), 3)
print(s.recv(9))  # b'GRAVITY\x00\x01'
s.close()
PY
```

Dashboard: http://127.0.0.1:8766/

Desktop live log: `~/.local/share/gravity-desktop/runtime-logs/gravity-desktop-live.jsonl`  
Look for `gravity_handshake_ok`.

## 8. Binding scan (before you redistribute)

```bash
~/Gravity-v2.0/dobb/dobb.sh
~/Gravity-v2.0/check-slate.sh
```

Patch any machine-local hits in Kate, then scan again. See `dobb/BINDINGS.md` and `ONLINE-SYSTEM.md`.

## 9. Env cheat sheet

| Variable | Purpose |
|---|---|
| `YTDLP_PATH` | yt-dlp binary |
| `GRAVITY_SERVE_PORT` | HTTP port (default `8766`) |
| `GRAVITY_SERVER_PORT` | Protocol port (default `4242`) |
| `GRAVITY_SERVER_EMBEDDED` | `0` = run standalone `gravity-server` |
| `SCIS_PROTOCOL` | Absolute path to `noiseprotocol` |
| `NCOMM_COMM` | Absolute path to `ncomm.sh` |
| `GRAVITY_DESKTOP_HOME` | Helps Serve find `sigma9.py` |

Config directory: `~/.config/gravity-desktop/` (`agreement`, `env`, cookies).

## Quick checklist

- [ ] JDK + `python3`/`yt_dlp` + `ffmpeg` on `PATH`
- [ ] `./install.sh` → `~/Gravity-v2.0`
- [ ] `~/.config/gravity-desktop/agreement` contains `agree gravity-desktop`
- [ ] NCOMM at `~/Projects/NCOMM` (patched)
- [ ] SCIS `noiseprotocol` **running**
- [ ] `run-gravity-serve.sh` then `GravityDesktop/run.sh`
- [ ] `/api/running` shows `communication: true` and `gravity_connected: true`
