# Working mechanics — DOBB 2.0 and Gravity-NLS

Version 1 of NLS Codec is a 16-byte `NLSC` header and then interleaved little-endian 24-bit PCM at 48 kHz. The encoder shifts each high-24 S32 sample right by 8. The decoder shifts those three bytes left by 8. That path is drawn in `Gravity-NLS/docs/nlsc.html`.

APR12 does not put those bytes inside a GIF. A GIF has frame timing and a Netscape loop. It has no sample clock and no codec slot. The picture is `name.gif` or the original video. The soundtrack is `name.nls` beside it. One centisecond of picture hold is 480 samples. Comment blocks and application blocks stay in the GIF grammar. `apr12_stash` does not write a soundtrack into them.

## Who starts what

Switcher APR12 tab runs `Gravity-NLS/apr12/apr12_play.py` with the path you type. The field starts empty. A gravity mix is the special case the player already knows: `clip.mp4.gravity/mix.nls` plays `clip.mp4`.

Gravity Serve converts audio to a version-1 `.nls` file, and an `.nls` file back to 24-bit 48 kHz WAV, on `POST /api/nlsc`. The path field starts empty. A GIF is rejected because it has nowhere to put samples.

Desktop starts Serve by looking for `../GravityServe/run-gravity-serve.sh`, then the older `nls-video-monitor` locations. Desktop starts Switcher by looking for `../GravitySwitcher/run.sh` first.

## What stays out of the program

The codec file does not include loudness, true peak, or a machine name. Those stay in the Gravity sidecar and the Switcher route. A version-2 catalog file is the portable coder in `Gravity-NLS/avfoundation`. APR12 and the Serve converter accept version 1 only, so the clock stays 48000 Hz.
