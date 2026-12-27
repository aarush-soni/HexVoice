// One Room object per room code. Lives only while people are connected.
const MAX_PEERS = 8;
const MAX_MSG = 16 * 1024;

export class Room {
  constructor(state, env) {
    this.state = state;
  }

  async fetch(req) {
    if (req.headers.get("Upgrade") !== "websocket") {
      return new Response("expected websocket", { status: 426 });
    }
    const existing = this.state.getWebSockets();
    if (existing.length >= MAX_PEERS) {
      return new Response("room full", { status: 403 });
    }
    const url = new URL(req.url);
    const name = (url.searchParams.get("name") || "Player")
      .replace(/[^\p{L}\p{N} ._-]/gu, "")
      .slice(0, 24) || "Player";
    const id = crypto.randomUUID().slice(0, 8);

    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    this.state.acceptWebSocket(server);
    server.serializeAttachment({ id, name });

    const peers = existing.map((s) => s.deserializeAttachment());
    server.send(JSON.stringify({ t: "welcome", id, peers }));
    for (const s of existing) {
      s.send(JSON.stringify({ t: "join", id, name }));
    }
    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws, message) {
    if (typeof message !== "string" || message.length > MAX_MSG) return;
    let m;
    try {
      m = JSON.parse(message);
    } catch (e) {
      return;
    }
    const me = ws.deserializeAttachment();
    if (!me) return;
    if (m.t === "signal" && typeof m.to === "string") {
      for (const s of this.state.getWebSockets()) {
        if (s.deserializeAttachment().id === m.to) {
          s.send(JSON.stringify({ t: "signal", from: me.id, data: m.data }));
        }
      }
    } else if (m.t === "mute") {
      this.broadcast(ws, { t: "mute", id: me.id, muted: !!m.muted });
    }
  }

  broadcast(except, obj) {
    const text = JSON.stringify(obj);
    for (const s of this.state.getWebSockets()) {
      if (s !== except) {
        try {
          s.send(text);
        } catch (e) {}
      }
    }
  }

  leave(ws) {
    const me = ws.deserializeAttachment();
    try {
      ws.close(1000, "bye");
    } catch (e) {}
    if (me) this.broadcast(ws, { t: "leave", id: me.id });
  }

  async webSocketClose(ws) {
    this.leave(ws);
  }

  async webSocketError(ws) {
    this.leave(ws);
  }
}
