# Gravity Switcher

Network-planning applet for GravityDesktop. It picks the download route and starts or stops the local services that route uses. It is a separate window from GravityDesktop and from gravity-serve.

The title bar **ON** writes `GRAVITY_SWITCHER_LOCK=1`. GravityDesktop, gravity-serve, and yt-dlp then follow the selected path. **OFF**, or closing the window, clears that lock and sets the overlay back to HKG/direct. Closing does not stop Tor, I2P, Tailscale, the firewall, SSH, or the Horizons stunnel.

Astrill is ignored. The pipeline does not bind `198.18.x`, and a `tun*` interface is not treated as Surfshark.

## Run

```bash
cd ~/Projects/GravitySwitcher
./run.sh
```

`run.sh` compiles `GravitySwitcher.java` with the system `javac`, exports `DISPLAY` and `_JAVA_AWT_WM_NONREPARENTING=1` (Hyprland otherwise drops resize events), and starts the window. The desktop entry is `~/.local/share/applications/gravity-switcher.desktop`.

The skin matches GravityDesktop: dark Visualist colors, Metal look and feel. The window scales from a 980×720 design.

## Views

| View | What it shows |
|---|---|
| Diagram | Live path flags into Centre Path Transfer. |
| Catalog | Path SKUs. One click selects a lane. A double-click toggles that service. |
| Section 9 | Nine plates, one unit. |
| Case | Route levers and the on/off buttons. |
| Anti-agency | gravity-anti-agency API on 127.0.0.1:8767. Attend, screen, and submit. |
| APR12 | Trigger execs `apr12_play.py` on the path in the field. A second click stops it. |
| NNLR | OLS plus a one-hidden-layer fit on the live probe. |
| Security | What is up, and the mode of the lock files. |
| Ledger | `~/.local/share/nls-video/switch-log.jsonl` |

## Anti-agency

API ON starts `~/Projects/gravity-anti-agency/target/release/gravity-anti-agency serve` when port 8767 is down. Attend reads gravity audio jobs. Screen posts text to `/api/screen` and shows a suppression. Submit posts one local audio path to `/api/submit`. Closing the applet leaves the API running. The log is `~/.local/share/gravity-anti-agency-api.log`.

## Case buttons

The buttons show the live state, not a remembered wish. One click flips that service. **Apply path** turns the selected lane on and leaves the others running.

| Button | On | Off |
|---|---|---|
| VPN | Sets Surfshark for GravityDesktop. Uses the official Surfshark client tunnel `surfshark_wg`. If that tunnel is down, the Surfshark window opens so you can connect. | Disconnects the client tunnel. |
| Tor | `systemctl start tor` (SOCKS `127.0.0.1:9050`). | `systemctl stop tor`. |
| I2P | Sets the I2P overlay. Starts `i2pd` when that unit exists. | Stops `i2pd` or `i2p` when the unit exists. |
| SSH | Asks for `user@host` on another computer, then `ssh -N -D 127.0.0.1:1080`. | Stops that tunnel only. |
| Tailscale | `tailscale up`. | `tailscale down`. |
| FW | `systemctl start ufw` (or firewalld / nftables if that unit is the one already active). | Stops that unit. Does not edit nft or iptables rules. |
| Horizons | Attaches `~/Documents/horizons_stunnel_client.conf` and starts stunnel. `telnet 127.0.0.1 6775` is the Horizons command line. | Stops the stunnel whose command line is `gravity-horizons.conf`. |

If GravityDesktop is already open, it applies Tor, I2P, Tailscale, and the firewall. VPN, SSH, and Horizons are local: Switcher starts and stops those itself, and Desktop only moves its route control. If Desktop is closed, Switcher launches it and applies the click.

`gravity-server ON` writes `GRAVITY_SERVE_WANT=1`. Desktop asks gravity-serve to bind `:4242`.

## Lock file

`~/.config/gravity-desktop/env` is rewritten in place. Mode `0600`. Cookies, passwords, and tokens are not written.

A click also writes a one-shot pulse:

- `GRAVITY_TRIGGER` — `vpn`, `tor`, `i2p`, `ssh`, `tailscale`, `fw`, or `stunnel`
- `GRAVITY_TRIGGER_ON` — `1` or `0`
- `GRAVITY_TRIGGER_SEQ` — milliseconds
- `GRAVITY_TRIGGER_ACTOR` — `desktop` or `switcher`
- `GRAVITY_TRIGGER_APPLIED` — written by Desktop after one attempt, so a later open does not stop the service again

Steady flags written with the pulse: `GRAVITY_OVERLAY`, `GRAVITY_USE_VPN`, `GRAVITY_VPN_PROVIDER`, `GRAVITY_TOR`, `GRAVITY_I2P`, `GRAVITY_SSH`, `GRAVITY_SSH_HOST`, `GRAVITY_TAILSCALE`, `GRAVITY_FW`, `GRAVITY_STUNNEL`.

## Surfshark

VPN means the official Surfshark client (`/usr/bin/surfshark`) and its WireGuard interface `surfshark_wg`. Tailscale is not that tunnel. A `tun*` interface is not Surfshark.

Switcher talks to the client daemon on `$XDG_RUNTIME_DIR/surfsharkd.sock`. OFF sends `disconnect`, `removeConnection`, and `removeIPV6Connection` for `wg`. ON connects that tunnel when the client has already added it. The client builds a new WireGuard session each time you connect in its window (server key, your key, preshared key). Until that session exists, ON opens the Surfshark window and leaves the tunnel down. The button then shows ON while `surfshark_wg` is up.

The manual OpenVPN profile `hk-hkg.prod.surfshark.com_udp` stays imported and is left down. Switcher does not bring it up while the client is installed. Do not bring Surfshark up while another full tunnel is up. Surfshark datacenter addresses often 403 YouTube.

## Horizons stunnel

NASA JPL replaced the clear-text Horizons command line with TLS. Announcement: <https://ssd.jpl.nasa.gov/announcements/an20250929.html>. Client instructions: <https://ssd.jpl.nasa.gov/horizons/horizons_tls_access.html>.

Horizons ON copies `~/Documents/horizons_stunnel_client.conf` to `~/.config/stunnel/horizons_stunnel_client.conf` and starts stunnel with `~/.config/stunnel/gravity-horizons.conf`. That runtime file is the JPL service block plus `foreground`, `pid`, and `output` so Switcher can log and stop the process. The JPL service block is not rewritten, except the local `accept` port when Case is set to 6770. Certificate checks stay as JPL shipped them (commented out). On this machine the trust store is `/etc/ssl/certs/ca-certificates.crt`.

```bash
telnet 127.0.0.1 6775
```

The log is `~/.config/stunnel/horizons.log`.

Outbound TCP `6770` may be filtered. The local listener can still be up while the forward times out. The HTTPS API does not use this tunnel: <https://ssd.jpl.nasa.gov/api/horizons.api>.

## SSH hop

The hop has to be another computer. The local hostname, `localhost`, and `127.0.0.1` are refused. A saved host that is this same machine cannot bring the tunnel up.

One time, on that other computer:

```bash
ssh-copy-id -i ~/.ssh/id_ed25519_gravity.pub USER@HOST
```

Then Case → **ssh**. Switcher runs `ssh -N -D 127.0.0.1:1080` and writes `GRAVITY_PROXY` and `GRAVITY_GEO_PROXY` as `socks5://127.0.0.1:1080`. The log is `~/.local/share/gravity-ssh-socks.log`. OFF stops only that `ssh` process and clears those two keys when they still point at `:1080`.

The same URL is the proxy everywhere:

```bash
curl --socks5-hostname 127.0.0.1:1080 https://ipinfo.io/ip
yt-dlp --proxy socks5://127.0.0.1:1080 'https://example.test/watch'
ALL_PROXY=socks5h://127.0.0.1:1080 curl -I https://example.test
```

GravityDesktop reads `GRAVITY_PROXY` from `~/.config/gravity-desktop/env` on each download. A browser uses manual SOCKS host `127.0.0.1`, port `1080`, SOCKS v5, and proxy DNS. Another SSH session can use the tunnel with `ssh -o ProxyCommand='nc -X 5 -x 127.0.0.1:1080 %h %p' user@somewhere`. Do not put that `ProxyCommand` on `Host *`. The tunnel's own `ssh` would try to use itself.

`ssh USER@HOST` is a shell on that computer. It does not use the SOCKS port. `ProxyJump` is the form that chains a second SSH through the hop:

```bash
ssh -J USER@HOST otheruser@other-host
```

## Paths

`internet` (HKG/direct) · `vpn` · `tor` · `i2p` · `ssh` · `tailscale` · `firewall` · `stunnel`

`internet` only changes the route. It does not stop the other services.
