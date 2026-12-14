# Gravity v1.2.1

Userspace program for a new machine. It does not update the kernel and it does not install packages.

GitHub `nonlineari/GravityDesktop` is still **v1.1.12** (pushed 2026-09-29, branch `main`). The debug tree on the machine that cut this copy identifies as **v1.2.0** and is not that git checkout. This directory is the v1.2.1 provisional copy.

## Folders

| Folder | What it is |
|---|---|
| `GravityDesktop/` | The Java window. `run.sh` compiles and starts it. |
| `GravitySwitcher/` | The route applet. The APR12 tab starts the player. |
| `GravityServe/` | `gravity-serve` on port 8766, including `POST /api/nlsc`. |
| `Gravity-NLS/` | The NLS Codec and the APR12 player. |

`install.sh` copies this tree into `~/Gravity-v1.2.1` unless you pass another directory under your home. It refuses `/`, `/boot`, and `/usr`.

## APR12

The picture stays a picture. The soundtrack is a sibling `.nls` file. Switcher looks for `../Gravity-NLS/apr12/apr12_play.py` first. The codec page is `Gravity-NLS/docs/nlsc.html`. The working relationship is written in `MECHANICS.md`.

## DOBB

DOS Overair Binding Browsers. Before the next distribution, open the hits in Kate or BBEdit, patch them, then run `dobb/dobb.sh`. The scan looks for this machine's home, the old SCIS build path, and the kernel release string. It does not change the kernel.

`check-slate.sh` only checks that `java`, `javac`, `python3`, and `ffmpeg` are on `PATH`.
