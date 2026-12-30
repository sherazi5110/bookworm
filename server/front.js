// The public address of the notes server (Cloudflare Pages, as _worker.js); the work is done in worker.js, bound as NOTES.
export default { fetch(request, env) { return env.NOTES.fetch(request); } };
