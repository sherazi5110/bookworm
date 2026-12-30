// Takes in what Bookworm's readers have agreed to share: problems, speed, and what an AI set right.
// Nothing can be read through this address; the notes are read in the database itself. No address of a sender is kept.
const MOST = 80_000, NOTES = 200, A_DAY = 40;
const KINDS = new Set(["problem", "crash", "speed", "use", "ai"]);
const say = (code, what) => new Response(JSON.stringify(what), { status: code, headers: { "content-type": "application/json", "cache-control": "no-store" } });
const text = (v, n) => typeof v === "string" ? v.replace(/[\u0000-\u0008\u000b-\u001f]/g, " ").slice(0, n) : "";

/** The body, but never more of it than is allowed. */
async function body(request) {
  if (Number(request.headers.get("content-length") || 0) > MOST || !request.body) return null;
  const parts = []; let n = 0; const r = request.body.getReader();
  for (;;) { const { done, value } = await r.read(); if (done) break; n += value.length; if (n > MOST) { await r.cancel(); return null; } parts.push(value); }
  const all = new Uint8Array(n); let at = 0; for (const p of parts) { all.set(p, at); at += p.length; }
  try { const o = JSON.parse(new TextDecoder().decode(all)); return o && typeof o === "object" && !Array.isArray(o) ? o : null; } catch { return null; }
}

export default {
  async fetch(request, env) {
    const { pathname } = new URL(request.url);
    if (pathname !== "/v1/notes") return say(404, { error: "Nothing here." });
    if (request.method !== "POST" && request.method !== "DELETE") return say(405, { error: "POST or DELETE." });
    const { success } = await env.GATE.limit({ key: request.headers.get("cf-connecting-ip") || "none" });
    if (!success) return say(429, { error: "Too many at once." });
    const o = await body(request); if (!o) return say(413, { error: "Too large, or not understood." });
    const who = typeof o.id === "string" && /^[0-9a-f]{32}$/.test(o.id) ? o.id : null; if (!who) return say(400, { error: "No number." });
    try {
      if (request.method === "DELETE") { const r = await env.DB.prepare("DELETE FROM notes WHERE who = ?").bind(who).run(); return say(200, { deleted: r.meta.changes }); }
      if (!Array.isArray(o.notes) || !o.notes.length || o.notes.length > NOTES) return say(400, { error: "No notes." });
      const notes = o.notes.filter(n => n && typeof n === "object" && KINDS.has(n.k)).map(n => ({ t: Number.isFinite(n.t) ? Math.trunc(n.t) : 0, k: n.k, n: text(n.n, 80), v: Number.isFinite(n.v) ? n.v : undefined, d: n.d && typeof n.d === "object" ? n.d : undefined }));
      if (!notes.length) return say(400, { error: "No notes." });
      const day = new Date().toISOString().slice(0, 10);
      // one device cannot fill the database, and neither can many
      const c = await env.DB.prepare("SELECT (SELECT COUNT(*) FROM notes WHERE who = ?1 AND day = ?2) AS mine, (SELECT COUNT(*) FROM notes WHERE day = ?2) AS all_today").bind(who, day).first();
      if (c.mine >= A_DAY || c.all_today >= 20_000) return say(429, { error: "Enough for today." });
      await env.DB.prepare("INSERT INTO notes (day, who, app, android, device, notes) VALUES (?, ?, ?, ?, ?, ?)").bind(day, who, text(o.app, 20), Number.isFinite(o.android) ? Math.trunc(o.android) : 0, text(o.device, 60), JSON.stringify(notes)).run();
      return say(200, { taken: notes.length });
    } catch (e) { console.error(JSON.stringify({ what: "database", error: String(e) })); return say(500, { error: "Try again later." }); }
  },
  /** Once a day: what is older than half a year goes. */
  async scheduled(event, env) { const old = new Date(event.scheduledTime - 180 * 86_400_000).toISOString().slice(0, 10); const r = await env.DB.prepare("DELETE FROM notes WHERE day < ?").bind(old).run(); console.log(JSON.stringify({ what: "cleared", rows: r.meta.changes })); }
};
