// HexVoice server: finds friends (rooms) and hands out relay credentials.
// It never sees voice audio. Voice goes phone to phone (or through the
// Cloudflare relay, encrypted end to end).
export { Room } from "./room.js";

const JSON_HEADERS = {
  "content-type": "application/json",
  "cache-control": "no-store",
};

function set(v) {
  return v && v !== "unused";
}

async function iceServers(env) {
  const fallback = [{ urls: ["stun:stun.cloudflare.com:3478"] }];
  try {
    // Option 0: Metered static username + password (simplest)
    if (set(env.METERED_USER) && set(env.METERED_PASS)) {
      return [
        { urls: ["stun:stun.relay.metered.ca:80"] },
        {
          urls: [
            "turn:global.relay.metered.ca:80",
            "turn:global.relay.metered.ca:80?transport=tcp",
            "turn:global.relay.metered.ca:443",
            "turns:global.relay.metered.ca:443?transport=tcp",
          ],
          username: env.METERED_USER,
          credential: env.METERED_PASS,
        },
      ];
    }
    // Option 1: Metered with app name + API key
    if (set(env.METERED_APP) && set(env.METERED_API_KEY)) {
      const r = await fetch(
        `https://${env.METERED_APP}.metered.live/api/v1/turn/credentials?apiKey=${env.METERED_API_KEY}`
      );
      if (!r.ok) return fallback;
      const j = await r.json();
      const list = Array.isArray(j) ? j : j.iceServers;
      return Array.isArray(list) && list.length ? list : fallback;
    }
    // Option 2: Cloudflare TURN
    if (set(env.TURN_KEY_ID) && set(env.TURN_KEY_SECRET)) {
      const r = await fetch(
        `https://rtc.live.cloudflare.com/v1/turn/keys/${env.TURN_KEY_ID}/credentials/generate-ice-servers`,
        {
          method: "POST",
          headers: {
            Authorization: `Bearer ${env.TURN_KEY_SECRET}`,
            "content-type": "application/json",
          },
          body: JSON.stringify({ ttl: 14400 }),
        }
      );
      if (!r.ok) return fallback;
      const j = await r.json();
      return Array.isArray(j.iceServers) ? j.iceServers : fallback;
    }
  } catch (e) {}
  return fallback;
}

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    if (url.pathname === "/") return new Response("HexVoice server is running.");
    if (url.pathname === "/ice") {
      return new Response(JSON.stringify({ iceServers: await iceServers(env) }), {
        headers: JSON_HEADERS,
      });
    }
    if (url.pathname === "/ws") {
      const code = (url.searchParams.get("room") || "").toUpperCase();
      if (!/^[A-Z0-9]{6,12}$/.test(code)) {
        return new Response("bad room code", { status: 400 });
      }
      const stub = env.ROOM.get(env.ROOM.idFromName(code));
      return stub.fetch(req);
    }
    return new Response("not found", { status: 404 });
  },
};
