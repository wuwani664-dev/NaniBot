# NaniBot

Android app for the AutoFarming bot on the laptop (over Tailscale).

**Get it:** Releases → `latest` → `NaniBot.apk`. Every push to `main` builds a new one; it installs over the old one.

## Setup
1. Tailscale on the phone and the laptop.
2. On the laptop: `install_phone_helper.bat` (Run as administrator, once) and AutoFarmers with `remote_web_port: 8765`.
3. In the app's ⚙: the laptop's Tailscale IP (100.x.x.x), ports 8765 / 8766, and the key from `scripts\config\remote_web_key.txt`.

## Phases
1. Plan ✅
2. Laptop helper + app endpoints ✅
3. App basics: build, settings, live view with tap/drag ✅
4. Control screen: start/stop with options, status, logs, rewards
5. Always connected: background service, alerts and hourly status as notifications
6. Sync button: sync on the laptop + restart the bot
