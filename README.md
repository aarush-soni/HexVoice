# HexVoice

Free voice chat for gaming with friends, made by Hexeck. Works on its own, and also inside HexCast
so friends' voices can go on your live stream.

1. Install the APK from the [latest release](../../releases/latest).
2. One person taps **Create room** and shares the code.
3. Everyone else taps **Join** and types the code.

Use headphones to avoid echo. See [PRIVACY.md](PRIVACY.md).

## How it works

- Voice goes straight from phone to phone (WebRTC). When a direct path is blocked, it goes through
  the Cloudflare relay, still end-to-end encrypted.
- `server/` is a small Cloudflare Worker that introduces the phones to each other. It never sees audio.
- No accounts. No secrets in this repository.
