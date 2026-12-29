# 1. A modular monolith

**Decision.** One Spring Boot application with one package per business area. Each has its own controller,
service, repository and DTOs.

**Why.** A trade changes a position, a balance and the ledger together. In one process with one database that is
a single transaction. With separate services it would need sagas and compensation, for a project with one developer
and little traffic.

**Price.** Everything is deployed and scaled together, and only discipline keeps the modules apart. If one part had
to be split off, the market data would go first: it only reads, and nothing needs it inside a transaction.
