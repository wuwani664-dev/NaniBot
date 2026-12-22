# NaniBot

Android app for the AutoFarming bot on the laptop. It connects through its own built-in Tailscale, so the phone doesn't need the Tailscale app.

**Get it:** Releases → `latest` → `NaniBot.apk`. Every push to `main` builds a new one; it installs over the old one.

## Setup
1. Tailscale on the laptop.
2. On the laptop: `install_phone_helper.bat` (Run as administrator, once) and AutoFarmers with `remote_web_port: 8765`.
3. In the app's ⚙: the laptop's Tailscale IP (100.x.x.x), ports 8765 / 8766, and the key from `scripts\config\remote_web_key.txt`.
4. Below that, switch on **Use built-in Tailscale** and sign in with the laptop's Tailscale account. The phone shows up there as `nanibot`.
5. **Test** shows whether the laptop answers, the route (`direct` or `relay`) and how smooth the picture is.

Tailscale sign-ins run out after about 180 days by default; NaniBot then asks for a new one. With the switch off, NaniBot goes through the Tailscale app like before.

## Built-in Tailscale
- `tunnel/` (Go): `tunnel.go` is the connection, `proxy.go` the local gateway that only NaniBot can use. `tunnel/build.sh` turns it into `app/libs/tunnel.aar`; the GitHub builds do that by themselves and reuse it until `tunnel/` changes.
- `Tailnet.kt`: every request to the laptop goes through `Tailnet.open()`.
- Battery: with the status notification off, it disconnects 2 minutes after you leave NaniBot. With it on, it asks the laptop every 15 s, or every 5 minutes while the screen is off.
- If NaniBot crashes while connecting, the switch turns itself off.
- Tailscale updates: raise the version in `tunnel/go.mod`. License: `licenses/tailscale-BSD-3-Clause.txt`.

## Phases
1. Plan ✅
2. Laptop helper + app endpoints ✅
3. App basics: build, settings, live view with tap/drag ✅
4. Control screen: start/stop with options, status, logs, rewards
5. Always connected: background service, alerts and hourly status as notifications
6. Sync button: sync on the laptop + restart the bot
