# 7. A sleeping server on free hosting

**Status.** Live since 2026-12-30.

**Decision.** One Vercel project serves the frontend and runs the backend as a container. Supabase is used only as a
PostgreSQL database. Both are on free plans.

**Why.** For the browser everything is one site, so cookies stay first-party and no proxy is needed. A push to `main`
updates both parts together. The tables live in a private schema, because Supabase publishes `public` through its own API.

**The price.** Vercel freezes the server as soon as no request is running, and stops it after 5 quiet minutes.
- Background jobs only start while a request is running, and share one timetable in the `job_runs` table.
- Open pages keep the server awake through their live price stream, until nobody touches them for 10 minutes.
- A private scheduled call wakes the server every 6 hours, so results are paid out even without visitors.
- A Java AOT cache cuts the start from 25 to 11 seconds on one CPU core. The first answer took 14 seconds live.
- After a quiet time the browser sends one request first, because each parallel one would start its own server.
- PostgreSQL ends idle connections and stuck transactions itself, since a frozen server cannot.

**Trust.** The visitor's address comes from `X-Real-IP`, which Vercel sets itself. The container has no other public address.
A host where it does must set `PROXY_SECRET` instead of `TRUST_PROXY_ADDRESS`.

**Compared.** Fly.io stays on, but costs about $3.69 a month and needs a card. Render's free plan needed 275 seconds to start.
