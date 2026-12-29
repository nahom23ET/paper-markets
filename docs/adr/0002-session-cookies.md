# 2. Sessions in cookies instead of tokens

**Decision.** The server keeps sessions in PostgreSQL. The browser holds an `HttpOnly`, `Secure`, `SameSite=Lax`
cookie. Writes also need a CSRF token.

**Why.** Scripts cannot read the cookie, so an XSS bug cannot steal the login. Logging out works at once, which a
JWT cannot do without a list of revoked tokens. Sessions survive a restart.

**Price.** Each logged-in request reads the session from the database, about 6 ms in the load test. Frontend and
API must share one site, which is why the frontend proxies `/api`.
