# 7. Deployment behind one proxy

**Status.** Prepared and rehearsed locally. The host for the backend is not confirmed yet.

**Decision.** Vercel serves the frontend and forwards `/api` to the backend. Supabase is used only as a PostgreSQL
database.

**Why.** For the browser everything is one site, so cookies stay first-party. Vercel adds a secret header, and the
backend refuses calls without it. Only then does it trust the visitor's address, which the rate limits need.
The tables live in a private schema, because Supabase publishes the `public` schema through its own API.

**Hosts compared** on 2026-12-29, with the real container under each host's documented limits on a laptop:

| | Fly.io, 512 MB | Render free |
|---|---|---|
| Start | 26 s | 275 s |
| Idle | Stays on | Sleeps after 15 minutes |
| Cost | $3.69 a month, within $5 of free usage, card needed | $0, no card |

The jobs that sync prices and pay out need a server that stays on. The Fly test had a full CPU core, while Fly shares
its cores, so the real start may be slower.
