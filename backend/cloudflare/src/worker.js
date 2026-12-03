const json = (data, status = 200) => new Response(JSON.stringify(data), {
  status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" }
});
const randomToken = (bytes = 32) => {
  const value = new Uint8Array(bytes);
  crypto.getRandomValues(value);
  return Array.from(value, b => b.toString(16).padStart(2, "0")).join("");
};
const validRoom = value => typeof value === "string" && /^[a-f0-9-]{20,40}$/i.test(value);
const readBody = async request => {
  try { return await request.json(); } catch { return null; }
};

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/") {
      return json({ service: "ZORA CONTROL pairing", status: "online", version: 1 });
    }
    if (request.method !== "POST") return json({ error: "method_not_allowed" }, 405);
    const body = await readBody(request);
    if (!body) return json({ error: "invalid_json" }, 400);

    if (url.pathname === "/v1/pair/create") {
      const room = crypto.randomUUID();
      const stub = env.PAIR_ROOMS.get(env.PAIR_ROOMS.idFromName(room));
      const result = await stub.fetch("https://room.internal/init", { method: "POST" });
      if (!result.ok) return json({ error: "room_init_failed" }, 500);
      return json({ room, ...(await result.json()) });
    }

    if (!validRoom(body.room)) return json({ error: "invalid_room" }, 400);
    const stub = env.PAIR_ROOMS.get(env.PAIR_ROOMS.idFromName(body.room));
    const routes = new Set(["/v1/pair/request", "/v1/pair/approve", "/v1/pair/status", "/v1/pair/cancel"]);
    if (!routes.has(url.pathname)) return json({ error: "not_found" }, 404);
    return stub.fetch("https://room.internal" + url.pathname.replace("/v1/pair", "/pair"), {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify(body)
    });
  }
};

export class PairRoom {
  constructor(state) {
    this.state = state;
    this.state.blockConcurrencyWhile(async () => {
      if (!(await this.state.storage.get("createdAt"))) {
        await this.state.storage.put("status", "uninitialized");
      }
    });
  }

  async fetch(request) {
    const path = new URL(request.url).pathname;
    const body = path === "/init" ? {} : await readBody(request);
    if (!body) return json({ error: "invalid_json" }, 400);
    const now = Date.now();
    let data = await this.state.storage.get("room") || {};

    if (path === "/init") {
      if (data.createdAt) return json({ error: "already_initialized" }, 409);
      const code = String(crypto.getRandomValues(new Uint32Array(1))[0] % 1000000).padStart(6, "0");
      const agentToken = randomToken();
      data = { code, agentToken, createdAt: now, expiresAt: now + 5 * 60 * 1000, status: "waiting" };
      await this.state.storage.put("room", data);
      return json({ code, agentToken, expiresInSeconds: 300 });
    }

    if (!data.createdAt || now > data.expiresAt) return json({ error: "pairing_expired" }, 410);

    if (path === "/pair/request") {
      if (data.status !== "waiting" || body.code !== data.code) return json({ error: "invalid_or_used_code" }, 403);
      const controlToken = randomToken();
      data.status = "approval_pending";
      data.controllerName = String(body.controllerName || "ZORA CONTROL").slice(0, 40);
      data.controlToken = controlToken;
      data.requestedAt = now;
      await this.state.storage.put("room", data);
      return json({ status: data.status, controlToken });
    }

    if (path === "/pair/approve") {
      if (body.agentToken !== data.agentToken || data.status !== "approval_pending") return json({ error: "unauthorized_or_no_request" }, 403);
      if (body.approved !== true) {
        data.status = "rejected";
        await this.state.storage.put("room", data);
        return json({ status: "rejected" });
      }
      data.status = "paired";
      data.sessionToken = randomToken();
      data.approvedAt = now;
      await this.state.storage.put("room", data);
      return json({ status: "paired" });
    }

    if (path === "/pair/status") {
      if (body.controlToken !== data.controlToken) return json({ error: "unauthorized" }, 403);
      return json({ status: data.status, sessionToken: data.status === "paired" ? data.sessionToken : undefined });
    }

    if (path === "/pair/cancel") {
      if (body.agentToken !== data.agentToken && body.controlToken !== data.controlToken) return json({ error: "unauthorized" }, 403);
      await this.state.storage.deleteAll();
      return json({ status: "cancelled" });
    }
    return json({ error: "not_found" }, 404);
  }
}
