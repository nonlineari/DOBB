# DOBB — bindings cleared for the v1.2.1 cut

Carried into DOBB 2.0. The editor and push notes are in `v2.0.md`.

Checked against the machine that held the v1.2.0 debug tree. OS was Omarchy 4.6.1, kernel 7.3.6-17-omarchy. Those facts are not written into the program.

| Binding on that machine | v1.2.1 |
|---|---|
| Switcher APR12 field set to `/home/nls/Downloads/.../mix.nls` | Field starts empty |
| Serve NLSC field set to the same download's `mix.wav` | Field starts empty |
| `/usr/bin/python3` as the only APR12 interpreter | `python3` on `PATH` |
| Serve required `/usr/bin/python3` and told the user to `apt install` | Distro python if it imports `yt_dlp`, otherwise `python3` on `PATH`. No package install |
| SCIS codec binaries under `/home/nlsrecords/Downloads/SCIS/...` | `SCIS_VCODEC` and `SCIS_KEYGEN`. Unset means the H.264 gravity path |
| Switcher looked only in `~/Projects/Gravity-NLS` | Sibling `../Gravity-NLS` first, then `~/Gravity-v1.2.1`, then `~/Projects` |
| Desktop looked for Serve under `nls-video-monitor` | `../GravityServe` first |
| SSH note named the hostname `omarchy` | The local hostname, `localhost`, and `127.0.0.1` are refused |
| I2P and secretstorage text said `sudo apt` | The machine's own package tool. This program does not run it |
| APR12 test used `/home/nls/clip.MP4` as a fixture | `/tmp/clip.MP4` |

Left as ordinary OS tools, not as this machine's files: `ffmpeg` on `PATH`, `~/Downloads` when a job writes a file, `~/.config/gravity-desktop/env` for the route. Browser cookie files are detected from `$HOME/.config` at launch. None of those paths name this user or this kernel.

Next cut: open the files `dobb/dobb.sh` prints in Kate or BBEdit, patch, run the scan again, then copy a new tree. Do not take the version from a kernel update.
