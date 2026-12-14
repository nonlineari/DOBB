# Two patches

These are the Noise Protocol pieces the remaining trees were missing. DOBB looks for them beside itself, then under `~/Projects`. Neither patch opens a remote session, and neither commits an authorization.

| Patch | Tree | What it adds |
|---|---|---|
| `0001-ncomm-noiseprotocol.patch` | NCOMM `ncomm.sh` | `ncomm.sh noise`, a local check for the three SCIS tools |
| `0002-scis-noiseprotocol.patch` | SCIS | `noiseprotocol-keygen` and `noiseprotocol-vcodec`, the commands the readme already named |

`noiseprotocol-keygen` prints only the public half of a new X25519 pair. `noiseprotocol-vcodec` accepts `decode-vp56`, `encode-vp56 --variant vp6f`, and `prepare-for-noise`.

Apply from each project root:

```bash
patch -p1 < /path/to/DOBB/dobb/patches/0001-ncomm-noiseprotocol.patch
patch -p1 < /path/to/DOBB/dobb/patches/0002-scis-noiseprotocol.patch
```

On this machine both trees already have the change. The next `cabal build` in SCIS produces the two executables. Until that build, the wrappers call `cabal run`.
