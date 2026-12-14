# DOBB 2.0

Userspace program for a new machine. It does not update the kernel and it does not install packages.

GitHub `nonlineari/GravityDesktop` is still **v1.1.12** (pushed 2026-09-29, branch `main`). The debug tree on the machine that cut this copy identifies as **v1.2.0** and is not that git checkout. This directory is **DOBB 2.0**. The notes are `dobb/v2.0.md`. The push waits for a signal.

## Folders

| Folder | What it is |
|---|---|
| `GravityDesktop/` | The Java window. `run.sh` compiles and starts it. |
| `GravitySwitcher/` | The route applet. The APR12 tab starts the player. |
| `GravityServe/` | `gravity-serve` on port 8766, including `POST /api/nlsc`. |
| `Gravity-NLS/` | The NLS Codec and the APR12 player. |

`install.sh` copies this tree into `~/Gravity-v2.0` unless you pass another directory under your home. It refuses `/`, `/boot`, and `/usr`.

## Getting Gravity live (new machine / other users)

Step-by-step operations — slate, install, agreement, NCOMM, SCIS, start order, verify:

**[GETTING-LIVE.md](GETTING-LIVE.md)**

Noise Protocol patches for the companion trees: `dobb/patches/README.md`.

## APR12

The picture stays a picture. The soundtrack is a sibling `.nls` file. Switcher looks for `../Gravity-NLS/apr12/apr12_play.py` first. The codec page is `Gravity-NLS/docs/nlsc.html`. The working relationship is written in `MECHANICS.md`.

## DOBB

DOS Overair Binding Browsers. Before the next distribution, open the hits in Kate (user `nls`, clangd for the C), patch them, then run `dobb/dobb.sh`. Atom is not on this machine. BBEdit is the Mac checkout of the same tag. The scan looks for this machine's home, the old SCIS build path, and the kernel release string. It does not change the kernel. Who can edit is written in `dobb/v2.0.md`.

`check-slate.sh` only checks that `java`, `javac`, `python3`, and `ffmpeg` are on `PATH`.

The online system statement is `ONLINE-SYSTEM.md`. No authorizations are committed when a Common Information Model of this program has any remote operation.

The license is the MIT license in `LICENSE`.

The v2.1.2 plan is `dobb/v2.1.2.md`. The reading note is `READING.md`. Kate 26.08.3 is already installed for user `nls`. Its LSP client starts `clangd` for the C. `dobb/kate/servers.sh` names the Python package a person still installs, and the Java server that is not in the repositories.
